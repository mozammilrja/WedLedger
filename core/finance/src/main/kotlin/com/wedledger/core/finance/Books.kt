package com.wedledger.core.finance

import com.wedledger.core.model.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Everything about money of one wedding, as it stands in the database. */
data class MoneyRecords(
    val wedding: Wedding,
    val categories: List<Category> = emptyList(),
    val ceremonies: List<Ceremony> = emptyList(),
    val members: List<Member> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val vendors: List<Vendor> = emptyList(),
    val quotes: List<Quote> = emptyList(),
    val quoteLines: List<QuoteLine> = emptyList(),
    val contracts: List<Contract> = emptyList(),
    val milestones: List<Milestone> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val splits: List<ExpenseSplit> = emptyList(),
    val credits: List<Credit> = emptyList(),
    val payments: List<Payment> = emptyList(),
    val allocations: List<Allocation> = emptyList(),
    val refunds: List<Refund> = emptyList(),
    val deposits: List<Deposit> = emptyList(),
    val depositCloses: List<DepositClose> = emptyList(),
    val transfers: List<Transfer> = emptyList(),
    val loans: List<Loan> = emptyList(),
    val repayments: List<LoanRepayment> = emptyList(),
    val reimbursements: List<Reimbursement> = emptyList(),
    val contributions: List<Contribution> = emptyList(),
    val receipts: List<ContributionReceipt> = emptyList(),
    val gifts: List<Gift> = emptyList(),
    val budgetChanges: List<BudgetChange> = emptyList(),
)

/**
 * Every movement of money up to a day, for a period that was signed off. What may still be added to an old entry
 * without changing it — a note, a label, a paper, a receipt's signature — is left out.
 */
internal fun MoneyRecords.upTo(d: LocalDate): Set<Any> = buildSet {
    expenses.forEach {
        if (it.date <= d)
            add(
                it.copy(
                    updatedAt = 0,
                    documentId = null,
                    note = "",
                    tags = "",
                    held = Money.ZERO,
                    holdReason = "",
                    dueOn = null,
                )
            )
    }
    payments.forEach {
        if (it.date <= d) add(it.copy(updatedAt = 0, documentId = null, note = "", ackBy = "", ackOn = null))
    }
    credits.forEach { if (it.date <= d) add(it) }
    refunds.forEach { r -> r.receivedOn?.let { if (it <= d) add(r) } }
    deposits.forEach { if (it.paidOn <= d) add(it.copy(refundDue = null, note = "")) }
    depositCloses.forEach { if (it.date <= d) add(it) }
    transfers.forEach { if (it.date <= d) add(it) }
    loans.forEach { if (it.receivedOn <= d) add(it.copy(note = "")) }
    repayments.forEach { if (it.date <= d) add(it) }
    reimbursements.forEach { if (it.date <= d) add(it) }
    receipts.forEach { if (it.date <= d) add(it) }
    gifts.forEach {
        if (it.date <= d && it.kind.isMoney)
            add(it.copy(thankedOn = null, returnGift = "", returnGivenOn = null, note = "", documentId = null, at = 0))
    }
}

/** What one group of expenses (a category, a ceremony, a side) comes to. */
data class Sum(val actual: Money = Money.ZERO, val paid: Money = Money.ZERO, val entries: Int = 0) {
    val due
        get() = actual - paid

    operator fun plus(o: Sum) = Sum(actual + o.actual, paid + o.paid, entries + o.entries)
}

data class CategoryLine(
    val category: Category,
    val sum: Sum,
    /** Agreed in contracts of this category but not billed yet. */
    val committed: Money,
) {
    val cap
        get() = category.cap

    val left
        get() = cap?.minus(sum.actual)

    val usedBp
        get() = cap?.let(sum.actual::basisPointsOf)

    val isOver
        get() = left?.isNegative == true
}

data class CeremonyLine(val ceremony: Ceremony?, val sum: Sum) {
    val left
        get() = ceremony?.budget?.minus(sum.actual)
}

/**
 * Where a vendor or supplier stands. [value] is what the whole job costs as far as known: what was billed plus what is
 * agreed and not billed yet.
 */
data class VendorLine(
    val vendor: Vendor,
    val agreed: Money,
    val billed: Money,
    val value: Money,
    /** Net of money that came back. */
    val paid: Money,
    /** On bills only. */
    val billDue: Money,
    /** Paid without a bill so far. */
    val advance: Money,
    val held: Money,
    val refundExpected: Money,
) {
    val due
        get() = (value - paid).orZeroIfNegative()

    val overpaid
        get() = (paid - value).orZeroIfNegative()

    val paidBp
        get() = paid.basisPointsOf(value)
}

data class AccountLine(
    val account: Account,
    val moneyIn: Money,
    val moneyOut: Money,
    /** Post-dated cheques that will still be taken. */
    val awaiting: Money,
) {
    val balance
        get() = account.opening + moneyIn - moneyOut
}

/** A payment that is expected: an instalment, or what is still open on a bill. */
data class Due(
    val title: String,
    val amount: Money,
    val on: LocalDate?,
    val vendor: Vendor?,
    val milestone: Milestone?,
    val expense: Expense?,
) {
    fun daysLeft(today: LocalDate): Long? = on?.let { ChronoUnit.DAYS.between(today, it) }

    fun isOverdue(today: LocalDate) = on != null && on < today
}

data class QuoteTotal(val quote: Quote, val vendor: Vendor?, val lines: List<QuoteLine>) {
    val tax
        get() = if (quote.taxIncluded) Money.ZERO else quote.base.percent(quote.taxBp)

    val extras
        get() = lines.filter { !it.included }.sumMoney { it.amount }

    val total
        get() = quote.base + tax + extras
}

data class DepositLine(val deposit: Deposit, val returned: Money, val kept: Money) {
    val held
        get() = if (deposit.status == EntryStatus.REVERSED) Money.ZERO else deposit.amount - returned - kept
}

data class ContributionLine(val contribution: Contribution, val received: Money) {
    val open
        get() = if (contribution.cancelled) Money.ZERO else (contribution.pledged - received).orZeroIfNegative()
}

data class MemberLine(val member: Member, val spent: Money, val paidBack: Money) {
    val due
        get() = spent - paidBack
}

data class LoanLine(val loan: Loan, val principalPaid: Money, val interestPaid: Money) {
    val open
        get() = loan.principal - principalPaid
}

/**
 * Between the two families, only for expenses that belong to one side or were divided by the user. [groomOwesBride] is
 * negative when the bride's side owes. Shared expenses nobody divided are reported in [undivided]; they are never split
 * in half on their own.
 */
data class FamilyBalance(
    val groomShare: Money,
    val brideShare: Money,
    val groomPaid: Money,
    val bridePaid: Money,
    val groomOwesBride: Money,
    val undivided: Money,
    val undividedCount: Int,
)

/** One of the sums that must agree. [left] and [right] are calculated in different ways. */
data class Proof(val name: String, val left: Money, val right: Money) {
    val holds
        get() = left == right
}

/** Something the user should look at. Nothing is ever corrected silently. */
sealed interface Finding {
    data class SameReference(val payments: List<Payment>) : Finding

    data class SameInvoice(val expenses: List<Expense>) : Finding

    data class LooksDouble(val expenses: List<Expense>) : Finding

    data class Unverified(val payments: List<Payment>) : Finding

    data class Advance(val payment: Payment, val open: Money) : Finding

    data class Undivided(val expenses: List<Expense>) : Finding

    data class BelowZero(val account: AccountLine) : Finding

    data class OverCap(val line: CategoryLine) : Finding

    data class DoesNotAdd(val proof: Proof) : Finding
}

/**
 * The one place where the wedding's money is calculated. Screens, reports and exports all ask here, so they can't
 * disagree.
 *
 * Kept strictly apart: budget, commitment (contract), actual expense (bill), payment, advance (a payment without a
 * bill), deposit, refund, transfer, loan, contribution and gift. A payment lowers what is due and never adds to the
 * expenses.
 *
 * Records that belong only to the other family are left out, depending on the wedding's [Mode]. What the other family
 * paid on a *shared* bill still lowers what is due on it.
 */
class Books(val records: MoneyRecords, val today: LocalDate) {
    private val all = records

    /** For comparing a period that was signed off with what it was before. */
    fun upTo(d: LocalDate): Set<Any> = all.upTo(d)

    val wedding
        get() = all.wedding

    private fun shows(s: Side) = wedding.mode.shows(s)

    // ---- the records this family sees
    val categories = all.categories.sortedBy { it.position }
    val ceremonies =
        all.ceremonies
            .filter { shows(it.side) }
            .sortedWith(compareBy({ it.date ?: LocalDate.MAX }, { it.startTime }, { it.position }))
    val members = all.members.filter { shows(it.side) }
    val accounts = all.accounts.filter { shows(it.side) }.sortedBy { it.position }
    val vendors = all.vendors.filter { shows(it.side) }
    val contracts = all.contracts.filter { shows(it.side) }
    val milestones = all.milestones.filter { shows(it.side) }
    /** Newest first, without reversed entries. */
    val expenses =
        all.expenses
            .filter { shows(it.side) && it.status == EntryStatus.ACTIVE }
            .sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.createdAt })
    val payments =
        all.payments
            .filter { shows(it.side) }
            .sortedWith(compareByDescending<Payment> { it.date }.thenByDescending { it.createdAt })
    val counted = payments.filter { it.status.counts }
    val refunds = all.refunds.filter { shows(it.side) }
    val transfers = all.transfers.filter { it.status == EntryStatus.ACTIVE }
    val gifts = all.gifts.filter { shows(it.side) && it.status == EntryStatus.ACTIVE }
    val budgetChanges = all.budgetChanges.sortedByDescending { it.at }
    val reversedExpenses = all.expenses.filter { shows(it.side) && it.status == EntryStatus.REVERSED }

    // ---- lookups
    private val categoryById = all.categories.associateBy { it.id }
    private val ceremonyById = all.ceremonies.associateBy { it.id }
    private val vendorById = all.vendors.associateBy { it.id }
    private val accountById = all.accounts.associateBy { it.id }
    private val memberById = all.members.associateBy { it.id }
    private val paymentById = all.payments.associateBy { it.id }
    private val expenseById by lazy { all.expenses.associateBy { it.id } }

    fun category(id: String?) = categoryById[id]

    fun ceremony(id: String?) = ceremonyById[id]

    fun vendor(id: String?) = vendorById[id]

    fun account(id: String?) = accountById[id]

    fun member(id: String?) = memberById[id]

    fun expense(id: String?) = expenseById[id]

    fun payment(id: String?) = paymentById[id]

    fun contract(id: String?) = all.contracts.find { it.id == id }

    fun milestone(id: String?) = all.milestones.find { it.id == id }

    fun rootOf(categoryId: String?): Category? {
        var c = category(categoryId)
        repeat(5) { c = category(c?.parentId) ?: return c }
        return c
    }

    // ---- one expense, one payment
    private val live =
        all.allocations.filter { it.releasedAt == null && paymentById[it.paymentId]?.status?.counts == true }
    private val creditsOf = all.credits.groupBy { it.expenseId }
    private val splitsOf = all.splits.groupBy { it.expenseId }
    private val liveTo = live.groupBy { it.expenseId }
    private val liveFrom = live.groupBy { it.paymentId }
    private val refundsOf = all.refunds.groupBy { it.paymentId }

    fun credits(e: Expense) = creditsOf[e.id].orEmpty()

    fun splits(e: Expense) = splitsOf[e.id].orEmpty()

    /** What the expense really costs after returns and credit notes. */
    fun net(e: Expense): Money = creditsOf[e.id]?.let { c -> e.amount - c.sumMoney { it.amount } } ?: e.amount

    fun paid(e: Expense): Money = liveTo[e.id]?.sumMoney { it.amount } ?: Money.ZERO

    fun due(e: Expense): Money = net(e) - paid(e)

    fun paymentsFor(e: Expense): List<Pair<Payment, Money>> =
        liveTo[e.id].orEmpty().mapNotNull { a -> paymentById[a.paymentId]?.let { it to a.amount } }

    fun expensesOf(p: Payment): List<Pair<Expense, Money>> =
        liveFrom[p.id].orEmpty().mapNotNull { a -> expenseById[a.expenseId]?.let { it to a.amount } }

    fun refunded(p: Payment): Money =
        refundsOf[p.id].orEmpty().filter { it.status == RefundStatus.RECEIVED }.sumMoney { it.amount }

    /** The part of a payment that no bill explains yet. */
    fun unallocated(p: Payment): Money =
        if (!p.status.counts) Money.ZERO
        else p.amount - (liveFrom[p.id]?.sumMoney { it.amount } ?: Money.ZERO) - refunded(p)

    // ---- totals
    private fun sumOf(list: Iterable<Expense>): Sum {
        var a = Money.ZERO
        var p = Money.ZERO
        var n = 0
        for (e in list) {
            a += net(e)
            p += paid(e)
            n++
        }
        return Sum(a, p, n)
    }

    private val operational = expenses.filter { it.nature == Nature.OPERATIONAL }

    /** Operational expenses: what "actual", "paid" and "due" mean everywhere in the app. */
    val total: Sum by lazy { sumOf(operational) }
    val donations: Sum by lazy { sumOf(expenses.filter { it.nature == Nature.DONATION }) }
    val budget
        get() = wedding.budget

    val remaining: Money?
        get() = budget?.minus(total.actual)

    val usedBp: Int?
        get() = budget?.let(total.actual::basisPointsOf)

    /** Counted payments that aren't matched with a bill: tokens and advances. */
    val advances: List<Pair<Payment, Money>> by lazy {
        counted.map { it to unallocated(it) }.filter { it.second.isPositive }
    }
    val advanceTotal: Money by lazy { advances.sumMoney { it.second } }
    val gross: Money by lazy { operational.sumMoney { it.amount } }
    val returned: Money by lazy { gross - total.actual }

    val byCategory: List<CategoryLine> by lazy {
        val sums = expenses.groupBy { rootOf(it.categoryId)?.id }.mapValues { sumOf(it.value) }
        val open =
            contracts
                .filter { it.status.binds }
                .groupBy { rootOf(it.categoryId)?.id }
                .mapValues { (_, c) -> c.sumMoney(::unbilled) }
        categories
            .filter { it.parentId == null && (!it.archived || sums[it.id] != null) }
            .map { CategoryLine(it, sums[it.id] ?: Sum(), open[it.id] ?: Money.ZERO) }
    }

    fun categoryLine(id: String?) = byCategory.find { it.category.id == id }

    fun byChild(rootId: String): Map<Category?, Sum> =
        expenses
            .filter { rootOf(it.categoryId)?.id == rootId }
            .groupBy { category(it.categoryId) }
            .mapValues { sumOf(it.value) }

    /** Ceremonies in order; the last line, without a ceremony, holds what belongs to the whole wedding. */
    val byCeremony: List<CeremonyLine> by lazy {
        val sums = expenses.groupBy { it.ceremonyId }.mapValues { sumOf(it.value) }
        ceremonies.map { CeremonyLine(it, sums[it.id] ?: Sum()) } +
            listOfNotNull(
                sums
                    .filterKeys { k -> k == null || ceremonies.none { it.id == k } }
                    .values
                    .reduceOrNull(Sum::plus)
                    ?.let { CeremonyLine(null, it) }
            )
    }

    fun ceremonyLine(id: String?) = byCeremony.find { it.ceremony?.id == id }

    /** What was entered for one family alone. Shared bills are in neither part. */
    fun categoriesOf(s: Side): List<Pair<Category, Sum>> =
        expenses
            .filter { it.side == s }
            .groupBy { rootOf(it.categoryId) }
            .mapNotNull { (c, l) -> c?.let { it to sumOf(l) } }
            .sortedByDescending { it.second.actual }

    val bySide: Map<Side, Sum> by lazy { expenses.groupBy { it.side }.mapValues { sumOf(it.value) } }

    // ---- vendors and what was agreed
    private val billedOn: Map<String?, Money> by lazy {
        expenses.filter { it.contractId != null }.groupBy { it.contractId }.mapValues { (_, e) -> e.sumMoney(::net) }
    }

    /** Agreed in the contract and not billed yet. */
    fun unbilled(c: Contract): Money =
        if (c.status.binds) (c.agreed - (billedOn[c.id] ?: Money.ZERO)).orZeroIfNegative() else Money.ZERO

    val committed: Money by lazy { contracts.sumMoney(::unbilled) }

    val byVendor: List<VendorLine> by lazy {
        val bills = expenses.groupBy { it.vendorId }
        val pays = counted.groupBy { it.vendorId }
        val deals = contracts.filter { it.status.binds }.groupBy { it.vendorId }
        vendors.map { v ->
            val e = bills[v.id].orEmpty()
            val s = sumOf(e)
            val p = pays[v.id].orEmpty()
            val d = deals[v.id].orEmpty()
            VendorLine(
                v,
                d.sumMoney { it.agreed },
                s.actual,
                s.actual + d.sumMoney(::unbilled),
                p.sumMoney { it.amount - refunded(it) },
                s.due,
                p.sumMoney(::unallocated),
                e.sumMoney { it.held },
                refunds.filter { it.vendorId == v.id && it.status == RefundStatus.EXPECTED }.sumMoney { it.amount },
            )
        }
    }
    private val vendorLines by lazy { byVendor.associateBy { it.vendor.id } }

    fun vendorLine(id: String?) = vendorLines[id]

    val quotes: List<QuoteTotal> by lazy {
        val lines = all.quoteLines.groupBy { it.quoteId }
        all.quotes
            .filter { vendor(it.vendorId)?.let { v -> shows(v.side) } ?: false }
            .map { QuoteTotal(it, vendor(it.vendorId), lines[it.id].orEmpty().sortedBy { l -> l.position }) }
    }
    /** What bargaining brought: a vendor's own quote for the subject against what was signed. */
    val savings: List<Pair<Contract, Money>> by lazy {
        contracts
            .filter { it.status.binds }
            .mapNotNull { c ->
                quotes
                    .filter {
                        it.quote.vendorId == c.vendorId &&
                            (it.quote.categoryId == null || it.quote.categoryId == c.categoryId)
                    }
                    .maxOfOrNull { it.total }
                    ?.minus(c.agreed)
                    ?.takeIf { it.isPositive }
                    ?.let { c to it }
            }
    }

    // ---- the calendar of payments
    fun paidOn(m: Milestone): Money = counted.filter { it.milestoneId == m.id }.sumMoney { it.amount }

    private val paidOnMilestone by lazy {
        counted
            .filter { it.milestoneId != null }
            .groupBy { it.milestoneId }
            .mapValues { (_, p) -> p.sumMoney { it.amount } }
    }

    /**
     * Everything still to be paid, by date. A bill with instalments appears as its instalments; only what they don't
     * cover is listed as the bill itself.
     */
    val dues: List<Due> by lazy {
        val plan =
            milestones
                .filter { !it.waived }
                .map { it to (it.amount - (paidOnMilestone[it.id] ?: Money.ZERO)) }
                .filter { it.second.isPositive }
        val covered = HashMap<String, Money>()
        val bills = expenses.filter { due(it).isPositive }
        for ((m, open) in plan) {
            // The bill an instalment is meant for: named directly, or through the contract.
            var rest = open
            for (e in
                bills.filter {
                    it.id == m.expenseId ||
                        (m.expenseId == null && m.contractId != null && it.contractId == m.contractId)
                }) {
                val take = minOf(rest, due(e) - (covered[e.id] ?: Money.ZERO))
                if (take.isPositive) {
                    covered[e.id] = (covered[e.id] ?: Money.ZERO) + take
                    rest -= take
                }
            }
        }
        (plan.map { (m, open) -> Due(m.title, open, m.dueOn, vendor(m.vendorId), m, expense(m.expenseId)) } +
                bills.mapNotNull { e ->
                    (due(e) - (covered[e.id] ?: Money.ZERO))
                        .takeIf { it.isPositive }
                        ?.let { Due(e.title, it, e.dueOn, vendor(e.vendorId), null, e) }
                })
            .sortedWith(compareBy({ it.on ?: LocalDate.MAX }, { it.title }))
    }
    val overdue
        get() = dues.filter { it.isOverdue(today) }

    fun dueWithin(days: Long) = dues.filter { d -> d.on != null && d.on >= today && d.on <= today.plusDays(days) }

    // ---- where the money is
    val deposits: List<DepositLine> by lazy {
        val ends = all.depositCloses.groupBy { it.depositId }
        all.deposits
            .filter { shows(it.side) }
            .map { d ->
                val c = ends[d.id].orEmpty()
                DepositLine(
                    d,
                    c.filter { it.kind == DepositEnd.RETURNED }.sumMoney { it.amount },
                    c.filter { it.kind == DepositEnd.KEPT }.sumMoney { it.amount },
                )
            }
    }
    val depositsHeld: Money by lazy { deposits.sumMoney { it.held } }
    val contributions: List<ContributionLine> by lazy {
        val r = all.receipts.groupBy { it.contributionId }
        all.contributions
            .filter { shows(it.side) }
            .map { ContributionLine(it, r[it.id].orEmpty().sumMoney { x -> x.amount }) }
    }
    val contributed: Money by lazy { contributions.sumMoney { it.received } }
    val pledgedOpen: Money by lazy { contributions.sumMoney { it.open } }
    val loans: List<LoanLine> by lazy {
        val r = all.repayments.groupBy { it.loanId }
        all.loans
            .filter { shows(it.side) && it.status == EntryStatus.ACTIVE }
            .map { l ->
                LoanLine(l, r[l.id].orEmpty().sumMoney { it.principal }, r[l.id].orEmpty().sumMoney { it.interest })
            }
    }
    /** Relatives who paid from their own pocket. */
    val byMember: List<MemberLine> by lazy {
        val spent = counted.filter { it.funding == Funding.MEMBER }.groupBy { it.memberId }
        val back = all.reimbursements.groupBy { it.memberId }
        members.map { m ->
            MemberLine(
                m,
                spent[m.id].orEmpty().sumMoney { it.amount - refunded(it) },
                back[m.id].orEmpty().sumMoney { it.amount },
            )
        }
    }

    fun receiptsOf(contributionId: String) =
        all.receipts.filter { it.contributionId == contributionId }.sortedByDescending { it.date }

    fun repaymentsOf(loanId: String) = all.repayments.filter { it.loanId == loanId }.sortedByDescending { it.date }

    fun closesOf(depositId: String) = all.depositCloses.filter { it.depositId == depositId }

    /** Every movement of money in or out of an account: (account, date, amount with sign, what it was). */
    data class Flow(
        val accountId: String,
        val date: LocalDate,
        val amount: Money,
        val kind: Kind,
        val title: String,
        val recordId: String,
    ) {
        enum class Kind {
            PAYMENT,
            REFUND,
            DEPOSIT,
            DEPOSIT_BACK,
            CONTRIBUTION,
            GIFT,
            LOAN,
            REPAYMENT,
            REIMBURSEMENT,
            TRANSFER,
        }
    }

    val flows: List<Flow> by lazy {
        val own = accounts.mapTo(HashSet()) { it.id }
        val out = ArrayList<Flow>(all.payments.size + 64)
        fun add(id: String?, date: LocalDate?, m: Money, k: Flow.Kind, title: String, rec: String) {
            if (id != null && date != null && id in own) out += Flow(id, date, m, k, title, rec)
        }
        for (p in all.payments) if (p.status.counts && p.funding == Funding.ACCOUNT)
            add(p.accountId, p.date, -p.amount, Flow.Kind.PAYMENT, p.payee, p.id)
        for (r in all.refunds) if (r.status == RefundStatus.RECEIVED)
            add(r.accountId, r.receivedOn, r.amount, Flow.Kind.REFUND, r.title, r.id)
        val dep = all.deposits.filter { it.status == EntryStatus.ACTIVE }.associateBy { it.id }
        for (d in dep.values) add(d.accountId, d.paidOn, -d.amount, Flow.Kind.DEPOSIT, d.title, d.id)
        for (c in all.depositCloses) if (c.kind == DepositEnd.RETURNED)
            dep[c.depositId]?.let { add(c.accountId, c.date, c.amount, Flow.Kind.DEPOSIT_BACK, it.title, it.id) }
        val con = all.contributions.associateBy { it.id }
        for (r in all.receipts) add(
            r.accountId,
            r.date,
            r.amount,
            Flow.Kind.CONTRIBUTION,
            con[r.contributionId]?.name.orEmpty(),
            r.contributionId,
        )
        for (g in all.gifts) if (g.status == EntryStatus.ACTIVE && g.kind.isMoney && g.value != null)
            add(
                g.accountId,
                g.date,
                if (g.direction == Direction.RECEIVED) g.value!! else -g.value!!,
                Flow.Kind.GIFT,
                g.person,
                g.id,
            )
        val loan = all.loans.filter { it.status == EntryStatus.ACTIVE }.associateBy { it.id }
        for (l in loan.values) add(l.accountId, l.receivedOn, l.principal, Flow.Kind.LOAN, l.lender, l.id)
        for (r in all.repayments) loan[r.loanId]?.let {
            add(r.accountId, r.date, -(r.principal + r.interest), Flow.Kind.REPAYMENT, it.lender, it.id)
        }
        for (r in all.reimbursements) add(
            r.accountId,
            r.date,
            -r.amount,
            Flow.Kind.REIMBURSEMENT,
            member(r.memberId)?.name.orEmpty(),
            r.memberId,
        )
        for (t in transfers) {
            add(t.fromId, t.date, -t.amount, Flow.Kind.TRANSFER, account(t.toId)?.name.orEmpty(), t.id)
            add(t.toId, t.date, t.amount, Flow.Kind.TRANSFER, account(t.fromId)?.name.orEmpty(), t.id)
        }
        out.sortByDescending { it.date }
        out
    }
    val byAccount: List<AccountLine> by lazy {
        val f = flows.groupBy { it.accountId }
        val waiting = all.payments.filter { it.status == PaymentStatus.AWAITING }.groupBy { it.accountId }
        accounts.map { a ->
            val l = f[a.id].orEmpty()
            AccountLine(
                a,
                l.filter { it.amount.isPositive }.sumMoney { it.amount },
                l.filter { it.amount.isNegative }.sumMoney { -it.amount },
                waiting[a.id].orEmpty().sumMoney { it.amount },
            )
        }
    }
    val cash: Money by lazy { byAccount.filter { it.account.kind != AccountKind.CARD }.sumMoney { it.balance } }

    // ---- budget
    val caps: Money by lazy {
        categories.filter { it.parentId == null && !it.archived }.sumMoney { it.cap ?: Money.ZERO }
    }
    /** Budget not given to any category or the reserve; negative when more was given out than there is. */
    val unassigned: Money?
        get() = budget?.minus(caps)?.minus(wedding.reserve ?: Money.ZERO)

    val reserveDrawn: Money by lazy {
        budgetChanges
            .filter { it.kind == BudgetChangeKind.RESERVE_DRAW && it.status == Approval.APPLIED }
            .sumMoney { it.amount }
    }
    val reserveLeft: Money?
        get() = wedding.reserve?.minus(reserveDrawn)

    val approvals
        get() = budgetChanges.filter { it.status == Approval.PENDING }

    /** What the wedding will probably cost: billed, agreed, and the caps of categories where nothing was booked yet. */
    data class Forecast(
        val actual: Money,
        val committed: Money,
        val unbooked: Money,
        val perDay: Money,
        val daysLeft: Long?,
    ) {
        val final
            get() = actual + committed + unbooked
    }

    val forecast: Forecast by lazy {
        val month = counted.filter { it.date > today.minusDays(30) && it.date <= today }.sumMoney { it.amount }
        Forecast(
            total.actual,
            committed,
            byCategory
                .filter { it.sum.entries == 0 && it.committed.isZero && it.category.nature == Nature.OPERATIONAL }
                .sumMoney { it.cap ?: Money.ZERO },
            month.share(1, 30),
            wedding.startDate?.let { ChronoUnit.DAYS.between(today, it) },
        )
    }

    // ---- between the families
    val families: FamilyBalance by lazy {
        var gShare = Money.ZERO
        var bShare = Money.ZERO
        var gPaid = Money.ZERO
        var bPaid = Money.ZERO
        var owes = Money.ZERO
        var open = Money.ZERO
        var openCount = 0
        for (e in expenses) {
            val s = splits(e)
            val g: Long
            val b: Long
            if (s.isNotEmpty()) {
                g = s.filter { it.side == Side.GROOM }.sumMoney { it.amount }.paise
                b = s.filter { it.side == Side.BRIDE }.sumMoney { it.amount }.paise
            } else
                when (e.side) {
                    Side.GROOM -> {
                        g = 1
                        b = 0
                    }
                    Side.BRIDE -> {
                        g = 0
                        b = 1
                    }
                    Side.SHARED -> {
                        open += net(e)
                        openCount++
                        continue
                    }
                    Side.OWN -> continue
                }
            if (g + b <= 0) continue
            val (gs, bs) = net(e).split(listOf(g, b))
            gShare += gs
            bShare += bs
            var gOwn = Money.ZERO
            var bOwn = Money.ZERO
            var pool = Money.ZERO
            for ((p, m) in paymentsFor(e)) when (p.side) {
                Side.GROOM -> gOwn += m
                Side.BRIDE -> bOwn += m
                else -> pool += m
            }
            // The common purse pays for both in the agreed proportion.
            val (gPool, bPool) = pool.split(listOf(g, b))
            val gAll = gOwn + gPool
            val bAll = bOwn + bPool
            gPaid += gAll
            bPaid += bAll
            owes += (gAll + bAll).split(listOf(g, b))[0] - gAll
        }
        for (t in transfers) {
            val a = account(t.fromId)?.side
            val z = account(t.toId)?.side
            if (a == Side.GROOM && z == Side.BRIDE) owes -= t.amount
            else if (a == Side.BRIDE && z == Side.GROOM) owes += t.amount
        }
        FamilyBalance(gShare, bShare, gPaid, bPaid, owes, open, openCount)
    }

    // ---- gifts
    val giftMoney: Money by lazy {
        gifts.filter { it.direction == Direction.RECEIVED && it.kind.isMoney }.sumMoney { it.value ?: Money.ZERO }
    }
    val giftObjects: List<Gift> by lazy { gifts.filter { it.direction == Direction.RECEIVED && !it.kind.isMoney } }

    // ---- taxes and paper
    val taxRecorded: Money by lazy { expenses.sumMoney { it.tax ?: Money.ZERO } }
    val byTaxRate: Map<Int, Pair<Money, Int>> by lazy {
        expenses
            .filter { it.tax != null && it.taxBp != null }
            .groupBy { it.taxBp!! }
            .mapValues { (_, e) -> e.sumMoney { it.tax!! } to e.size }
            .toSortedMap(compareByDescending { it })
    }
    val withDocument: Int by lazy { expenses.count { it.documentId != null } }
    val unbilledCash: Money by lazy { operational.filter { !it.billed }.sumMoney(::net) }

    // ---- proof
    /**
     * Each total calculated a second way. If one of these ever fails, the app says so instead of showing a wrong figure
     * as right.
     */
    val proofs: List<Proof> by lazy {
        val whole = total + donations
        listOf(
            Proof(
                "categories",
                expenses.groupBy { rootOf(it.categoryId)?.id }.values.sumMoney { sumOf(it).actual },
                whole.actual,
            ),
            Proof("ceremonies", byCeremony.sumMoney { it.sum.actual }, whole.actual),
            Proof("sides", bySide.values.sumMoney { it.actual }, whole.actual),
            Proof(
                "vendors",
                byVendor.sumMoney { it.billed } + expenses.filter { vendorLine(it.vendorId) == null }.sumMoney(::net),
                whole.actual,
            ),
            Proof("bills", whole.paid + whole.due, whole.actual),
            Proof(
                "payments",
                counted.sumMoney { it.amount },
                counted.sumMoney { p -> expensesOf(p).sumMoney { it.second } + refunded(p) + unallocated(p) },
            ),
            Proof(
                "accounts",
                byAccount.sumMoney { it.balance },
                accounts.sumMoney { it.opening } + flows.sumMoney { it.amount },
            ),
            Proof(
                "transfers",
                if (wedding.mode == Mode.BOTH || wedding.mode == Mode.INDEPENDENT)
                    flows.filter { it.kind == Flow.Kind.TRANSFER }.sumMoney { it.amount }
                else Money.ZERO,
                Money.ZERO,
            ),
            Proof(
                "deposits",
                deposits.filter { it.deposit.status == EntryStatus.ACTIVE }.sumMoney { it.deposit.amount },
                deposits
                    .filter { it.deposit.status == EntryStatus.ACTIVE }
                    .sumMoney { it.held + it.returned + it.kept },
            ),
        )
    }
    /** Nothing is paid twice over, refunded beyond what was paid, or kept beyond a deposit. */
    val isSound: Boolean by lazy {
        proofs.all { it.holds } &&
            expenses.none { due(it).isNegative || net(it).isNegative } &&
            counted.none { unallocated(it).isNegative } &&
            deposits.none { it.held.isNegative }
    }

    val findings: List<Finding> by lazy {
        buildList {
            proofs.filter { !it.holds }.forEach { add(Finding.DoesNotAdd(it)) }
            counted
                .filter { it.reference.isNotBlank() }
                .groupBy { it.reference.trim().uppercase() }
                .values
                .filter { it.size > 1 }
                .forEach { add(Finding.SameReference(it)) }
            val invoices =
                expenses
                    .filter { it.invoiceNo.isNotBlank() && it.vendorId != null }
                    .groupBy { it.vendorId to it.invoiceNo.trim().uppercase() }
                    .values
                    .filter { it.size > 1 }
            invoices.forEach { add(Finding.SameInvoice(it)) }
            val known = invoices.flatten().mapTo(HashSet()) { it.id }
            expenses
                .filter { it.id !in known }
                .groupBy { Triple(it.vendorId ?: it.title.trim().lowercase(), it.amount, it.date) }
                .values
                .filter { l ->
                    l.size > 1 && l.mapNotNullTo(HashSet()) { it.invoiceNo.trim().ifBlank { null } }.size < l.size
                }
                .forEach { add(Finding.LooksDouble(it)) }
            counted
                .filter { it.status == PaymentStatus.UNVERIFIED }
                .takeIf { it.isNotEmpty() }
                ?.let { add(Finding.Unverified(it)) }
            advances.forEach { (p, m) -> add(Finding.Advance(p, m)) }
            if (wedding.mode == Mode.BOTH)
                expenses
                    .filter { it.side == Side.SHARED && splits(it).isEmpty() }
                    .takeIf { it.isNotEmpty() }
                    ?.let { add(Finding.Undivided(it)) }
            byAccount
                .filter { it.balance.isNegative && it.account.kind != AccountKind.CARD }
                .forEach { add(Finding.BelowZero(it)) }
            byCategory.filter { it.isOver }.forEach { add(Finding.OverCap(it)) }
        }
    }

    /** What has to happen before the books can be closed. */
    data class Closing(
        val due: Money,
        val deposits: Money,
        val advances: Money,
        val unverified: Int,
        val membersDue: Money,
        val refundsOpen: Money,
        val sound: Boolean,
    ) {
        val steps
            get() =
                listOf(
                    due.isZero,
                    deposits.isZero,
                    advances.isZero,
                    unverified == 0,
                    membersDue.isZero,
                    refundsOpen.isZero,
                    sound,
                )

        val isReady
            get() = steps.all { it }
    }

    val closing: Closing by lazy {
        Closing(
            total.due + donations.due,
            depositsHeld,
            advanceTotal,
            counted.count { it.status == PaymentStatus.UNVERIFIED },
            byMember.sumMoney { it.due },
            refunds.filter { it.status == RefundStatus.EXPECTED }.sumMoney { it.amount },
            isSound,
        )
    }
}

/** Mahr stands on its own and never enters [Books]. */
class MahrBook(val mahr: Mahr, all: List<MahrPayment>) {
    val payments = all.filter { it.mahrId == mahr.id && it.status == EntryStatus.ACTIVE }.sortedByDescending { it.date }
    val agreed
        get() = mahr.prompt + mahr.deferred

    val agreedGoldMg
        get() = Math.addExact(mahr.promptGoldMg, mahr.deferredGoldMg)

    fun agreed(p: MahrPart) = if (p == MahrPart.PROMPT) mahr.prompt else mahr.deferred

    fun agreedGold(p: MahrPart) = if (p == MahrPart.PROMPT) mahr.promptGoldMg else mahr.deferredGoldMg

    fun paid(p: MahrPart) = payments.filter { it.part == p }.sumMoney { it.amount }

    fun paidGold(p: MahrPart) = payments.filter { it.part == p }.sumOf { it.goldMg }

    fun open(p: MahrPart) = agreed(p) - paid(p)

    fun openGold(p: MahrPart) = agreedGold(p) - paidGold(p)

    val paid
        get() = MahrPart.entries.map(::paid).total()

    val open
        get() = agreed - paid

    val openGoldMg
        get() = MahrPart.entries.sumOf(::openGold)

    val isSettled
        get() = open.isZero && openGoldMg == 0L
}
