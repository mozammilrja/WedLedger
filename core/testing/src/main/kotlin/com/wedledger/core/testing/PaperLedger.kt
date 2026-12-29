package com.wedledger.core.testing

import com.wedledger.core.common.Problem
import com.wedledger.core.common.RefusedException
import com.wedledger.core.common.refuse
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.MoneyRecords
import com.wedledger.core.finance.Rules
import com.wedledger.core.model.*
import java.time.LocalDate

/**
 * A wedding's books in memory, written under the same [Rules] as the real ones. Only for tests; nothing of this is in
 * the app.
 */
class PaperLedger(
    mode: Mode = Mode.BOTH,
    val today: LocalDate = LocalDate.of(2026, 12, 28),
    budget: Money? = null,
    reserve: Money? = null,
) {
    private var n = 0L

    private fun id(p: String) = p + ++n

    var r =
        MoneyRecords(
            Wedding(
                "w",
                "Aarav & Meera",
                mode = mode,
                budget = budget,
                reserve = reserve,
                startDate = today.plusDays(42),
            )
        )
    val books
        get() = Books(r, today)

    private fun check(i: com.wedledger.core.common.Issue?) {
        if (i != null) throw RefusedException(listOf(i))
    }

    fun category(name: String, cap: Money? = null, parent: Category? = null, nature: Nature = Nature.OPERATIONAL) =
        Category(id("c"), "w", name, cap = cap, parentId = parent?.id, nature = nature, position = n.toInt()).also {
            r = r.copy(categories = r.categories + it)
        }

    fun account(
        name: String,
        opening: Money = Money.ZERO,
        kind: AccountKind = AccountKind.BANK,
        side: Side = Side.SHARED,
    ) = Account(id("a"), "w", side, name, kind, opening = opening).also { r = r.copy(accounts = r.accounts + it) }

    fun vendor(name: String, side: Side = Side.SHARED, kind: VendorKind = VendorKind.VENDOR) =
        Vendor(id("v"), "w", side, kind, name).also { r = r.copy(vendors = r.vendors + it) }

    fun ceremony(name: String, budget: Money? = null, side: Side = Side.SHARED) =
        Ceremony(id("y"), "w", side, name, budget = budget, date = today.plusDays(42 + n)).also {
            r = r.copy(ceremonies = r.ceremonies + it)
        }

    fun member(name: String, side: Side = Side.SHARED) =
        Member(id("m"), "w", side, name).also { r = r.copy(members = r.members + it) }

    fun contract(v: Vendor, agreed: Money, category: Category? = null, status: ContractStatus = ContractStatus.SIGNED) =
        Contract(
                id("k"),
                "w",
                v.side,
                v.id,
                title = v.name,
                agreed = agreed,
                categoryId = category?.id,
                status = status,
            )
            .also { r = r.copy(contracts = r.contracts + it) }

    fun milestone(
        title: String,
        amount: Money,
        on: LocalDate?,
        v: Vendor? = null,
        k: Contract? = null,
        e: Expense? = null,
    ) =
        Milestone(id("t"), "w", v?.side ?: Side.SHARED, title, amount, on, v?.id, k?.id, e?.id).also {
            r = r.copy(milestones = r.milestones + it)
        }

    fun bill(
        amount: Money,
        c: Category,
        v: Vendor? = null,
        side: Side = v?.side ?: Side.SHARED,
        y: Ceremony? = null,
        k: Contract? = null,
        date: LocalDate = today,
        invoice: String = "",
        split: Map<Side, Money> = emptyMap(),
        title: String = v?.name ?: c.name,
        dueOn: LocalDate? = null,
    ): Expense {
        check(Rules.amount(amount))
        check(Rules.split(amount, split.values))
        val e =
            Expense(
                id("e"),
                "w",
                side,
                title,
                amount,
                date,
                c.id,
                y?.id,
                v?.id,
                k?.id,
                nature = c.nature,
                invoiceNo = invoice,
                dueOn = dueOn,
                createdAt = n,
            )
        r =
            r.copy(
                expenses = r.expenses + e,
                splits = r.splits + split.map { (s, m) -> ExpenseSplit(id("s"), "w", e.id, s, m) },
            )
        return e
    }

    fun pay(
        amount: Money,
        from: Account? = null,
        v: Vendor? = null,
        on: Expense? = null,
        by: Member? = null,
        deposit: Deposit? = null,
        m: Milestone? = null,
        ref: String = "",
        status: PaymentStatus = PaymentStatus.CLEARED,
        side: Side = from?.side ?: by?.side ?: Side.SHARED,
    ): Payment {
        check(Rules.amount(amount))
        val p =
            Payment(
                id("p"),
                "w",
                side,
                amount,
                today,
                Method.UPI,
                v?.name ?: on?.title ?: "",
                if (by != null) Funding.MEMBER else if (deposit != null) Funding.DEPOSIT else Funding.ACCOUNT,
                from?.id,
                by?.id,
                deposit?.id,
                v?.id ?: on?.vendorId,
                milestoneId = m?.id,
                reference = ref,
                status = status,
                createdAt = n,
            )
        if (on != null) check(Rules.allocation(amount, books.due(on), amount))
        r = r.copy(payments = r.payments + p)
        if (on != null) allocate(p, on, amount)
        return p
    }

    fun allocate(p: Payment, e: Expense, amount: Money) {
        val b = books
        check(Rules.allocation(amount, b.due(e), b.unallocated(p)))
        r = r.copy(allocations = r.allocations + Allocation(id("l"), "w", p.id, e.id, amount, n))
    }

    fun status(p: Payment, s: PaymentStatus) {
        if (books.refunded(p).isPositive) refuse(Problem.STILL_IN_USE)
        r =
            r.copy(
                payments = r.payments.map { if (it.id == p.id) it.copy(status = s) else it },
                allocations =
                    if (s.counts) r.allocations
                    else
                        r.allocations.map {
                            if (it.paymentId == p.id && it.releasedAt == null) it.copy(releasedAt = n) else it
                        },
            )
    }

    fun reverse(e: Expense) {
        r =
            r.copy(
                expenses = r.expenses.map { if (it.id == e.id) it.copy(status = EntryStatus.REVERSED) else it },
                allocations =
                    r.allocations.map {
                        if (it.expenseId == e.id && it.releasedAt == null) it.copy(releasedAt = n) else it
                    },
            )
    }

    fun credit(e: Expense, amount: Money, kind: CreditKind = CreditKind.RETURN) {
        check(Rules.amount(amount))
        val b = books
        check(Rules.atMost(amount, b.net(e), Problem.MORE_THAN_BOUGHT))
        val cut =
            Rules.loosen(
                b.net(e) - amount,
                r.allocations.filter {
                    it.expenseId == e.id && it.releasedAt == null && b.payment(it.paymentId)?.status?.counts == true
                },
            )
        r =
            r.copy(
                credits = r.credits + Credit(id("x"), "w", e.id, kind, amount, today),
                allocations =
                    r.allocations.map { a ->
                        cut[a.id]?.let { if (it.isZero) a.copy(releasedAt = n) else a.copy(amount = it) } ?: a
                    },
            )
    }

    fun refund(p: Payment, amount: Money, to: Account, status: RefundStatus = RefundStatus.RECEIVED) {
        check(Rules.amount(amount))
        check(Rules.atMost(amount, books.unallocated(p), Problem.MORE_THAN_UNALLOCATED))
        r =
            r.copy(
                refunds =
                    r.refunds +
                        Refund(
                            id("f"),
                            "w",
                            p.side,
                            "Refund",
                            amount,
                            p.id,
                            p.vendorId,
                            status,
                            receivedOn = today,
                            accountId = to.id,
                        )
            )
    }

    fun deposit(amount: Money, from: Account, v: Vendor? = null) =
        Deposit(id("d"), "w", from.side, "Deposit", amount, today, from.id, v?.id).also {
            check(Rules.amount(amount))
            r = r.copy(deposits = r.deposits + it)
        }

    fun depositBack(d: Deposit, amount: Money, to: Account) {
        check(Rules.amount(amount))
        check(Rules.atMost(amount, held(d), Problem.MORE_THAN_HELD))
        r =
            r.copy(
                depositCloses =
                    r.depositCloses + DepositClose(id("z"), "w", d.id, DepositEnd.RETURNED, amount, today, to.id)
            )
    }

    /** The vendor keeps part of it: that becomes an expense, paid from the deposit and not from an account. */
    fun depositKept(d: Deposit, amount: Money, c: Category): Expense {
        check(Rules.amount(amount))
        check(Rules.atMost(amount, held(d), Problem.MORE_THAN_HELD))
        val e = bill(amount, c, r.vendors.find { it.id == d.vendorId }, d.side)
        pay(amount, on = e, deposit = d, side = d.side)
        r =
            r.copy(
                depositCloses =
                    r.depositCloses + DepositClose(id("z"), "w", d.id, DepositEnd.KEPT, amount, today, expenseId = e.id)
            )
        return e
    }

    private fun held(d: Deposit) = books.deposits.first { it.deposit.id == d.id }.held

    fun transfer(from: Account, to: Account, amount: Money) {
        check(Rules.amount(amount))
        r = r.copy(transfers = r.transfers + Transfer(id("n"), "w", from.id, to.id, amount, today))
    }

    fun pledge(name: String, amount: Money, side: Side = Side.SHARED) =
        Contribution(id("o"), "w", side, name, pledged = amount).also {
            r = r.copy(contributions = r.contributions + it)
        }

    fun receive(c: Contribution, amount: Money, to: Account) {
        check(Rules.amount(amount))
        r = r.copy(receipts = r.receipts + ContributionReceipt(id("q"), "w", c.id, amount, today, to.id))
    }

    fun gift(
        value: Money?,
        kind: GiftKind,
        to: Account? = null,
        direction: Direction = Direction.RECEIVED,
        bought: Expense? = null,
    ) =
        Gift(
                id("g"),
                "w",
                Side.SHARED,
                direction,
                kind,
                "A guest",
                value = value,
                accountId = to?.id,
                date = today,
                expenseId = bought?.id,
            )
            .also { r = r.copy(gifts = r.gifts + it) }

    fun loan(amount: Money, to: Account) =
        Loan(id("b"), "w", to.side, "Bank", amount, 1200, 12, today, to.id).also { r = r.copy(loans = r.loans + it) }

    fun repay(l: Loan, principal: Money, interest: Money, from: Account) {
        check(Rules.atMost(principal, books.loans.first { it.loan.id == l.id }.open, Problem.MORE_THAN_DUE))
        r = r.copy(repayments = r.repayments + LoanRepayment(id("h"), "w", l.id, principal, interest, today, from.id))
    }

    fun reimburse(m: Member, amount: Money, from: Account) {
        check(Rules.amount(amount))
        check(Rules.atMost(amount, books.byMember.first { it.member.id == m.id }.due, Problem.MORE_THAN_DUE))
        r = r.copy(reimbursements = r.reimbursements + Reimbursement(id("j"), "w", m.id, amount, today, from.id))
    }
}
