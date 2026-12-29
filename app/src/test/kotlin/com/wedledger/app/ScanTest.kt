package com.wedledger.app

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.Problem
import com.wedledger.core.common.issues
import com.wedledger.core.data.*
import com.wedledger.core.model.*
import com.wedledger.core.reading.PageText
import com.wedledger.core.scan.Incoming
import com.wedledger.core.testing.Samples
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** From a picture to the books: everything but the recognition itself is real here. */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class ScanTest {
    private val world = World(ApplicationProvider.getApplicationContext(), FixedClock(LocalDate.of(2027, 12, 20)))
    private val w = world.w
    private var n = 0

    @org.junit.Before
    fun work() {
        runCatching {
            androidx.work.WorkManager.initialize(
                ApplicationProvider.getApplicationContext(),
                androidx.work.Configuration.Builder().setExecutor {}.build(),
            )
        }
    }

    @After fun close() = world.close()

    private fun picture() =
        Bitmap.createBitmap(40 + n++, 60, Bitmap.Config.ARGB_8888).let { b ->
            b.eraseColor(0xFF000000.toInt() or n * 997)
            ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }

    private fun file(bytes: ByteArray = picture()) = Incoming("photo.png", "image/png") { bytes.inputStream() }

    private fun page(title: String) = Samples.ALL.first { it.title == title }.page()

    private suspend fun scan(p: PageText, kind: ScanKind? = null, bytes: ByteArray = picture()): Scan {
        world.reader.next += p
        val id = (world.scans.begin(w, Side.SHARED, kind, listOf(file(bytes))) as Outcome.Done).value
        world.scans.work()
        return world.db.records().getScan(w, id)!!
    }

    private suspend fun links(s: Scan) = world.hub.of(w)!!.let { (b, p) -> Links.of(s, s.reading, b, p) }

    private suspend fun books() = world.hub.of(w)!!.first

    private fun Outcome<String>.ok() = (this as? Outcome.Done)?.value ?: error(issues().toString())

    private fun expense(s: Scan, category: String = "attire", vendor: String? = null) =
        NewExpense(
            Expense(
                newId(),
                w,
                Side.SHARED,
                "Bill",
                Links.amount(s.reading)!!,
                Links.date(s.reading)!!,
                Catalogue.categoryId(w, category),
                vendorId = vendor,
                invoiceNo = s.reading.value("invoice"),
                billed = true,
            )
        )

    @Test
    fun `a bill becomes one expense with its paper, and never two`() = runBlocking {
        world.fill()
        val before = books().total.actual
        val s = scan(page("wedding clothes"))
        assertEquals(ScanStatus.REVIEW, s.status)
        assertEquals(ScanKind.CLOTHING_BILL, s.kind)
        assertEquals("reading alone changes no sum", before, books().total.actual)
        val sum = Links.amount(s.reading)!!
        val id = world.ledger.postScan(w, "op1", s.id, expense(s)).ok()
        assertEquals(before + sum, books().total.actual)
        val e = books().expense(id)!!
        assertEquals(Source.SCAN, e.source)
        assertEquals(s.documentIds.single(), e.documentId)
        assertEquals("nobody said it was paid", sum, books().due(e))
        val d = world.db.records().getDocument(w, e.documentId!!)!!
        assertEquals("expense", d.linkKind)
        assertEquals(id, d.linkId)
        assertTrue("found by what is printed on it", "Zardozi" in d.text)
        val done = world.db.records().getScan(w, s.id)!!
        assertEquals(ScanStatus.POSTED, done.status)
        assertEquals(id, done.resultId)
        assertEquals("the same tap twice", id, world.ledger.postScan(w, "op1", s.id, expense(s)).ok())
        val again = world.ledger.postScan(w, "op2", s.id, expense(s))
        assertTrue(again.issues().any { it.problem == Problem.ALREADY_RECORDED })
        assertEquals(before + sum, books().total.actual)
        assertTrue(books().isSound)
    }

    @Test
    fun `if the expense is refused, the scan stays open`() = runBlocking {
        world.fill()
        val s = scan(page("wedding clothes"))
        val r =
            world.ledger.postScan(
                w,
                "op1",
                s.id,
                expense(s).let { it.copy(expense = it.expense.copy(categoryId = "nowhere")) },
            )
        assertTrue(r is Outcome.Refused)
        assertEquals(ScanStatus.REVIEW, world.db.records().getScan(w, s.id)!!.status)
        assertEquals("scan", world.db.records().getDocument(w, s.documentIds.single())!!.linkKind)
    }

    @Test
    fun `the same bill photographed again is noticed`() = runBlocking {
        world.fill()
        val a = scan(page("wedding clothes"))
        world.ledger.postScan(w, "op1", a.id, expense(a, vendor = "atelier")).ok()
        val b = scan(page("wedding clothes"))
        val t = links(b).twins
        assertTrue(t.any { it.kind == "expense" && it.reason == Twin.Reason.INVOICE && it.sure >= 95 })
        val before = books().total.actual
        world.ledger.attachScan(w, "op2", b.id, "expense", t.first().id).ok()
        assertEquals("attaching adds nothing", before, books().total.actual)
        assertEquals(2, world.hub.papersOf(w).count { it.linkKind == "expense" && it.linkId == t.first().id })
    }

    private suspend fun Hub.papersOf(w: String) = of(w)!!.second.documents

    @Test
    fun `the same file a second time is stored once`() = runBlocking {
        world.fill()
        val bytes = picture()
        val a = scan(page("wedding clothes"), bytes = bytes)
        val b = scan(page("wedding clothes"), bytes = bytes)
        assertNotEquals(a.id, b.id)
        assertEquals(a.documentIds, b.documentIds)
        assertTrue(links(b).twins.any { it.kind == "scan" && it.reason == Twin.Reason.PAPER })
    }

    @Test
    fun `a payment slip is matched to an open bill and stays unverified`() = runBlocking {
        world.fill()
        val v =
            Vendor("spice", w, Side.SHARED, VendorKind.VENDOR, "Royal Spice Hospitality", upi = "royalspice@okicici")
        world.ledger.saveVendor(w, newId(), v).ok()
        world.ledger
            .addExpense(
                w,
                newId(),
                NewExpense(
                    Expense(
                        "bill",
                        w,
                        Side.SHARED,
                        "Dinner",
                        95_000.rupees,
                        LocalDate.of(2027, 11, 20),
                        Catalogue.categoryId(w, "caterer"),
                        vendorId = "spice",
                    )
                ),
            )
            .ok()
        val s = scan(page("payment to the caterer"))
        assertEquals(ScanKind.UPI_SCREENSHOT, s.kind)
        val l = links(s)
        assertEquals("spice", l.vendor!!.id)
        assertEquals(Why.UPI, l.vendor!!.why)
        assertEquals("bill", l.bills.first().first.id)
        val sum = Links.amount(s.reading)!!
        val expenses = books().total.actual
        val p =
            Payment(
                newId(),
                w,
                Side.SHARED,
                sum,
                Links.date(s.reading)!!,
                Method.UPI,
                "Royal Spice Hospitality",
                accountId = "icici",
                vendorId = "spice",
                reference = s.reading.value("ref"),
                status = PaymentStatus.UNVERIFIED,
            )
        val id = world.ledger.postScanPayment(w, "pay1", s.id, NewPayment(p, listOf("bill" to sum))).ok()
        val b = books()
        assertEquals("a payment is no expense", expenses, b.total.actual)
        assertEquals(PaymentStatus.UNVERIFIED, b.payment(id)!!.status)
        assertEquals(50_000.rupees, b.due(b.expense("bill")!!))
        assertTrue(b.isSound)
        val twice = scan(page("payment to the caterer"))
        assertTrue(
            links(twice).twins.any { it.kind == "payment" && it.reason == Twin.Reason.REFERENCE && it.sure == 99 }
        )
    }

    @Test
    fun `what can't be read is kept and can be read again`() = runBlocking {
        world.fill()
        val s = scan(PageText())
        assertEquals(ScanStatus.UNREADABLE, s.status)
        assertEquals("the picture is still there", 1, s.documentIds.size)
        world.reader.next += page("tailor's slip")
        world.scans.again(s, ScanKind.CLOTHING_BILL)
        world.scans.work()
        val b = world.db.records().getScan(w, s.id)!!
        assertEquals(ScanStatus.REVIEW, b.status)
        assertEquals("17000", b.reading.value("total"))
    }

    @Test
    fun `scans that were cut off are read at the next start`() = runBlocking {
        world.fill()
        world.reader.next += page("tailor's slip")
        world.reader.next += page("wedding clothes")
        val ids = (1..2).map { (world.scans.begin(w, Side.SHARED, null, listOf(file())) as Outcome.Done).value }
        assertTrue(ids.all { world.db.records().getScan(w, it)!!.status == ScanStatus.NEW })
        world.scans.work()
        assertTrue(ids.all { world.db.records().getScan(w, it)!!.status == ScanStatus.REVIEW })
        assertNull(world.scans.now.value)
    }

    @Test
    fun `a discarded scan takes its picture along, but not one that belongs to an entry`() = runBlocking {
        world.fill()
        val s = scan(page("tailor's slip"))
        world.scans.discard(s).ok()
        assertTrue(world.db.records().getDocument(w, s.documentIds.single())!!.archived)
        val bytes = picture()
        val a = scan(page("wedding clothes"), bytes = bytes)
        world.ledger.postScan(w, "x", a.id, expense(a)).ok()
        val b = scan(page("wedding clothes"), bytes = bytes)
        world.scans.discard(b).ok()
        assertFalse(world.db.records().getDocument(w, a.documentIds.single())!!.archived)
    }

    @Test
    fun `only what proves itself is entered without a look`() = runBlocking {
        world.fill()
        world.ledger
            .saveVendor(
                w,
                newId(),
                Vendor(
                    "agarwal2",
                    w,
                    Side.SHARED,
                    VendorKind.VENDOR,
                    "Agarwal Traders",
                    gstin = Samples.ALL.first { it.title == "grocery tax invoice" }.facts.getValue("gstin"),
                ),
            )
            .ok()
        val s = scan(page("grocery tax invoice"))
        val (b, p) = world.hub.of(w)!!
        val r = s.reading
        assertFalse("no rule yet", SureScans.fits(s, r, Links.of(s, r, b, p), 100_000.rupees))
        world.registry
            .save(
                w,
                newId(),
                ScanRule(newId(), w, Links.pattern(r), "agarwal2", Catalogue.categoryId(w, "groceries"), uses = 2),
            )
            .ok()
        val (b2, p2) = world.hub.of(w)!!
        val l = Links.of(s, r, b2, p2)
        assertTrue(SureScans.fits(s, r, l, 100_000.rupees))
        assertFalse("over the limit", SureScans.fits(s, r, l, 10_000.rupees))
        assertFalse(
            "a sum that doesn't add up",
            SureScans.fits(
                s,
                r.copy(found = r.found.map { if (it.key == "adds") it.copy(value = "0") else it }),
                l,
                100_000.rupees,
            ),
        )
        assertNull("switched off by default, and over the limit", SureScans.expense(s, world.hub))
        world.registry.save(w, newId(), Setting(w, SureScans.LIMIT, 100_000.rupees.paise.toString())).ok()
        val x = SureScans.expense(s, world.hub)!!
        assertNull("never entered as paid", x.payNow)
        assertEquals(Links.amount(r), x.expense.amount)
        assertNotNull(world.ledger.postScan(w, "auto", s.id, x).ok())
    }

    @Test
    fun `a rule learns from what was confirmed`() = runBlocking {
        world.fill()
        val s = scan(page("wedding clothes"))
        val rule = ScanRule(newId(), w, Links.pattern(s.reading), "atelier", Catalogue.categoryId(w, "attire"))
        world.ledger.postScan(w, "a", s.id, expense(s), rule).ok()
        val l = links(s)
        assertEquals(Why.RULE, l.vendors.first().why)
        assertEquals(Why.RULE, l.category!!.why)
        assertEquals(1, world.hub.of(w)!!.second.rules.single().uses)
    }
}
