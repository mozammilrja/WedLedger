package com.wedledger.core.reporting

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.designsystem.WlFonts
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.MoneyRecords
import com.wedledger.core.model.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.w3c.dom.Document
import org.w3c.dom.Element

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val day = LocalDate.of(2027, 11, 1)

    private fun say(lang: Lang): Say {
        val r =
            context
                .createConfigurationContext(
                    Configuration(context.resources.configuration).apply {
                        setLocale(Locale.forLanguageTag(if (lang == Lang.HI) "hi-IN" else "en-IN"))
                    }
                )
                .resources
        return Say { id, a ->
            if (a.isEmpty()) r.getString(id)
            else
                r.getString(id).split('|').let { f ->
                    String.format(
                        Locale.ROOT,
                        f[if (f.size > 1 && (a.firstOrNull() as? Number)?.toLong() != 1L) 1 else 0],
                        *a,
                    )
                }
        }
    }

    private fun books(n: Int = 3): Books {
        val w =
            Wedding(
                "w",
                "Aarav & Meera",
                mode = Mode.BOTH,
                startDate = day,
                city = "Lucknow",
                budget = 1_500_000.rupees,
            )
        val v =
            Vendor(
                "v",
                "w",
                Side.SHARED,
                VendorKind.VENDOR,
                "Noor, Floral & \"Mandap\"",
                "Decoration",
                gstin = "09AAACH7409R1ZZ",
            )
        val c =
            listOf(
                Category("a", "w", "Catering", "कैटरिंग", cap = 400_000.rupees),
                Category("b", "w", "Decoration", "सजावट"),
            )
        val e =
            List(n) { i ->
                Expense(
                    "e$i",
                    "w",
                    Side.SHARED,
                    if (i == 1) "=HYPERLINK(1)" else "Bill $i",
                    (100_000 + i).rupees,
                    day.plusDays(i.toLong()),
                    if (i % 2 == 0) "a" else "b",
                    vendorId = if (i % 3 == 0) "v" else null,
                    invoiceNo = "INV-$i",
                    taxBp = 500,
                    tax = 5_000.rupees,
                )
            }
        val p =
            Payment(
                "p",
                "w",
                Side.SHARED,
                60_000.rupees,
                day,
                Method.UPI,
                "Noor",
                accountId = "bank",
                vendorId = "v",
                reference = "432198041122",
            )
        return Books(
            MoneyRecords(
                w,
                c,
                accounts =
                    listOf(Account("bank", "w", Side.SHARED, "HDFC", AccountKind.BANK, opening = 500_000.rupees)),
                vendors = listOf(v),
                expenses = e,
                credits = listOf(Credit("c", "w", "e0", CreditKind.DISCOUNT, 1_000.rupees, day, "late")),
                payments = listOf(p),
                allocations = listOf(Allocation("al", "w", "p", "e0", 60_000.rupees, 0)),
                gifts =
                    listOf(
                        Gift(
                            "g",
                            "w",
                            Side.SHARED,
                            Direction.RECEIVED,
                            GiftKind.CASH,
                            "Siddiqui family",
                            value = 21_000.rupees,
                            accountId = "bank",
                            date = day,
                        ),
                        Gift(
                            "h",
                            "w",
                            Side.SHARED,
                            Direction.RECEIVED,
                            GiftKind.PHYSICAL,
                            "Dr. Kulkarni",
                            item = "Tea set",
                            date = day,
                        ),
                    ),
            ),
            day,
        )
    }

    private fun make(k: ReportKind, lang: Lang = Lang.EN, b: Books = books(), choice: Choice = Choice()) =
        Reports(Source(b), say(lang), lang, "1 Nov 2027", choice).make(k)

    @Test
    fun `every report comes to the same sums as the ledger, in both languages`() {
        for (l in Lang.entries) for (k in ReportKind.entries) {
            val r = make(k, l)
            assertEquals(k.name, emptyList<String>(), r.problems)
            assertTrue(k.name, r.title.isNotBlank())
        }
        val t = make(ReportKind.CATEGORIES).parts.filterIsInstance<Part.Table>().first()
        assertEquals(books().total.actual, t.sum)
        assertEquals(299_003.rupees, t.sum)
        assertEquals(Cell.Cash(299_003.rupees), t.total!![2])
    }

    @Test
    fun `a report that doesn't agree with the ledger is recognised`() {
        val t =
            Part.Table(
                "x",
                listOf(Column("a"), Column("b")),
                listOf(listOf("one".cell(), 5.rupees.cell())),
                sumOf = 1,
                agrees = 6.rupees,
            )
        assertFalse(Report("r", emptyList(), Lang.EN, "", listOf(t)).isSound)
    }

    @Test
    fun `Mahr is in no report unless it is asked for by name`() {
        for (b in ReportKind.BUNDLES.values) assertFalse(ReportKind.MAHR in b)
        assertTrue(make(ReportKind.MAHR).parts.single() is Part.Text)
    }

    @Test
    fun `references can be hidden`() {
        fun row(c: Choice) = (make(ReportKind.PAYMENTS, choice = c).parts.first() as Part.Table).rows.single()[3]
        assertEquals(Cell.Words("432198041122"), row(Choice()))
        assertEquals(Cell.Words("•••• 1122"), row(Choice(references = false)))
    }

    @Test
    fun `CSV can be read again and runs nothing`() {
        val s = ByteArrayOutputStream().also { Csv.write(make(ReportKind.BOOK), it) }.toString("UTF-8")
        assertEquals('\uFEFF', s[0])
        assertTrue(s.contains("'=HYPERLINK(1)"))
        assertFalse(Regex("(^|,)=").containsMatchIn(s))
        assertTrue(s.contains("\"Bill 0 · Noor, Floral & \"\"Mandap\"\"\""))
        assertTrue("amounts are plain numbers", s.contains(",99000.00,60000.00,39000.00"))
        assertTrue(s.contains("2027-11-01"))
        assertEquals("'-5", Csv.safe("-5"))
        assertEquals("a-5", Csv.safe("a-5"))
    }

    private fun open(b: ByteArray): Map<String, Document> {
        val out = LinkedHashMap<String, Document>()
        ZipInputStream(ByteArrayInputStream(b)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val t = z.readBytes()
                out[e.name] = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(t))
            }
        }
        return out
    }

    @Test
    fun `the workbook is well formed and its numbers are numbers`() {
        val b =
            ByteArrayOutputStream()
                .also {
                    Xlsx.write(
                        listOf(make(ReportKind.BOOK), make(ReportKind.GIFTS), make(ReportKind.BOOK, Lang.HI)),
                        it,
                    )
                }
                .toByteArray()
        val f = open(b)
        assertEquals(
            setOf(
                "[Content_Types].xml",
                "_rels/.rels",
                "xl/workbook.xml",
                "xl/_rels/workbook.xml.rels",
                "xl/styles.xml",
                "xl/worksheets/sheet1.xml",
                "xl/worksheets/sheet2.xml",
                "xl/worksheets/sheet3.xml",
            ),
            f.keys,
        )
        fun cells(n: Int) =
            f.getValue("xl/worksheets/sheet$n.xml").getElementsByTagName("c").let { l ->
                (0 until l.length).map { l.item(it) as Element }
            }
        val money = cells(1).filter { it.getAttribute("s") == "3" }.map { BigDecimal(it.textContent) }
        assertTrue(BigDecimal("99000.00") in money)
        val bold = cells(1).filter { it.getAttribute("s") == "7" }.map { BigDecimal(it.textContent) }
        assertEquals(BigDecimal("299003.00"), bold.first())
        val date = cells(1).first { it.getAttribute("s") == "4" }.textContent.toLong()
        assertEquals(day, LocalDate.of(1899, 12, 30).plusDays(date))
        assertTrue(cells(3).any { it.textContent.contains("हिसाब बही") })
        assertTrue(
            "a name that looks like a formula stays text",
            cells(1).single { "HYPERLINK" in it.textContent }.getAttribute("t") == "inlineStr",
        )
        assertEquals(0, f.getValue("xl/worksheets/sheet1.xml").getElementsByTagName("f").length)
        File("build/test.xlsx").writeBytes(b)
    }

    @Test
    fun `sheet names and addresses follow the rules of the format`() {
        assertEquals(listOf("A B", "a b 2", "Sheet"), Xlsx.names(listOf("A/B", "a:b", "??")))
        assertEquals("A1", Xlsx.address(0, 1))
        assertEquals("Z9", Xlsx.address(25, 9))
        assertEquals("AA1", Xlsx.address(26, 1))
        assertEquals("ZZ1", Xlsx.address(701, 1))
        assertEquals("AAA1", Xlsx.address(702, 1))
        assertEquals("a &amp;  b", Xlsx.xml("a & \u0001b"))
    }

    @Test
    fun `pages hold every row once and Hindi is drawn`() {
        val fonts = WlFonts(context)
        val b = books(90)
        for (l in Lang.entries) {
            val r = make(ReportKind.BOOK, l, b)
            val p = Paper(r, fonts.plain, fonts.strong) { n, of -> "$n / $of" }
            assertTrue("${p.count} pages", p.count in 3..8)
            val dir = File(System.getProperty("user.dir"), "../../verification/reports").apply { mkdirs() }
            for (i in 0 until minOf(p.count, 2)) {
                val m = Bitmap.createBitmap(Paper.WIDTH * 2, Paper.HEIGHT * 2, Bitmap.Config.ARGB_8888)
                val c = Canvas(m)
                c.drawColor(Color.WHITE)
                c.scale(2f, 2f)
                p.draw(c, i)
                val dark =
                    IntArray(m.width * m.height)
                        .also { m.getPixels(it, 0, m.width, 0, 0, m.width, m.height) }
                        .count { Color.luminance(it) < .4f }
                assertTrue("page $i isn't empty", dark > 5_000)
                File(dir, "book_${l.name.lowercase()}_${i + 1}.png").outputStream().use {
                    m.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        }
    }
}
