package com.wedledger.core.finance

import com.wedledger.core.common.RefusedException
import com.wedledger.core.model.*
import com.wedledger.core.testing.PaperLedger
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

/**
 * Random weddings: whatever people do, in whatever order, the books must agree with themselves and with a separate
 * count of the cash.
 */
class BooksPropertyTest {
    private fun run(seed: Int, steps: Int) {
        val x = Random(seed)
        val l = PaperLedger(Mode.BOTH, budget = 1_000_000.rupees)
        val sides = Side.entries
        fun side() = sides[x.nextInt(4)]
        fun money(max: Long = 50_000_00) = Money(x.nextLong(1, max))
        val cats =
            List(4) { l.category("c$it", money()) }
                .let { it + l.category("child", parent = it[0]) + l.category("dana", nature = Nature.DONATION) }
        val acc = List(4) { l.account("a$it", money(), side = sides[it]) }
        val ven = List(4) { l.vendor("v$it", sides[it]) }
        val mem = List(2) { l.member("m$it", side()) }
        val cer = List(2) { l.ceremony("y$it", side = side()) }
        val bills = ArrayList<Expense>()
        val pays = ArrayList<Payment>()
        val deps = ArrayList<Deposit>()
        val loans = ArrayList<Loan>()
        val pledges = ArrayList<Contribution>()
        var refusals = 0
        // An independent till: only what really goes in or out of an account.
        var till = acc.sumMoney { it.opening }
        fun <T> any(list: List<T>) = if (list.isEmpty()) null else list[x.nextInt(list.size)]
        fun live(e: Expense) = l.r.expenses.first { it.id == e.id }.status == EntryStatus.ACTIVE
        repeat(steps) {
            try {
                when (x.nextInt(17)) {
                    0,
                    1,
                    2 -> {
                        val m = money()
                        val s = side()
                        val g = Money(x.nextLong(0, m.paise + 1))
                        bills +=
                            l.bill(
                                m,
                                any(cats)!!,
                                any(ven).takeIf { x.nextBoolean() },
                                s,
                                any(cer).takeIf { x.nextBoolean() },
                                split =
                                    if (s == Side.SHARED && x.nextBoolean()) mapOf(Side.GROOM to g, Side.BRIDE to m - g)
                                    else emptyMap(),
                            )
                    }
                    3,
                    4,
                    5 ->
                        any(bills.filter(::live))?.let { e ->
                            val m = money()
                            val p = l.pay(m, any(acc), on = e)
                            pays += p
                            till -= m
                        }
                    6 -> {
                        val m = money()
                        pays += l.pay(m, any(acc), any(ven))
                        till -= m
                    }
                    7 -> {
                        val p = any(pays)
                        val e = any(bills.filter(::live))
                        if (p != null && e != null) l.allocate(p, e, money(10_000_00))
                    }
                    8 ->
                        any(bills.filter(::live))?.let {
                            l.credit(it, money(20_000_00), CreditKind.entries[x.nextInt(4)])
                        }
                    9 ->
                        any(pays)?.let { p ->
                            val m = money(5_000_00)
                            l.refund(p, m, any(acc)!!)
                            till += m
                        }
                    10 ->
                        any(pays)?.let { p ->
                            val now = l.r.payments.first { it.id == p.id }
                            val s = PaymentStatus.entries[x.nextInt(5)]
                            l.status(now, s)
                            if (now.funding == Funding.ACCOUNT) {
                                if (now.status.counts && !s.counts) till += now.amount
                                if (!now.status.counts && s.counts) till -= now.amount
                            }
                        }
                    11 -> any(bills.filter(::live))?.let { l.reverse(it) }
                    12 -> {
                        val m = money()
                        deps += l.deposit(m, any(acc)!!, any(ven))
                        till -= m
                    }
                    13 ->
                        any(deps)?.let { d ->
                            val m = money(30_000_00)
                            if (x.nextBoolean()) {
                                l.depositBack(d, m, any(acc)!!)
                                till += m
                            } else bills += l.depositKept(d, m, cats[1])
                        }
                    14 -> {
                        l.transfer(acc[x.nextInt(4)], acc[x.nextInt(4)], money())
                        val p = l.pledge("p", money())
                        pledges += p
                        any(pledges)?.let {
                            val m = money()
                            l.receive(it, m, any(acc)!!)
                            till += m
                        }
                    }
                    15 -> {
                        val m = money()
                        loans += l.loan(m, any(acc)!!)
                        till += m
                        any(loans)?.let {
                            val a = money(9_000_00)
                            val i = money(900_00)
                            l.repay(it, a, i, any(acc)!!)
                            till -= a + i
                        }
                    }
                    16 ->
                        any(mem)?.let { m ->
                            any(bills.filter(::live))?.let { e ->
                                val a = l.books.due(e)
                                if (a.isPositive) pays += l.pay(Money(x.nextLong(1, a.paise + 1)), by = m, on = e)
                            }
                            val a = money(5_000_00)
                            l.reimburse(m, a, any(acc)!!)
                            till -= a
                        }
                }
            } catch (e: RefusedException) {
                refusals++
            }
        }
        // Everything together, and again as each family alone sees it.
        for (mode in Mode.entries) Books(l.r.copy(wedding = l.r.wedding.copy(mode = mode)), l.today).let { b ->
            assertEquals("seed $seed $mode", emptyList<Proof>(), b.proofs.filter { !it.holds })
            assertTrue("seed $seed $mode", b.isSound)
            if (mode == Mode.BOTH) {
                assertEquals("seed $seed till", till, b.byAccount.sumMoney { it.balance })
                val f = b.families
                assertEquals(
                    "seed $seed",
                    f.groomShare +
                        f.brideShare +
                        f.undivided +
                        b.expenses.filter { it.side == Side.OWN && b.splits(it).isEmpty() }.sumMoney(b::net),
                    b.total.actual + b.donations.actual,
                )
            }
            assertEquals("seed $seed dues", b.expenses.sumMoney(b::due), b.dues.sumMoney { it.amount })
        }
        assertTrue("seed $seed tried something that isn't allowed", refusals > 0)
    }

    @Test
    fun `random weddings one`() {
        for (s in 0 until 150) run(s, 120)
    }

    @Test
    fun `random weddings two`() {
        for (s in 1_000 until 1_150) run(s, 120)
    }

    @Test
    fun `ten thousand bills and payments`() {
        val x = Random(5)
        val day = LocalDate.of(2026, 1, 1)
        val l = PaperLedger()
        val c = List(20) { l.category("c$it") }
        val v = List(1_000) { l.vendor("v$it") }
        val a = l.account("a", 1.rupees)
        val e =
            List(10_000) {
                Expense(
                    "e$it",
                    "w",
                    Side.SHARED,
                    "bill $it",
                    Money(x.nextLong(100, 9_999_999)),
                    day.plusDays(it % 360L),
                    c[it % 20].id,
                    vendorId = v[it % 1_000].id,
                )
            }
        val p = e.map {
            Payment(
                "p${it.id}",
                "w",
                Side.SHARED,
                it.amount,
                it.date,
                Method.UPI,
                "x",
                accountId = a.id,
                vendorId = it.vendorId,
            )
        }
        val r =
            l.r.copy(
                expenses = e,
                payments = p,
                allocations = e.map { Allocation("l${it.id}", "w", "p${it.id}", it.id, it.amount) },
            )
        repeat(3) { Books(r, day).isSound }
        val t = System.nanoTime()
        val b = Books(r, day)
        assertTrue(b.isSound)
        b.byCategory
        b.byVendor
        b.dues
        b.byAccount
        val ms = (System.nanoTime() - t) / 1_000_000
        println("MEASURED books of 10,000 bills and 10,000 payments: $ms ms on this computer")
        assertEquals(Money.ZERO, b.total.due)
        assertTrue("$ms ms", ms < 1_500)
    }
}
