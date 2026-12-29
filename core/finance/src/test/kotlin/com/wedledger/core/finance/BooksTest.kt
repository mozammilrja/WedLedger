package com.wedledger.core.finance

import com.wedledger.core.common.Problem
import com.wedledger.core.common.RefusedException
import com.wedledger.core.model.*
import com.wedledger.core.testing.PaperLedger
import org.junit.Assert.*
import org.junit.Test

class BooksTest {
    private fun refused(p: Problem, block: () -> Unit) =
        assertEquals(p, assertThrows(RefusedException::class.java) { block() }.issues.first().problem)

    private fun Books.sound() {
        assertEquals(emptyList<Proof>(), proofs.filter { !it.holds })
        assertTrue(isSound)
    }

    @Test
    fun `wedding fixture`() {
        val l = PaperLedger(budget = 1_500_000.rupees)
        val bank = l.account("Pool", 1_000_000.rupees)
        val bills =
            listOf(
                    "Catering" to 300_000,
                    "Venue" to 225_000,
                    "Jewellery" to 200_000,
                    "Clothing" to 100_000,
                    "Decoration" to 150_000,
                )
                .map { (n, a) -> l.bill(a.rupees, l.category(n), l.vendor(n)) }
        listOf(175_000, 150_000, 200_000, 75_000, 50_000).forEachIndexed { i, a ->
            l.pay(a.rupees, bank, on = bills[i])
        }
        val b = l.books
        assertEquals(1_500_000.rupees, b.budget)
        assertEquals(975_000.rupees, b.total.actual)
        assertEquals(650_000.rupees, b.total.paid)
        assertEquals(325_000.rupees, b.total.due)
        assertEquals(525_000.rupees, b.remaining)
        assertEquals(6500, b.usedBp)
        assertEquals(350_000.rupees, b.cash)
        assertEquals(125_000.rupees, b.byCategory.first().sum.due)
        b.sound()
    }

    @Test
    fun `grocery fixture and self-managed catering fixture stay separate`() {
        val g = PaperLedger()
        val cap = g.category("Groceries", 150_000.rupees)
        val bank = g.account("Pool")
        val s = g.vendor("Kirana", kind = VendorKind.SUPPLIER)
        val a = g.bill(65_000.rupees, cap, s)
        val b = g.bill(40_000.rupees, cap, s)
        g.pay(65_000.rupees, bank, on = a)
        g.pay(15_000.rupees, bank, on = b)
        g.books.categoryLine(cap.id)!!.run {
            assertEquals(105_000.rupees, sum.actual)
            assertEquals(80_000.rupees, sum.paid)
            assertEquals(25_000.rupees, sum.due)
            assertEquals(45_000.rupees, left)
        }
        assertEquals(25_000.rupees, g.books.vendorLine(s.id)!!.due)
        val c = PaperLedger()
        val catering = c.category("Catering", 200_000.rupees)
        listOf(
                "Ingredients" to 105_000,
                "Cooking labour" to 25_000,
                "Equipment rental" to 12_000,
                "Serving staff" to 8_000,
                "Fuel and electricity" to 6_000,
                "Water and disposables" to 5_000,
                "Transport and other" to 4_000,
            )
            .forEach { (n, m) -> c.bill(m.rupees, c.category(n, parent = catering)) }
        c.books.categoryLine(catering.id)!!.run {
            assertEquals(165_000.rupees, sum.actual)
            assertEquals(330.rupees, sum.actual.per(500))
            assertEquals(35_000.rupees, left)
        }
        assertEquals(7, c.books.byChild(catering.id).size)
        assertEquals("a child's cap isn't added to the budget", 200_000.rupees, c.books.caps)
        c.books.sound()
        // The design's own example: 2,29,900 of groceries and 1,43,900 of labour, gas and rent for 500 guests.
        assertEquals(Money(74_760), (229_900.rupees + 143_900.rupees).per(500))
    }

    @Test
    fun `private Mahr fixture never touches the wedding's books`() {
        val m = Mahr("h", "w", prompt = 100_000.rupees, deferred = 100_000.rupees)
        val b =
            MahrBook(
                m,
                listOf(
                    MahrPayment("1", "w", "h", MahrPart.PROMPT, 75_000.rupees, date = java.time.LocalDate.EPOCH),
                    MahrPayment(
                        "2",
                        "w",
                        "h",
                        MahrPart.PROMPT,
                        9.rupees,
                        date = java.time.LocalDate.EPOCH,
                        status = EntryStatus.REVERSED,
                    ),
                    MahrPayment("3", "w", "other", MahrPart.PROMPT, 9.rupees, date = java.time.LocalDate.EPOCH),
                ),
            )
        assertEquals(200_000.rupees, b.agreed)
        assertEquals(75_000.rupees, b.paid)
        assertEquals(125_000.rupees, b.open)
        assertEquals(25_000.rupees, b.open(MahrPart.PROMPT))
        assertFalse(b.isSettled)
        assertTrue(
            "the engine's records have no place for it",
            MoneyRecords::class.java.declaredFields.none { "mahr" in it.name.lowercase() },
        )
    }

    @Test
    fun `an advance is no expense, and paying a bill adds none`() {
        val l = PaperLedger()
        val c = l.category("Venue")
        val bank = l.account("Bank", 500_000.rupees)
        val v = l.vendor("Lawn")
        val token = l.pay(50_000.rupees, bank, v)
        assertEquals(Money.ZERO, l.books.total.actual)
        assertEquals(50_000.rupees, l.books.advanceTotal)
        assertEquals(50_000.rupees, l.books.vendorLine(v.id)!!.advance)
        val e = l.bill(225_000.rupees, c, v)
        assertEquals(225_000.rupees, l.books.total.due)
        l.allocate(token, e, 50_000.rupees)
        l.pay(100_000.rupees, bank, on = e)
        l.books.run {
            assertEquals(225_000.rupees, total.actual)
            assertEquals(150_000.rupees, total.paid)
            assertEquals(75_000.rupees, total.due)
            assertEquals(Money.ZERO, advanceTotal)
            assertEquals(350_000.rupees, cash)
            sound()
        }
        refused(Problem.MORE_THAN_DUE) { l.pay(75_001.rupees, bank, on = e) }
        refused(Problem.MORE_THAN_UNALLOCATED) { l.allocate(token, e, 1.rupees) }
        refused(Problem.NOT_POSITIVE) { l.pay(Money.ZERO, bank, on = e) }
        refused(Problem.NOT_POSITIVE) { l.bill(-(1.rupees), c) }
        refused(Problem.TOO_LARGE) { l.bill(Money(Long.MAX_VALUE), c) }
    }

    @Test
    fun `a bounced or post-dated cheque pays nothing`() {
        val l = PaperLedger()
        val bank = l.account("Bank", 100_000.rupees)
        val e = l.bill(75_000.rupees, l.category("Banquet"), l.vendor("Hall"))
        val p = l.pay(75_000.rupees, bank, on = e)
        assertEquals(Money.ZERO, l.books.total.due)
        l.status(p, PaymentStatus.BOUNCED)
        assertEquals(75_000.rupees, l.books.total.due)
        assertEquals(100_000.rupees, l.books.cash)
        l.pay(75_000.rupees, bank, e.vendorId?.let { l.books.vendor(it) }, status = PaymentStatus.AWAITING)
        l.books.run {
            assertEquals(75_000.rupees, total.due)
            assertEquals(75_000.rupees, byAccount.first().awaiting)
            assertEquals(100_000.rupees, cash)
            sound()
        }
    }

    @Test
    fun `goods sent back after paying lower the cost and leave a credit with the supplier`() {
        val l = PaperLedger()
        val bank = l.account("Bank", 50_000.rupees)
        val c = l.category("Groceries")
        val s = l.vendor("Kirana")
        val e = l.bill(20_000.rupees, c, s)
        val p = l.pay(20_000.rupees, bank, on = e)
        l.credit(e, 5_000.rupees)
        l.books.run {
            assertEquals(15_000.rupees, total.actual)
            assertEquals(Money.ZERO, total.due)
            assertEquals(5_000.rupees, unallocated(p))
            assertEquals(5_000.rupees, vendorLine(s.id)!!.overpaid)
            sound()
        }
        l.refund(p, 3_000.rupees, bank)
        l.books.run {
            assertEquals(2_000.rupees, advanceTotal)
            assertEquals(33_000.rupees, cash)
            assertEquals(17_000.rupees, vendorLine(s.id)!!.paid)
            sound()
        }
        refused(Problem.MORE_THAN_UNALLOCATED) { l.refund(p, 2_001.rupees, bank) }
        refused(Problem.MORE_THAN_BOUGHT) { l.credit(e, 15_001.rupees) }
        val next = l.bill(2_000.rupees, c, s)
        l.allocate(p, next, 2_000.rupees)
        l.books.run {
            assertEquals(Money.ZERO, advanceTotal)
            assertEquals(Money.ZERO, total.due)
            sound()
        }
        l.refund(l.pay(500.rupees, bank, s), 500.rupees, bank, RefundStatus.EXPECTED)
        assertEquals("an expected refund isn't money yet", 500.rupees, l.books.vendorLine(s.id)!!.refundExpected)
    }

    @Test
    fun `a deposit stays the family's until part of it is kept`() {
        val l = PaperLedger()
        val bank = l.account("Bank", 100_000.rupees)
        val v = l.vendor("Lawn")
        val d = l.deposit(50_000.rupees, bank, v)
        val c = l.category("Damage")
        l.books.run {
            assertEquals(Money.ZERO, total.actual)
            assertEquals(50_000.rupees, depositsHeld)
            assertEquals(50_000.rupees, cash)
        }
        l.depositKept(d, 8_000.rupees, c)
        l.depositBack(d, 42_000.rupees, bank)
        l.books.run {
            assertEquals(8_000.rupees, total.actual)
            assertEquals(Money.ZERO, total.due)
            assertEquals(Money.ZERO, depositsHeld)
            assertEquals(92_000.rupees, cash)
            sound()
        }
        refused(Problem.MORE_THAN_HELD) { l.depositBack(d, 1.rupees, bank) }
    }

    @Test
    fun `transfers loans pledges and gifts are neither income nor expense`() {
        val l = PaperLedger()
        val bank = l.account("Bank", 200_000.rupees)
        val purse = l.account("Cash", kind = AccountKind.CASH)
        l.transfer(bank, purse, 85_000.rupees)
        val p = l.pledge("Parents", 300_000.rupees)
        assertEquals("a promise is no money", 200_000.rupees, l.books.cash)
        l.receive(p, 200_000.rupees, bank)
        l.books.run {
            assertEquals(200_000.rupees, contributed)
            assertEquals(100_000.rupees, pledgedOpen)
        }
        val loan = l.loan(100_000.rupees, bank)
        l.repay(loan, 10_000.rupees, 1_000.rupees, bank)
        refused(Problem.MORE_THAN_DUE) { l.repay(loan, 90_001.rupees, Money.ZERO, bank) }
        l.gift(21_000.rupees, GiftKind.CASH, purse)
        l.gift(40_000.rupees, GiftKind.JEWELLERY)
        l.gift(null, GiftKind.PHYSICAL)
        val given = l.bill(5_000.rupees, l.category("Return gifts"))
        l.gift(5_000.rupees, GiftKind.PHYSICAL, direction = Direction.GIVEN, bought = given)
        l.books.run {
            assertEquals("a bought gift is counted once", 5_000.rupees, total.actual)
            assertEquals(21_000.rupees, giftMoney)
            assertEquals(2, giftObjects.size)
            assertEquals(106_000.rupees, byAccount.last().balance)
            assertEquals((200_000 - 85_000 + 200_000 + 100_000 - 11_000).rupees, byAccount.first().balance)
            assertEquals(90_000.rupees, loans.single().open)
            sound()
        }
    }

    @Test
    fun `what a relative paid is owed to them, once`() {
        val l = PaperLedger()
        val bank = l.account("Bank", 50_000.rupees)
        val uncle = l.member("Rajeev Uncle")
        val e = l.bill(18_500.rupees, l.category("Transport"))
        l.pay(18_500.rupees, by = uncle, on = e)
        l.books.run {
            assertEquals(Money.ZERO, total.due)
            assertEquals(50_000.rupees, cash)
            assertEquals(18_500.rupees, byMember.single().due)
        }
        l.reimburse(uncle, 10_000.rupees, bank)
        l.books.run {
            assertEquals("paying back is no second expense", 18_500.rupees, total.actual)
            assertEquals(8_500.rupees, byMember.single().due)
            assertEquals(40_000.rupees, cash)
            sound()
        }
        refused(Problem.MORE_THAN_DUE) { l.reimburse(uncle, 8_501.rupees, bank) }
    }

    @Test
    fun `nothing is ever divided in half by itself`() {
        val l = PaperLedger(Mode.BOTH)
        val c = l.category("Venue")
        val g = l.account("Groom", side = Side.GROOM)
        val b = l.account("Bride", side = Side.BRIDE)
        val open = l.bill(100_000.rupees, c)
        l.pay(100_000.rupees, g, on = open)
        l.books.families.run {
            assertEquals(100_000.rupees, undivided)
            assertEquals(Money.ZERO, groomOwesBride)
            assertEquals(Money.ZERO, groomShare)
        }
        assertTrue(l.books.findings.any { it is Finding.Undivided })
        refused(Problem.SPLIT_MISMATCH) {
            l.bill(200_000.rupees, c, split = mapOf(Side.GROOM to 100_000.rupees, Side.BRIDE to 99_999.rupees))
        }
        // The design's 60 : 40 example: 2,00,000 shared as 1,20,000 and 80,000.
        val e = l.bill(200_000.rupees, c, split = mapOf(Side.GROOM to 120_000.rupees, Side.BRIDE to 80_000.rupees))
        l.pay(100_000.rupees, g, on = e)
        l.pay(100_000.rupees, b, on = e)
        l.books.families.run {
            assertEquals(120_000.rupees, groomShare)
            assertEquals(20_000.rupees, groomOwesBride)
        }
        l.transfer(g, b, 20_000.rupees)
        assertEquals(Money.ZERO, l.books.families.groomOwesBride)
        val pool = l.account("Pool")
        val x = l.bill(1_000.rupees, c, split = mapOf(Side.GROOM to 600.rupees, Side.BRIDE to 400.rupees))
        l.pay(1_000.rupees, pool, on = x)
        assertEquals("the common purse pays for both", Money.ZERO, l.books.families.groomOwesBride)
        l.books.sound()
    }

    @Test
    fun `one family's books need and show nothing of the other`() {
        for ((mine, theirs, mode) in
            listOf(Triple(Side.GROOM, Side.BRIDE, Mode.GROOM), Triple(Side.BRIDE, Side.GROOM, Mode.BRIDE))) {
            val l = PaperLedger(mode)
            val c = l.category("All")
            val a = l.account("Mine", 90_000.rupees, side = mine)
            val o = l.account("Theirs", 70_000.rupees, side = theirs)
            l.pay(10_000.rupees, a, on = l.bill(30_000.rupees, c, side = mine))
            l.bill(99_000.rupees, c, side = theirs)
            l.vendor("Theirs", theirs)
            val shared = l.bill(50_000.rupees, c)
            l.pay(20_000.rupees, o, on = shared)
            l.books.run {
                assertEquals(80_000.rupees, total.actual)
                assertEquals("their payment on the shared bill still counts on that bill", 50_000.rupees, total.due)
                assertEquals(80_000.rupees, cash)
                assertTrue(vendors.isEmpty())
                assertEquals(1, accounts.size)
                assertEquals(1, payments.size)
                sound()
            }
            l.r = l.r.copy(wedding = l.r.wedding.copy(mode = Mode.BOTH))
            l.books.run {
                assertEquals("nothing was lost or reassigned", 179_000.rupees, total.actual)
                assertEquals(theirs, expenses.first { it.amount == 99_000.rupees }.side)
            }
        }
    }

    @Test
    fun `a contract is a commitment and its bill isn't added to it`() {
        val l = PaperLedger()
        val c = l.category("Catering", 450_000.rupees)
        val v = l.vendor("Saffron")
        val bank = l.account("Bank", 900_000.rupees)
        val k = l.contract(v, 400_000.rupees, c)
        l.books.run {
            assertEquals(Money.ZERO, total.actual)
            assertEquals(400_000.rupees, committed)
            assertEquals(400_000.rupees, vendorLine(v.id)!!.due)
        }
        val m = l.milestone("Token", 120_000.rupees, l.today.minusDays(3), v, k)
        l.milestone("Event day", 280_000.rupees, l.today.plusDays(10), v, k)
        l.pay(120_000.rupees, bank, v, m = m)
        l.books.run {
            assertEquals(listOf(280_000.rupees), dues.map { it.amount })
            assertEquals(280_000.rupees, vendorLine(v.id)!!.due)
            assertEquals(3000, vendorLine(v.id)!!.paidBp)
        }
        val e = l.bill(400_000.rupees, c, v, k = k)
        l.books.run {
            assertEquals(400_000.rupees, vendorLine(v.id)!!.value)
            assertEquals(Money.ZERO, committed)
            assertEquals(400_000.rupees, byCategory.single().sum.actual)
            assertEquals("instalments and bill together are due once", 400_000.rupees, dues.sumMoney { it.amount })
        }
        l.allocate(l.books.payments.single(), e, 120_000.rupees)
        l.books.run {
            assertEquals(280_000.rupees, dues.sumMoney { it.amount })
            assertEquals(280_000.rupees, total.due)
            sound()
        }
        assertEquals(Money.ZERO, l.contract(v, 9.rupees, c, ContractStatus.DRAFT).let { l.books.unbilled(it) })
    }

    @Test
    fun `doubles are pointed out and not removed`() {
        val l = PaperLedger()
        val c = l.category("All")
        val v = l.vendor("Noor")
        val bank = l.account("Bank", 1_000.rupees)
        l.bill(5_000.rupees, c, v, invoice = "INV-7")
        l.bill(5_000.rupees, c, v, invoice = "inv-7 ")
        l.bill(700.rupees, c, title = "Tea")
        l.bill(700.rupees, c, title = "tea")
        l.pay(10.rupees, bank, v, ref = "UTR1")
        l.pay(20.rupees, bank, v, ref = "utr1")
        l.pay(30.rupees, bank, v, ref = "UTR2", status = PaymentStatus.UNVERIFIED)
        l.pay(2_000.rupees, bank)
        val f = l.books.findings
        assertEquals(1, f.count { it is Finding.SameInvoice })
        assertEquals(1, f.count { it is Finding.LooksDouble })
        assertEquals(1, f.count { it is Finding.SameReference })
        assertEquals(1, f.count { it is Finding.Unverified })
        assertEquals(1, f.count { it is Finding.BelowZero })
        assertEquals(11_400.rupees, l.books.total.actual)
    }

    @Test
    fun `overdue and coming payments`() {
        val l = PaperLedger()
        val c = l.category("All")
        val t = l.today
        l.bill(100.rupees, c, title = "late", dueOn = t.minusDays(1))
        l.bill(200.rupees, c, title = "today", dueOn = t)
        l.bill(300.rupees, c, title = "soon", dueOn = t.plusDays(30))
        l.bill(400.rupees, c, title = "later", dueOn = t.plusDays(31))
        l.bill(500.rupees, c, title = "open")
        l.books.run {
            assertEquals(listOf("late"), overdue.map { it.title })
            assertEquals(listOf("today", "soon"), dueWithin(30).map { it.title })
            assertEquals("open", dues.last().title)
            assertFalse(closing.isReady)
        }
    }

    @Test
    fun `pays the oldest bills first`() =
        assertEquals(
            listOf("a" to 100.rupees, "b" to 50.rupees),
            Rules.oldestFirst(
                150.rupees,
                listOf("a" to 100.rupees, "z" to Money.ZERO, "b" to 80.rupees, "c" to 10.rupees),
            ),
        )

    @Test
    fun `instalments of a loan`() {
        assertEquals(Money(8_884_879), LoanMath.emi(1_000_000.rupees, 1200, 12))
        assertEquals(Money(333_334), LoanMath.emi(10_000.rupees, 0, 3))
        for ((p, bp, n) in
            listOf(
                Triple(1_000_000, 1200, 12),
                Triple(500_000, 1050, 36),
                Triple(10_000, 0, 3),
                Triple(1, 9999, 60),
            )) LoanMath.schedule(p.rupees, bp, n).let { s ->
            assertEquals(p.rupees, s.sumMoney { it.principal })
            assertEquals(Money.ZERO, s.last().balance)
            assertEquals(n, s.size)
            assertTrue(s.none { it.balance.isNegative || it.interest.isNegative })
        }
    }
}
