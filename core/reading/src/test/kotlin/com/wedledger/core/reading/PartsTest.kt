package com.wedledger.core.reading

import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartsTest {
    private fun n(t: String) = Numerals.parse(t)?.plain

    private fun eq(a: String, b: BigDecimal?) = assertEquals(0, BigDecimal(a).compareTo(b ?: BigDecimal(-1)))

    @Test
    fun `amounts as they are written in India`() {
        for ((t, v) in
            mapOf(
                "1,70,000.00" to "170000",
                "₹45,000/-" to "45000",
                "Rs. 330" to "330",
                "Rs.1,25,000" to "125000",
                "४५,०००" to "45000",
                "रु. १२,५००/-" to "12500",
                "2.5" to "2.5",
                "1250" to "1250",
                "INR 5,100.50" to "5100.5",
                "12,34,56,789" to "123456789",
                "1,250,000" to "1250000",
                "₹ 9,75,000.00" to "975000",
                "500=" to "500",
                "-1,200" to "-1200",
            )) assertEquals(t, v, n(t))
    }

    @Test
    fun `what isn't a number stays text`() {
        for (t in listOf("Royal", "GST", "Lakh", "", ".", "₹", "SOB", "gold", "Oil", "—", "A/C")) assertNull(
            t,
            Numerals.parse(t),
        )
    }

    @Test
    fun `letters inside a number are read as digits, but count as unsure`() {
        val x = Numerals.parse("1,5O,0O0")!!
        assertEquals("150000", x.plain)
        assertTrue("${x.sure}", x.sure < Reading.SURE)
        val y = Numerals.parse("4S,000")!!
        assertEquals("45000", y.plain)
        assertTrue(y.sure < Reading.SURE)
    }

    @Test
    fun `a rupee sign that was read as a digit is noticed`() {
        val wrong = Numerals.parse("745,000")!!
        assertEquals("45000", wrong.plain)
        assertTrue(wrong.others.any { it.compareTo(BigDecimal(745000)) == 0 })
        assertTrue(wrong.sure < Reading.SURE)
        val open = Numerals.parse("71,250")!!
        assertEquals("71250", open.plain)
        assertTrue("both are possible", open.others.any { it.compareTo(BigDecimal(1250)) == 0 })
        assertEquals("45000", n("?45,000"))
        assertEquals("1250", n("F1,250"))
    }

    @Test
    fun `a point before three digits is offered both ways`() {
        val x = Numerals.parse("1.250")!!
        assertEquals("1250", x.plain)
        assertTrue(x.others.any { it.compareTo(BigDecimal("1.25")) == 0 })
        assertTrue(x.sure < Reading.SURE)
    }

    private fun d(t: String) = Dates.all(t).firstOrNull()?.date?.toString()

    @Test
    fun `dates in both languages`() {
        for (t in
            listOf(
                "27/12/2026",
                "27-12-26",
                "27.12.2026",
                "27 Dec 2026",
                "27-Dec-26",
                "27th December, 2026",
                "Dec 27, 2026",
                "2026-12-27",
                "२७/१२/२०२६",
                "२७ दिसंबर २०२६",
                "27 दिसम्बर 2026",
                "Date: 27/12/2026",
                "27 Decembar 2026",
            )) assertEquals(t, "2026-12-27", d(t))
        assertNull(d("31/02/2026"))
        assertNull(d("GSTIN 09AABCR4512K1Z5"))
        assertNull(d("12 plates"))
    }

    @Test
    fun `an American date is possible but unsure`() {
        val x = Dates.all("12/27/2026").single()
        assertEquals(LocalDate.of(2026, 12, 27), x.date)
        assertTrue(x.sure < Reading.SURE)
        assertEquals(LocalDate.of(2026, 5, 4), Dates.all("05/04/2026").single().other)
    }

    @Test
    fun `times`() {
        assertEquals("19:45", Dates.time("7:45 PM").toString())
        assertEquals("00:05", Dates.time("12:05 am").toString())
        assertEquals("16:30", Dates.time("१६:३०").toString())
    }

    private fun gst(first14: String) = first14 + Gstin.check(first14)

    @Test
    fun `the checksum of a GST number`() {
        val ok = gst("09AABCR4512K1Z")
        assertTrue(Gstin.isValid(ok))
        assertEquals("27AAPFU0939F1ZV", gst("27AAPFU0939F1Z"))
        assertFalse(Gstin.isValid(ok.replace('5', '6')))
        assertFalse("no state has this code", Gstin.isValid(gst("55AABCR4512K1Z")))
    }

    @Test
    fun `a misread GST number is put right only when the checksum agrees`() {
        val ok = "27AAPFU0939F1ZV"
        assertEquals(ok to 98, Gstin.find("GSTIN: $ok"))
        val x = Gstin.find("GSTIN 27AAPFUO939F1ZV")!!
        assertEquals(ok, x.first)
        assertTrue(x.second >= 90)
        assertEquals(ok, Gstin.find("GSTIN 27 AAPFU 0939F1ZV")!!.first)
        val bad = Gstin.find("27AAPFU0938F1ZV")!!
        assertTrue("it can't be right, so it has to be looked at: $bad", bad.second < Reading.SURE)
        assertNull(Gstin.find("Invoice RS-418 of 27 December"))
        assertEquals("Maharashtra", Gstin.state(ok)!!.first)
    }

    @Test
    fun `names sound the same in both scripts`() {
        for ((a, b) in
            listOf(
                "Cheeni" to "चीनी",
                "dhaniya" to "धनिया",
                "Haldi" to "हल्दी",
                "Paneer" to "पनीर",
                "Basmati chawal" to "बासमती चावल",
                "Zeera" to "जीरा",
                "Moong dal" to "मूंग दाल",
                "Badam" to "बादाम",
                "Elaichi" to "इलायची",
                "Royal Tent House" to "ROYAL TENT HOUSE",
            )) assertTrue("$a ~ $b: ${Names.match(a, b)} ${Names.sound(a)} ${Names.sound(b)}", Names.match(a, b) >= 80)
        for ((a, b) in
            listOf(
                "Cheeni" to "चना",
                "Salt" to "Sugar",
                "Maida" to "Makhan",
                "Royal Tent" to "Noor Florals",
            )) assertTrue("$a ≁ $b: ${Names.match(a, b)}", Names.match(a, b) < 70)
    }

    @Test
    fun `spoken numbers`() {
        for ((t, v) in
            mapOf(
                "pandrah hazar" to "15000",
                "15 hazar" to "15000",
                "dedh lakh" to "150000",
                "dhai hazar" to "2500",
                "sawa lakh" to "125000",
                "paune do lakh" to "175000",
                "saadhe teen hazar" to "3500",
                "ek lakh bees hazar" to "120000",
                "do sau pachas" to "250",
                "fifteen thousand five hundred" to "15500",
                "one lakh twenty thousand" to "120000",
                "ढाई हज़ार" to "2500",
                "पंद्रह हजार पाँच सौ" to "15500",
                "सवा दो लाख" to "225000",
                "4,500" to "4500",
                "एक लाख पैंतालीस हज़ार" to "145000",
                "do hazar paanch sau pachpan" to "2555",
                "five hundred and fifty" to "550",
                "3 lakh 25 hazar" to "325000",
                "डेढ़ सौ" to "150",
                "one crore" to "10000000",
                "sixty five thousand" to "65000",
            )) eq(v, Spoken.number(t))
        assertNull(Spoken.number("halwai ko"))
        assertNull(Spoken.number(""))
    }

    private val today = LocalDate.of(2026, 12, 29)

    @Test
    fun `spoken expenses`() {
        Spoken.parse("Halwai ko 15 hazar cash diya", today).run {
            eq("15000", amount)
            assertEquals("CASH", method)
            assertTrue(paid)
            assertEquals("cooking", category)
            assertEquals("Halwai", title)
            assertNull(date)
        }
        Spoken.parse("Paid 4,500 UPI for flower garlands yesterday", today).run {
            eq("4500", amount)
            assertEquals("UPI", method)
            assertTrue(paid)
            assertEquals("decor", category)
            assertEquals(today.minusDays(1), date)
            assertEquals("Flower garlands", title)
        }
        Spoken.parse("फूल वाले को ढाई हज़ार नकद दिए", today).run {
            eq("2500", amount)
            assertEquals("CASH", method)
            assertTrue(paid)
            assertEquals("decor", category)
        }
        Spoken.parse("200 thali 330 rupaye caterer ka baki hai", today).run {
            eq("330", amount)
            assertFalse("still owed", paid)
            assertEquals("caterer", category)
        }
        Spoken.parse("DJ ke liye pachas hazar advance", today).run {
            eq("50000", amount)
            assertEquals("music", category)
            assertEquals("", method)
            assertFalse("nobody said it was paid", paid)
        }
        Spoken.parse("bahut accha function tha", today).run { assertNull(amount) }
    }

    @Test
    fun `a UPI code is read and nothing is paid`() {
        val m = Slips.upiCode("upi://pay?pa=royalspice@okicici&pn=Royal%20Spice&am=45000.00&cu=INR&tn=Advance")!!
        assertEquals("royalspice@okicici", m["vpa"])
        assertEquals("Royal Spice", m["payee"])
        assertEquals("45000", m["amount"])
        assertEquals("Advance", m["note"])
        assertNull(Slips.upiCode("https://example.com"))
        assertNull(Slips.upiCode("upi://pay?pn=x"))
        assertFalse("amount" in Slips.upiCode("upi://pay?pa=a@ybl")!!)
    }

    @Test
    fun `lines of a shopping list`() {
        fun g(t: String) = Lists.grocery(t)!!.let { listOf(it.name, it.qty, it.unit) }
        assertEquals(listOf("चीनी", "50", "KILOGRAM"), g("चीनी 50 किलो"))
        assertEquals(listOf("besan", "5", "KILOGRAM"), g("5 kg besan"))
        assertEquals(listOf("Tel", "3", "TIN"), g("3) Tel – 3 tin"))
        assertEquals(listOf("Basmati Rice", "2", "SACK"), g("Basmati Rice - 2 bori"))
        assertEquals(listOf("हल्दी", "500", "GRAM"), g("हल्दी ५०० ग्राम"))
        assertEquals(listOf("Paneer", "12.5", "KILOGRAM"), g("Paneer 12.5kg"))
        assertEquals(listOf("Elaichi", "0.5", "KILOGRAM"), g("Elaichi 1/2 kg"))
        assertEquals(listOf("Ghee", "1.5", "KILOGRAM"), g("Ghee 1 1/2 kg"))
        assertNull(Lists.grocery("सामान की सूची"))
        assertNull(Lists.grocery("----"))
        assertEquals("", Lists.grocery("Namak")!!.qty)
    }

    @Test
    fun `a reading survives being stored`() {
        val r =
            Reading(
                listOf(PageText(listOf(Word("चीनी", 1, 2, 3, 4, 90)))),
                listOf(Found("total", "165000", 97, box = Box(1, 2, 3, 4), options = listOf("7165000"))),
                listOf(Item("Rice", "2", "SACK")),
                kindSure = 80,
            )
        assertEquals(r, Reading.of(r.text()))
        assertNull(Reading.of("person=Sharma"))
        val e = r.with("total", "170000")
        assertEquals("170000", e.value("total"))
        assertTrue(e["total"]!!.fixed)
        assertEquals("", e.with("total", "").value("total"))
        assertNotNull(e["total"]!!.box)
    }
}

/** Mistakes the recognition really made in the first run on an emulator. */
class SeenMistakesTest {
    private fun n(t: String) = Numerals.parse(t)?.plain

    private fun row(vararg t: String): Row {
        var x = 500
        return Row(t.map { w -> Word(w, x, 100, w.length * 90, 180, 90).also { x += w.length * 90 + 90 } }, 0, 1414)
    }

    @Test
    fun `rupee signs and smeared commas`() {
        assertEquals("12990", n("Z12,990"))
        assertEquals("31700", n("731,700.00"))
        assertEquals("27384", n("227,384.00"))
        assertEquals("2150", n("2:150"))
        assertEquals("11250", n("11,.250.00"))
        assertEquals("18600", n("18.600.00"))
        assertEquals("30000", n("T30,000"))
        assertTrue(Numerals.parse("21,50,000/")!!.others.any { it.compareTo(BigDecimal(150_000)) == 0 })
        assertTrue(Numerals.parse("2:150")!!.sure < Reading.SURE)
        row("TOTAL", "Z", "12,800.00").numbers.single().run {
            assertEquals("12800", plain)
            assertTrue(money)
        }
        row("Ghee", "500g", "16", "x", "275.00", "4,400.00").numbers.run {
            assertEquals(listOf("500", "16", "275", "4400"), map { it.plain })
        }
    }

    @Test
    fun `a GST number with one confused letter`() {
        fun gst(t: String) = t + Gstin.check(t)
        val a = gst("08AAFFC3321Q1Z")
        Gstin.find("GSTIN: O8" + a.substring(2, 11) + "0" + a.substring(12))!!.let {
            assertTrue("$it", it.first == a || it.second < Reading.POOR)
        }
        val b = gst("08AADCR6001S1Z")
        val x = Gstin.find("O8AADOR6001S1Z" + b.last())!!
        assertTrue(x.toString(), x.first == b || x.second < Reading.POOR)
    }

    @Test
    fun `numbered lists and stray letters`() {
        val l =
            Lists.groceries(
                listOf(
                    row("1.", "100", "kg", "Rice"),
                    row("2.6", "tins", "Refined", "oil"),
                    row("3.", "45", "kg", "Tomato"),
                )
            )
        assertEquals(listOf("100", "6", "45"), l.map { it.qty })
        assertEquals("60", Lists.grocery("प्याज s60 किलो")!!.qty)
        assertEquals("30", Lists.grocery("Matar 3O kg")!!.qty)
        assertEquals("LITRE", Lists.grocery("Milk 5l")!!.unit)
    }

    @Test
    fun `the amount in words settles which figures are right`() {
        val r =
            Slips.receipt(
                listOf(
                    row("Gomti", "Lawn"),
                    row("the", "sum", "of", "rupees", "one", "lakh", "fifty", "thousand", "only"),
                    row("21,50,000/"),
                ),
                LocalDate.of(2027, 12, 1),
            )
        assertEquals("150000", r.first { it.key == "amount" }.value)
        assertTrue(r.first { it.key == "amount" }.sure >= Reading.SURE)
    }
}
