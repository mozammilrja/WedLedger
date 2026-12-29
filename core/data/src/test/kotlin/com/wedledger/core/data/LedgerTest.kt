package com.wedledger.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.common.Problem
import com.wedledger.core.common.isDone
import com.wedledger.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerTest {
    private val p = Phone()

    @Test
    fun `a new wedding has categories and not one amount`() = runTest {
        p.wedding(Mode.GROOM)
        val b = p.books()
        val k = p.kitchen()
        assertNull(b.budget)
        assertEquals(Money.ZERO, b.total.actual)
        assertTrue(b.expenses.isEmpty() && b.payments.isEmpty() && b.vendors.isEmpty() && b.members.isEmpty())
        assertTrue(b.categories.all { it.cap == null && it.nameHi.isNotBlank() })
        assertEquals(1, b.accounts.size)
        assertEquals(Side.GROOM, b.accounts.single().side)
        assertTrue(k.items.size >= 140)
        assertTrue(k.items.all { it.refRate == null && it.nameHi.isNotBlank() })
        assertEquals(k.items.size, k.items.mapTo(HashSet()) { it.name.lowercase() }.size)
        assertTrue(k.purchases.isEmpty() && k.records.moves.isEmpty())
        assertEquals("making it twice makes one", "w", p.setup.create(Wedding("w", "Other")).ok())
        assertEquals("Aarav & Meera", p.dao.getWedding("w")!!.title)
        p.setup.create(Wedding("x", " ")).refused(Problem.REQUIRED)
    }

    @Test
    fun `saving the same form twice writes once`() = runTest {
        p.wedding()
        p.bank()
        p.expense(500.rupees, id = "e", op = "form").ok()
        assertEquals("e", p.expense(500.rupees, id = "e2", op = "form").ok())
        assertEquals(1, p.books().expenses.size)
        val n = NewPayment(p.payment(200.rupees, id = "p"), listOf("e" to 200.rupees))
        withContext(Dispatchers.Default) { List(20) { async { p.ledger.pay("w", "tap", n) } }.awaitAll() }
            .forEach { assertEquals("p", it.ok()) }
        assertEquals(200.rupees, p.books().total.paid)
        assertEquals(1, p.books().payments.size)
        p.ledger.reverseExpense("w", "tap", "e", "x").refused(Problem.ALREADY_RECORDED)
    }

    @Test
    fun `many people paying one bill at the same time never pay more than is due`() = runTest {
        p.wedding()
        p.bank()
        p.expense(1_000.rupees, id = "e").ok()
        val r =
            withContext(Dispatchers.Default) {
                List(25) { i ->
                        async {
                            p.ledger.pay(
                                "w",
                                "op$i",
                                NewPayment(p.payment(300.rupees, id = "p$i"), listOf("e" to 300.rupees)),
                            )
                        }
                    }
                    .awaitAll()
            }
        assertEquals(3, r.count { it.isDone })
        r.filter { !it.isDone }.forEach { it.refused(Problem.MORE_THAN_DUE, "₹100") }
        p.books().run {
            assertEquals(3, payments.size)
            assertEquals(100.rupees, total.due)
            assertTrue(isSound)
        }
    }

    @Test
    fun `an action that fails half way leaves nothing behind`() = runTest {
        p.wedding()
        p.bank()
        val before = p.dao.listAuditEntry("w").size
        p.ledger
            .addExpense(
                "w",
                "a",
                NewExpense(
                    Expense("e", "w", Side.SHARED, "Hall", 100.rupees, p.clock.day, p.cat("venue")),
                    payNow = p.payment(101.rupees),
                ),
            )
            .refused(Problem.MORE_THAN_DUE)
        p.desk
            .write("w", "b", "x") {
                insertExpense(NewExpense(Expense("f", "w", Side.SHARED, "Hall", 100.rupees, today, p.cat("venue"))))
                throw android.database.SQLException("disk I/O error")
            }
            .refused(Problem.FAILED)
        p.desk
            .write("w", "c", "x") {
                dao.add(Allocation("bad", w, dao.listPayment(w).firstOrNull()?.id ?: "none", "none", 1.rupees))
                "x"
            }
            .refused(Problem.OTHER_WEDDING)
        assertTrue(p.books().expenses.isEmpty())
        assertEquals(before, p.dao.listAuditEntry("w").size)
        assertNull(p.dao.getOperation("a"))
        assertNull(p.dao.getOperation("b"))
        assertTrue("the form can be sent again", p.expense(100.rupees, op = "a").isDone)
    }

    @Test
    fun `books that no longer add up are never written`() = runTest {
        p.wedding()
        p.bank()
        p.expense(100.rupees, id = "e").ok()
        p.ledger.pay("w", "1", NewPayment(p.payment(100.rupees, id = "p"), listOf("e" to 100.rupees))).ok()
        p.desk
            .write("w", "2", "bug") {
                dao.add(Allocation("again", w, "p", "e", 100.rupees))
                "x"
            }
            .refused(Problem.FAILED)
        assertEquals(1, p.dao.listAllocation("w").size)
        assertTrue(p.books().isSound)
    }

    @Test
    fun `weddings can't reach into each other`() = runTest {
        p.wedding()
        p.wedding(id = "z")
        p.bank()
        p.bank(w = "z", id = "zbank")
        p.expense(100.rupees, id = "e").ok()
        p.expense(900.rupees, id = "ze", w = "z").ok()
        p.ledger.pay("w", "1", NewPayment(p.payment(10.rupees), listOf("ze" to 10.rupees))).refused(Problem.NOT_FOUND)
        p.ledger.pay("w", "2", NewPayment(p.payment(10.rupees, account = "zbank"))).refused(Problem.NOT_FOUND)
        p.ledger.reverseExpense("w", "3", "ze", "x").refused(Problem.NOT_FOUND)
        p.ledger.pay("w", "4", NewPayment(p.payment(10.rupees, id = "p"))).ok()
        for (row in listOf(Allocation("a", "w", "p", "ze", 1.rupees), Allocation("b", "z", "p", "ze", 1.rupees))) p.desk
            .write("w", newId(), "x") {
                dao.add(row)
                "x"
            }
            .refused(Problem.OTHER_WEDDING)
        assertEquals(100.rupees, p.books().total.actual)
        assertEquals(900.rupees, p.books("z").total.actual)
        assertEquals("z", p.setup.erase("z").let { "z" })
        assertNull(p.dao.getWedding("z"))
        assertEquals("the other wedding is untouched", 100.rupees, p.books().total.actual)
        assertTrue(p.dao.listCategory("z").isEmpty())
    }

    @Test
    fun `correcting and taking back keeps the history`() = runTest {
        p.wedding()
        p.bank()
        p.vendor("Noor")
        p.expense(1_000.rupees, "decor", "Noor", id = "e").ok()
        p.ledger.pay("w", newId(), NewPayment(p.payment(800.rupees, "Noor", id = "p"))).ok()
        assertEquals("the oldest bill of the vendor is paid by itself", 200.rupees, p.books().total.due)
        p.ledger
            .changeExpense("w", newId(), p.books().expense("e")!!.copy(amount = 700.rupees), reason = "typing mistake")
            .ok()
        p.books().run {
            assertEquals(Money.ZERO, total.due)
            assertEquals(100.rupees, advanceTotal)
        }
        p.ledger.reverseExpense("w", newId(), "e", " ").refused(Problem.REQUIRED)
        p.ledger.reverseExpense("w", newId(), "e", "booked twice").ok()
        p.books().run {
            assertEquals(Money.ZERO, total.actual)
            assertEquals(800.rupees, advanceTotal)
            assertEquals(1, reversedExpenses.size)
            assertEquals(200.rupees, cash - 999_000.rupees)
        }
        p.ledger.reverseExpense("w", newId(), "e", "again").refused(Problem.ALREADY_REVERSED)
        val log = p.dao.listAuditEntry("w").filter { it.recordId == "e" }
        assertEquals(listOf("added", "changed", "reversed"), log.map { it.action })
        assertTrue(
            "amount=₹1,000" in log[1].before && "amount=₹700" in log[1].after && log[1].reason == "typing mistake"
        )
        assertFalse("title" in log[1].after)
    }

    @Test
    fun `a cancelled service comes back as a refund that is money only when it arrives`() = runTest {
        p.wedding()
        p.bank()
        p.vendor("Coach")
        p.expense(38_000.rupees, "transport", "Coach", id = "e").ok()
        p.ledger.pay("w", newId(), NewPayment(p.payment(38_000.rupees, "Coach"))).ok()
        p.ledger
            .credit(
                "w",
                newId(),
                "e",
                CreditKind.CANCELLATION,
                38_000.rupees,
                p.clock.day,
                "cancelled",
                p.clock.day.plusDays(5),
                expectRefund = true,
            )
            .ok()
        val r = p.books().refunds.single()
        assertEquals(RefundStatus.EXPECTED, r.status)
        assertEquals(962_000.rupees, p.books().cash)
        p.ledger.receiveRefund("w", newId(), r.id, 22_000.rupees, p.clock.day, "bank", Method.BANK, "N1").ok()
        p.books().run {
            assertEquals(984_000.rupees, cash)
            assertEquals(16_000.rupees, refunds.single { it.status == RefundStatus.EXPECTED }.amount)
            assertEquals(Money.ZERO, total.actual)
            assertTrue(isSound)
        }
        p.ledger
            .setPaymentStatus("w", newId(), p.books().payments.single().id, PaymentStatus.REVERSED, "x")
            .refused(Problem.STILL_IN_USE)
    }

    @Test
    fun `quote contract instalments and cancellation`() = runTest {
        p.wedding()
        p.bank()
        p.vendor("Noorani")
        p.vendor("Prism")
        val c = p.cat("music")
        p.ledger
            .saveQuote(
                "w",
                newId(),
                Quote("q1", "w", "Noorani", "Audio", c, base = 115_000.rupees, taxBp = 1800, taxIncluded = true),
                listOf(QuoteLine("l1", "w", "q1", "DG backup")),
            )
            .ok()
        p.ledger
            .saveQuote(
                "w",
                newId(),
                Quote("q2", "w", "Prism", "audio", c, base = 128_000.rupees, taxBp = 1800),
                listOf(QuoteLine("l2", "w", "q2", "DG backup", 12_000.rupees, included = false)),
            )
            .ok()
        assertEquals(
            "the design's example: 1,15,000 against 1,63,040",
            listOf(115_000.rupees, 163_040.rupees),
            p.books().quotes.sortedBy { it.total }.map { it.total },
        )
        p.ledger.chooseQuote("w", newId(), "q1", "k").ok()
        val k = p.books().contract("k")!!
        assertEquals(ContractStatus.DRAFT, k.status)
        assertEquals(Money.ZERO, p.books().committed)
        p.ledger.saveContract("w", newId(), k.copy(status = ContractStatus.SIGNED, agreed = 100_000.rupees)).ok()
        p.books().run {
            assertEquals(100_000.rupees, committed)
            assertEquals(15_000.rupees, savings.single().second)
            assertEquals(VendorStage.BOOKED, vendor("Noorani")!!.stage)
        }
        fun m(id: String, a: Int) = Milestone(id, "w", Side.SHARED, id, a.rupees, p.clock.day.plusDays(9))
        p.ledger
            .saveMilestones("w", newId(), "k", listOf(m("a", 30_000), m("b", 60_000)))
            .refused(Problem.SPLIT_MISMATCH, "+₹10,000")
        p.ledger.saveMilestones("w", newId(), "k", listOf(m("a", 30_000), m("b", 70_000))).ok()
        p.ledger.pay("w", newId(), NewPayment(p.payment(30_000.rupees, "Noorani").copy(milestoneId = "a"))).ok()
        assertEquals(70_000.rupees, p.books().dues.sumMoney { it.amount })
        p.ledger.saveMilestones("w", newId(), "k", listOf(m("c", 100_000))).refused(Problem.STILL_IN_USE)
        p.ledger.cancelContract("w", newId(), "k", 12_000.rupees, null, p.clock.day, "date moved").ok()
        p.books().run {
            assertEquals(12_000.rupees, total.actual)
            assertEquals(Money.ZERO, total.due)
            assertEquals("18,000 is owed back", 18_000.rupees, vendorLine("Noorani")!!.overpaid)
            assertTrue(dues.isEmpty())
            assertEquals(Money.ZERO, committed)
            assertTrue(isSound)
        }
    }

    @Test
    fun `deposits accounts relatives and closing`() = runTest {
        p.wedding(budget = 100_000.rupees)
        p.bank(100_000.rupees)
        p.vendor("Lawn")
        p.ledger
            .addDeposit(
                "w",
                newId(),
                Deposit("d", "w", Side.SHARED, "Damage deposit", 50_000.rupees, p.clock.day, "bank", "Lawn"),
            )
            .ok()
        p.ledger
            .closeDeposit(
                "w",
                newId(),
                "d",
                45_000.rupees,
                6_000.rupees,
                p.clock.day,
                "bank",
                p.cat("damage"),
                "broken lamp",
            )
            .refused(Problem.MORE_THAN_HELD)
        p.ledger.close("w", newId(), false).refused(Problem.STILL_IN_USE)
        p.ledger
            .closeDeposit(
                "w",
                newId(),
                "d",
                44_000.rupees,
                6_000.rupees,
                p.clock.day,
                "bank",
                p.cat("damage"),
                "broken lamp",
            )
            .ok()
        p.books().run {
            assertEquals(6_000.rupees, total.actual)
            assertEquals(Money.ZERO, total.due)
            assertEquals(94_000.rupees, cash)
        }
        p.ledger.reverseExpense("w", newId(), p.books().expenses.single().id, "x").refused(Problem.STILL_IN_USE)
        p.ledger.saveMember("w", newId(), Member("m", "w", Side.SHARED, "Rajeev Uncle")).ok()
        p.expense(18_500.rupees, "transport", id = "cab").ok()
        p.ledger
            .pay(
                "w",
                newId(),
                NewPayment(
                    p.payment(18_500.rupees, account = null, id = "own").copy(funding = Funding.MEMBER, memberId = "m"),
                    listOf("cab" to 18_500.rupees),
                ),
            )
            .ok()
        p.ledger
            .reimburse("w", newId(), Reimbursement("r", "w", "m", 18_501.rupees, p.clock.day, "bank"))
            .refused(Problem.MORE_THAN_DUE, "₹18,500")
        p.ledger.reimburse("w", newId(), Reimbursement("r", "w", "m", 18_500.rupees, p.clock.day, "bank")).ok()
        p.ledger.setPaymentStatus("w", newId(), "own", PaymentStatus.REVERSED, "wrong").refused(Problem.STILL_IN_USE)
        assertTrue(p.books().closing.isReady)
        p.ledger.close("w", newId(), false).ok()
        p.expense(1.rupees).refused(Problem.WEDDING_LOCKED)
        p.ledger.setStatus("w", newId(), WeddingStatus.ARCHIVED).ok()
        assertEquals(24_500.rupees, p.books().total.actual)
        p.ledger.setStatus("w", newId(), WeddingStatus.ACTIVE).ok()
        assertTrue(p.expense(1.rupees).isDone)
    }

    @Test
    fun `budget moves locks and approvals`() = runTest {
        p.wedding(budget = 1_500_000.rupees)
        val a = p.cat("transport")
        val b = p.cat("decor")
        p.ledger.setCaps("w", newId(), mapOf(a to 120_000.rupees, b to 180_000.rupees)).ok()
        p.ledger.moveCap("w", newId(), a, b, 45_000.rupees).ok()
        assertEquals(listOf(75_000.rupees, 225_000.rupees), listOf(a, b).map { p.books().category(it)!!.cap })
        assertEquals(300_000.rupees, p.books().caps)
        p.ledger.moveCap("w", newId(), a, b, 75_001.rupees).refused(Problem.MORE_THAN_AVAILABLE)
        p.ledger.requestCap("w", newId(), b, 45_000.rupees, "Lighting", "Rohan").ok()
        assertEquals("waiting has no effect", 225_000.rupees, p.books().category(b)!!.cap)
        val r = p.books().approvals.single()
        p.ledger.decideCap("w", newId(), r.id, true, "Meera").ok()
        assertEquals(270_000.rupees, p.books().category(b)!!.cap)
        p.ledger.decideCap("w", newId(), r.id, true, "Meera").refused(Problem.ALREADY_RECORDED)
        p.ledger.setBudget("w", newId(), 1_500_000.rupees, 150_000.rupees).ok()
        p.ledger.drawReserve("w", newId(), b, 15_000.rupees, "flowers").ok()
        assertEquals(135_000.rupees, p.books().reserveLeft)
        p.ledger.drawReserve("w", newId(), b, 135_001.rupees, "x").refused(Problem.MORE_THAN_AVAILABLE)
        p.ledger.setBudget("w", newId(), 1_500_000.rupees, 14_999.rupees).refused(Problem.STILL_IN_USE)
        p.ledger.lockCategories("w", newId(), mapOf(b to true)).ok()
        p.expense(1.rupees, "decor").refused(Problem.CATEGORY_LOCKED)
        p.ledger.setCaps("w", newId(), mapOf(b to 1.rupees)).refused(Problem.CATEGORY_LOCKED)
        assertEquals(
            5,
            p.books().budgetChanges.count { it.categoryId == b || it.toCategoryId == b } +
                0 +
                p.books().budgetChanges.count { it.kind == BudgetChangeKind.RESERVE },
        )
    }

    @Test
    fun `doubles have to be confirmed`() = runTest {
        p.wedding()
        p.bank()
        p.vendor("Noor")
        p.expense(10.rupees, vendor = "Noor", invoice = "A-1").ok()
        p.expense(10.rupees, vendor = "Noor", invoice = "a-1 ").refused(Problem.DUPLICATE)
        p.expense(10.rupees, invoice = "a-1").ok()
        p.ledger.pay("w", newId(), NewPayment(p.payment(5.rupees, ref = "UTR9"))).ok()
        p.ledger.pay("w", newId(), NewPayment(p.payment(5.rupees, ref = "utr9"))).refused(Problem.DUPLICATE)
        p.ledger.pay("w", newId(), NewPayment(p.payment(5.rupees, ref = "utr9"), evenIfDouble = true)).ok()
    }

    @Test
    fun `Mahr stays beside the books`() = runTest {
        p.wedding()
        p.bank()
        val before = p.books().cash
        p.ledger.saveMahr("w", newId(), Mahr("h", "w", 100_000.rupees, 100_000.rupees, deferredGoldMg = 50_000)).ok()
        p.ledger
            .payMahr("w", newId(), MahrPayment("1", "w", "h", MahrPart.PROMPT, 75_000.rupees, date = p.clock.day))
            .ok()
        p.ledger
            .payMahr("w", newId(), MahrPayment("2", "w", "h", MahrPart.PROMPT, 25_001.rupees, date = p.clock.day))
            .refused(Problem.MORE_THAN_DUE, "₹25,000")
        p.ledger
            .payMahr("w", newId(), MahrPayment("3", "w", "h", MahrPart.DEFERRED, goldMg = 50_001, date = p.clock.day))
            .refused(Problem.MORE_THAN_DUE)
        p.books().run {
            assertEquals(Money.ZERO, total.actual)
            assertEquals(before, cash)
            assertTrue(gifts.isEmpty())
        }
        assertTrue(
            "the common history says nothing about it",
            p.dao.listAuditEntry("w").none { "mahr" in (it.record + it.title + it.after).lowercase() },
        )
        p.ledger.saveMahr("w", newId(), Mahr("h", "w", 74_999.rupees, 100_000.rupees)).refused(Problem.STILL_IN_USE)
        p.ledger.saveMahr("w", newId(), Mahr("i", "w")).refused(Problem.DUPLICATE)
    }

    @Test
    fun `a weekly payment plans the next one, up to the wedding and once`() = runTest {
        p.wedding()
        p.bank()
        p.vendor("Shuttle")
        val on = p.clock.day
        p.ledger
            .saveMilestone(
                "w",
                newId(),
                Milestone(
                    "a",
                    "w",
                    Side.SHARED,
                    "Weekly retainer",
                    15_000.rupees,
                    on,
                    "Shuttle",
                    repeat = Repeat.WEEKLY,
                ),
            )
            .ok()
        p.ledger.pay("w", newId(), NewPayment(p.payment(5_000.rupees, "Shuttle").copy(milestoneId = "a"))).ok()
        assertEquals("half paid plans nothing", 1, p.books().milestones.size)
        p.ledger.pay("w", newId(), NewPayment(p.payment(10_000.rupees, "Shuttle").copy(milestoneId = "a"))).ok()
        p.books().dues.single().run {
            assertEquals(on.plusWeeks(1), this.on)
            assertEquals(15_000.rupees, amount)
            assertEquals(Repeat.WEEKLY, milestone!!.repeat)
        }
        assertEquals("a plan is no expense", Money.ZERO, p.books().total.actual)
        repeat(9) {
            val next = p.books().dues.firstOrNull()?.milestone ?: return@repeat
            p.ledger.pay("w", newId(), NewPayment(p.payment(15_000.rupees, "Shuttle").copy(milestoneId = next.id))).ok()
        }
        assertTrue(p.books().dues.isEmpty())
        assertEquals("six weeks to the wedding and the first day", 7, p.books().milestones.size)
    }

    @Test
    fun `a task that repeats moves on and leaves a finished copy, until the wedding is over`() = runTest {
        p.wedding()
        val on = p.clock.day
        p.registry
            .save(
                "w",
                newId(),
                Task(
                    "t",
                    "w",
                    Side.SHARED,
                    "Look at the budget",
                    dueOn = on,
                    repeat = Repeat.WEEKLY,
                    remind = true,
                    snoozedUntil = 5,
                ),
            )
            .ok()
        suspend fun task(id: String) = p.dao.getTask("w", id)!!
        p.registry.finishTask("w", "tap", "t").ok()
        p.registry.finishTask("w", "tap", "t").ok()
        task("t").run {
            assertEquals("two taps count once", on.plusWeeks(1), dueOn)
            assertNull(doneAt)
            assertNull(snoozedUntil)
        }
        assertEquals(1, p.dao.listTask("w").count { it.doneAt != null && it.repeat == Repeat.NONE })
        p.clock.day = on.plusDays(20)
        p.registry.finishTask("w", newId(), "t").ok()
        assertEquals("weeks that were missed aren't made up for", on.plusWeeks(3), task("t").dueOn)
        p.clock.day = on.plusDays(42)
        p.registry.finishTask("w", newId(), "t").ok()
        assertNotNull("after the wedding it simply ends", task("t").doneAt)
        p.registry.reopenTask("w", newId(), "t").ok()
        assertNull(task("t").doneAt)
        val end = java.time.LocalDate.of(2027, 1, 31)
        p.clock.day = end.minusDays(1)
        p.registry
            .save(
                "w",
                newId(),
                Task(
                    "m",
                    "w",
                    Side.SHARED,
                    "Rent",
                    dueOn = java.time.LocalDate.of(2026, 12, 31),
                    repeat = Repeat.MONTHLY,
                ),
            )
            .ok()
        p.registry.finishTask("w", newId(), "m").ok()
        assertEquals("the last of the month stays the last", end, task("m").dueOn)
    }

    @Test
    fun `a reminder can only be put off into the future`() = runTest {
        p.wedding()
        p.registry.save("w", newId(), Task("t", "w", Side.SHARED, "Call")).ok()
        p.registry.snoozeTask("w", newId(), "t", 1).refused(Problem.DATE_ORDER)
        val later = p.clock.nowMillis() + 3_600_000
        p.registry.snoozeTask("w", newId(), "t", later).ok()
        p.dao.getTask("w", "t")!!.run {
            assertTrue(remind)
            assertEquals(later, snoozedUntil)
        }
    }
}
