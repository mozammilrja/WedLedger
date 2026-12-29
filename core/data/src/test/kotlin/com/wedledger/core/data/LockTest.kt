package com.wedledger.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.common.Problem
import com.wedledger.core.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class LockTest {
    private suspend fun Phone.lock(until: String) = registry.save("w", newId(), Setting("w", LOCKED_UNTIL, until)).ok()

    @Test
    fun `a period that was signed off can't change, by whatever way`() =
        runBlocking<Unit> {
            val p = Phone()
            p.wedding()
            p.bank()
            p.vendor("tent")
            val old = p.clock.day
            val e = p.expense(50_000.rupees, vendor = "tent").ok()
            val pay = p.ledger.pay("w", newId(), NewPayment(p.payment(20_000.rupees, "tent"))).ok()
            p.lock(old.toString())
            p.clock.day = old.plusDays(10)
            val x = p.books().expense(e)!!
            val m = p.books().payment(pay)!!
            val before = p.books()
            p.ledger
                .changeExpense("w", newId(), x.copy(amount = 60_000.rupees), reason = "typo")
                .refused(Problem.PERIOD_LOCKED)
            p.ledger.changeExpense("w", newId(), x.copy(date = p.clock.day)).refused(Problem.PERIOD_LOCKED)
            p.ledger.reverseExpense("w", newId(), e, "wrong").refused(Problem.PERIOD_LOCKED)
            p.ledger.changePayment("w", newId(), m.copy(amount = 25_000.rupees)).refused(Problem.PERIOD_LOCKED)
            p.ledger.setPaymentStatus("w", newId(), pay, PaymentStatus.REVERSED, "wrong").refused(Problem.PERIOD_LOCKED)
            p.ledger
                .addExpense("w", newId(), NewExpense(x.copy(id = newId(), invoiceNo = "")))
                .refused(Problem.PERIOD_LOCKED)
            p.ledger
                .credit("w", newId(), e, CreditKind.DISCOUNT, 100.rupees, old, "late")
                .refused(Problem.PERIOD_LOCKED)
            assertEquals("nothing moved", before.total.actual, p.books().total.actual)
            assertEquals(20_000.rupees, p.books().paid(p.books().expense(e)!!))
        }

    @Test
    fun `life goes on after the lock`() =
        runBlocking<Unit> {
            val p = Phone()
            p.wedding()
            p.bank()
            p.vendor("tent")
            val old = p.clock.day
            val e = p.expense(50_000.rupees, vendor = "tent").ok()
            p.lock(old.toString())
            p.clock.day = old.plusDays(5)
            p.ledger.pay("w", newId(), NewPayment(p.payment(50_000.rupees, "tent"), listOf(e to 50_000.rupees))).ok()
            assertTrue("an old bill can be paid later", p.books().due(p.books().expense(e)!!).isZero)
            p.expense(1_000.rupees).ok()
            p.ledger
                .changeExpense(
                    "w",
                    newId(),
                    p.books().expense(e)!!.copy(note = "paper is in the blue folder", tags = "#ca"),
                )
                .ok()
            p.lock("")
            p.ledger.reverseExpense("w", newId(), p.expense(5.rupees).ok(), "test").ok()
            assertTrue(p.books().isSound)
        }

    private suspend fun Phone.scan(id: String) {
        registry
            .save(
                "w",
                newId(),
                Document("d$id", "w", Side.SHARED, DocKind.BILL, "Photo", "$id.jpg", "image/jpeg", 10, id),
            )
            .ok()
        registry
            .save("w", newId(), Scan(id, "w", Side.SHARED, ScanKind.CATERING_BILL, ScanStatus.REVIEW, pages = "d$id"))
            .ok()
    }

    private fun Phone.bill(amount: Money, category: String = "caterer", ceremony: String? = null) =
        NewExpense(
            Expense(
                newId(),
                "w",
                Side.SHARED,
                "Dinner",
                amount,
                clock.day,
                cat(category),
                ceremony,
                "tent",
                invoiceNo = "A-1",
                billed = true,
            )
        )

    @Test
    fun `one bill for several ceremonies is counted once`() =
        runBlocking<Unit> {
            val p = Phone()
            p.wedding()
            p.vendor("tent")
            p.scan("s")
            listOf("c1", "c2").forEach {
                p.registry.saveCeremony("w", newId(), Ceremony(it, "w", Side.SHARED, it)).ok()
            }
            val total = 120_000.rupees
            p.ledger
                .postScanParts(
                    "w",
                    newId(),
                    "s",
                    listOf(p.bill(42_000.rupees, ceremony = "c1"), p.bill(54_000.rupees, ceremony = "c2")),
                    total,
                )
                .refused(Problem.SPLIT_MISMATCH)
            assertTrue("nothing was written", p.books().expenses.isEmpty())
            assertEquals(ScanStatus.REVIEW, p.dao.getScan("w", "s")!!.status)
            p.ledger
                .postScanParts(
                    "w",
                    newId(),
                    "s",
                    listOf(
                        p.bill(42_000.rupees, ceremony = "c1"),
                        p.bill(54_000.rupees, ceremony = "c2"),
                        p.bill(24_000.rupees),
                    ),
                    total,
                )
                .ok()
            val b = p.books()
            assertEquals(total, b.total.actual)
            assertEquals(3, b.expenses.size)
            assertTrue(b.expenses.all { it.documentId == "ds" })
            assertEquals(42_000.rupees, b.byCeremony.first { it.ceremony?.id == "c1" }.sum.actual)
            assertTrue(b.isSound)
            p.ledger.postScanParts("w", newId(), "s", listOf(p.bill(total)), total).refused(Problem.ALREADY_RECORDED)
        }

    @Test
    fun `two entries of one bill become one, and the paper moves along`() =
        runBlocking<Unit> {
            val p = Phone()
            p.wedding()
            p.bank()
            p.vendor("tent")
            p.scan("s")
            val typed = p.expense(25_000.rupees, vendor = "tent").ok()
            val read = p.ledger.postScan("w", newId(), "s", p.bill(25_000.rupees)).ok()
            assertEquals(50_000.rupees, p.books().total.actual)
            p.ledger.mergeDouble("w", newId(), typed, read, "entered twice").ok()
            val b = p.books()
            assertEquals(25_000.rupees, b.total.actual)
            assertEquals("ds", b.expense(typed)!!.documentId)
            assertEquals(typed, p.dao.getDocument("w", "ds")!!.linkId)
            assertNull(b.expenses.find { it.id == read })
            assertEquals("the reversed one stays on record", EntryStatus.REVERSED, p.dao.getExpense("w", read)!!.status)
            val paid = p.expense(25_000.rupees, vendor = "tent").ok()
            p.ledger.pay("w", newId(), NewPayment(p.payment(25_000.rupees, "tent"), listOf(paid to 25_000.rupees))).ok()
            p.ledger.mergeDouble("w", newId(), typed, paid, "again").refused(Problem.STILL_IN_USE)
        }

    @Test
    fun `a closed wedding takes new papers and nothing else`() =
        runBlocking<Unit> {
            val p = Phone()
            p.wedding()
            p.bank()
            p.expense(100.rupees, id = "e").ok()
            fun d(id: String) =
                Document(id, "w", Side.SHARED, DocKind.STATEMENT, "Account book", id + ".pdf", "application/pdf", 9, id)
            p.registry.save("w", "0", d("old")).ok()
            p.ledger.close("w", "1", true, "finished").ok()
            assertEquals(WeddingStatus.CLOSED, p.dao.getWedding("w")!!.status)
            p.registry.save("w", "2", d("book")).ok()
            assertEquals(setOf("old", "book"), p.dao.listDocument("w").map { it.id }.toSet())
            p.registry.save("w", "3", d("old").copy(archived = true)).refused(Problem.WEDDING_LOCKED)
            p.registry.save("w", "4", Setting("w", "x", "1")).refused(Problem.WEDDING_LOCKED)
            p.expense(5.rupees).refused(Problem.WEDDING_LOCKED)
            p.ledger
                .pay("w", "5", NewPayment(p.payment(100.rupees), listOf("e" to 100.rupees)))
                .refused(Problem.WEDDING_LOCKED)
            assertEquals(100.rupees, p.books().total.actual)
        }
}
