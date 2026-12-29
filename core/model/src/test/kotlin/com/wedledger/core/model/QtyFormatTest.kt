package com.wedledger.core.model

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class QtyFormatTest {
    private fun q(n: String, u: MeasureUnit, pack: Long? = null) = Qty.of(BigDecimal(n), u, pack)

    @Test
    fun `units convert exactly`() {
        assertEquals(q("100", MeasureUnit.KILOGRAM), q("1", MeasureUnit.QUINTAL))
        assertEquals(q("12500", MeasureUnit.GRAM), q("12.5", MeasureUnit.KILOGRAM))
        assertEquals(q("24", MeasureUnit.PIECE), q("2", MeasureUnit.DOZEN))
        assertEquals(q("750", MeasureUnit.MILLILITRE), q("0.75", MeasureUnit.LITRE))
        assertNull("finer than can be kept", q("0.0000001", MeasureUnit.KILOGRAM))
    }

    @Test
    fun `a package has no size until the item says so`() {
        for (u in MeasureUnit.entries.filter { it.isPackage }) assertNull(u.name, q("2", u))
        assertEquals(q("30", MeasureUnit.KILOGRAM), q("2", MeasureUnit.TIN, 15_000_000))
        assertNull(q("2", MeasureUnit.TIN, 0))
        assertEquals(
            "a pack size never changes a real unit",
            q("2", MeasureUnit.KILOGRAM),
            q("2", MeasureUnit.KILOGRAM, 999),
        )
    }

    @Test
    fun `cost of a quantity`() {
        assertEquals(850.rupees, q("12.5", MeasureUnit.KILOGRAM)!!.costAt(68.rupees, 1_000_000))
        assertEquals(Money(3_333), Qty(333_333).costAt(100.rupees, 1_000_000))
        val r = Random(7)
        repeat(5_000) {
            val a = Qty(r.nextLong(1, 10_000_000_000))
            val b = Qty(r.nextLong(1, 10_000_000_000))
            val rate = Money(r.nextLong(1, 10_000_000))
            val apart = a.costAt(rate, 1_000_000) + b.costAt(rate, 1_000_000)
            val together = (a + b).costAt(rate, 1_000_000)
            assert(Math.abs(apart.paise - together.paise) <= 1)
        }
    }

    @Test
    fun `stock arithmetic is checked`() {
        assertThrows(ArithmeticException::class.java) { Qty(Long.MAX_VALUE) + Qty(1) }
    }

    @Test
    fun `Indian grouping`() {
        val cases =
            mapOf(
                0L to "₹0",
                999L to "₹999",
                1_000L to "₹1,000",
                10_000L to "₹10,000",
                100_000L to "₹1,00,000",
                1_000_000L to "₹10,00,000",
                1_500_000L to "₹15,00,000",
                123_456_789L to "₹12,34,56,789",
            )
        for ((n, s) in cases) assertEquals(s, Format.money(Money.rupees(n)))
        assertEquals("-₹1,50,000", Format.money(-150_000.rupees))
        assertEquals("+₹45,000", Format.money(45_000.rupees, plus = true))
        assertEquals("₹84.50", Format.money(Money(8_450)))
        assertEquals("₹0.05", Format.money(Money(5)))
        assertEquals("—", Format.money(null))
        assertEquals("-₹92,23,37,20,36,85,47,758.08", Format.money(Money(Long.MIN_VALUE)))
        assertEquals("+₹20K", Format.compact(20_000.rupees, plus = true))
        assertEquals("₹1.5L", Format.compact(150_000.rupees))
        assertEquals("₹2Cr", Format.compact(20_000_000.rupees))
        assertEquals("₹500", Format.compact(500.rupees))
        assertEquals("65%", Format.percent(6500))
        assertEquals("12.5%", Format.percent(1250))
        assertEquals("—", Format.percent(null))
    }

    @Test
    fun `what is formatted can be read back`() {
        val r = Random(3)
        repeat(20_000) {
            val m = Money(r.nextLong(0, Money.MAX_ENTRY.paise))
            assertEquals(m, Money.parse(Format.money(m)))
        }
    }

    @Test
    fun `quantities dates and times in both languages`() {
        assertEquals("58 kg", Format.qty(q("58", MeasureUnit.KILOGRAM), Dimension.WEIGHT))
        assertEquals("450 g", Format.qty(q("450", MeasureUnit.GRAM), Dimension.WEIGHT))
        assertEquals("1,250.5 kg", Format.qty(q("1250.5", MeasureUnit.KILOGRAM), Dimension.WEIGHT))
        assertEquals("960 नग", Format.qty(q("960", MeasureUnit.PIECE), Dimension.COUNT, Lang.HI))
        assertEquals("0 kg", Format.qty(Qty.ZERO, Dimension.WEIGHT))
        assertEquals("—", Format.qty(null, Dimension.WEIGHT))
        val d = LocalDate.of(2026, 12, 28)
        assertEquals("28 Dec 2026", Format.date(d))
        assertEquals("28 दिसंबर 2026", Format.date(d, Lang.HI))
        assertEquals("08 Nov", Format.dayMonth(LocalDate.of(2026, 11, 8)))
        assertEquals("12–14 DEC 2027", Format.range(LocalDate.of(2027, 12, 12), LocalDate.of(2027, 12, 14)))
        assertEquals("30 NOV – 2 DEC 2027", Format.range(LocalDate.of(2027, 11, 30), LocalDate.of(2027, 12, 2)))
        assertEquals("7:30 PM", Format.time(LocalTime.of(19, 30)))
        assertEquals("शाम 7:30", Format.time(LocalTime.of(19, 30), Lang.HI))
        assertEquals("12:05 AM", Format.time(LocalTime.of(0, 5)))
    }
}
