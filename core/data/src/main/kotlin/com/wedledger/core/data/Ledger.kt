package com.wedledger.core.data

import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.common.refuse
import com.wedledger.core.finance.Rules
import com.wedledger.core.model.*
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A payment as a form describes it: [on] names the bills it is for. Null means the vendor's or worker's oldest bills
 * first; empty means an advance.
 */
data class NewPayment(
    val payment: Payment,
    val on: List<Pair<String, Money>>? = null,
    /** The user saw that this reference exists already and wants it anyway. */
    val evenIfDouble: Boolean = false,
)

data class NewExpense(
    val expense: Expense,
    val lines: List<ExpenseLine> = emptyList(),
    val splits: Map<Side, Money> = emptyMap(),
    val payNow: Payment? = null,
    val evenIfDouble: Boolean = false,
    val evenIfLocked: Boolean = false,
)

/** Everything that can be done with the wedding's money. Wrong entries are reversed, never deleted. */
@Singleton
class Ledger @Inject constructor(private val desk: Desk) {
    // ---- expenses
    suspend fun addExpense(w: String, op: String, n: NewExpense) = desk.write(w, op, "expense") { insertExpense(n).id }

    suspend fun changeExpense(
        w: String,
        op: String,
        e: Expense,
        splits: Map<Side, Money>? = null,
        reason: String = "",
    ) =
        desk.write(w, op, "expense.change") {
            val old = active(e.id)
            check(Rules.amount(e.amount), Rules.text(e.title, "title"))
            // An invoice from the store, wages and the like have their own records behind them: their amount changes
            // there, by a return or a reversal.
            if (old.sourceId != null && old.source.isLinked && old.amount != e.amount)
                refuse(Problem.STILL_IN_USE, "amount")
            if (books.category(e.categoryId) == null) refuse(Problem.NOT_FOUND, "category")
            val parts = splits ?: books.splits(old).associate { it.side to it.amount }
            check(
                Rules.split(e.amount, parts.values),
                e.tax?.let { Rules.atMost(it, e.amount, Problem.TOTAL_MISMATCH, "tax") },
            )
            val less = books.credits(old).sumMoney { it.amount }
            check(Rules.atMost(less, e.amount, Problem.MORE_THAN_BOUGHT))
            fit(old, e.amount - less)
            val new =
                e.copy(
                    weddingId = w,
                    status = old.status,
                    source = old.source,
                    sourceId = old.sourceId,
                    nature = books.rootOf(e.categoryId)!!.nature,
                    createdAt = old.createdAt,
                    updatedAt = now,
                )
            dao.change(new)
            books.splits(old).forEach { dao.deleteExpenseSplit(w, it.id) }
            parts.forEach { (s, m) -> dao.add(ExpenseSplit(newId(), w, e.id, s, m)) }
            log("expense", e.id, "changed", e.title, facts(old), facts(new), reason)
            e.id
        }

    suspend fun reverseExpense(w: String, op: String, id: String, reason: String) =
        desk.write(w, op, "expense.reverse") {
            val e = active(id)
            check(Rules.text(reason, "reason"))
            if (e.sourceId != null && e.source.isLinked) refuse(Problem.STILL_IN_USE)
            reverseNow(e, reason)
            id
        }

    /**
     * Less was owed than billed: goods sent back, a service cancelled, a discount afterwards. What was paid too much
     * stays as a credit with the vendor.
     */
    suspend fun credit(
        w: String,
        op: String,
        expenseId: String,
        kind: CreditKind,
        amount: Money,
        on: LocalDate,
        reason: String,
        refundBy: LocalDate? = null,
        expectRefund: Boolean = false,
    ) =
        desk.write(w, op, "credit") {
            val e = active(expenseId)
            if (e.source == Source.GROCERY && kind == CreditKind.RETURN) refuse(Problem.STILL_IN_USE)
            creditNow(e, kind, amount, on, reason, refundBy, expectRefund)
        }

    suspend fun hold(w: String, op: String, expenseId: String, amount: Money, reason: String) =
        desk.write(w, op, "hold") {
            val e = active(expenseId)
            if (amount.isNegative) refuse(Problem.NOT_POSITIVE, "amount")
            check(Rules.atMost(amount, books.due(e), Problem.MORE_THAN_DUE))
            if (amount.isPositive) check(Rules.text(reason, "reason"))
            dao.change(e.copy(held = amount, holdReason = if (amount.isZero) "" else reason, updatedAt = now))
            log(
                "expense",
                e.id,
                if (amount.isZero) "released" else "held",
                e.title,
                mapOf("held" to Format.money(e.held)),
                mapOf("held" to Format.money(amount)),
                reason,
            )
            e.id
        }

    suspend fun split(w: String, op: String, expenseId: String, parts: Map<Side, Money>) =
        desk.write(w, op, "split") {
            val e = active(expenseId)
            check(Rules.split(e.amount, parts.values))
            books.splits(e).forEach { dao.deleteExpenseSplit(w, it.id) }
            parts.forEach { (s, m) -> dao.add(ExpenseSplit(newId(), w, e.id, s, m)) }
            log(
                "expense",
                e.id,
                "divided",
                e.title,
                books.splits(e).associate { it.side.name to Format.money(it.amount) },
                parts.entries.associate { it.key.name to Format.money(it.value) },
            )
            e.id
        }

    // ---- payments
    suspend fun pay(w: String, op: String, n: NewPayment) = desk.write(w, op, "payment") { insertPayment(n).id }

    suspend fun changePayment(w: String, op: String, p: Payment, reason: String = "") =
        desk.write(w, op, "payment.change") {
            val old = books.payment(p.id) ?: refuse(Problem.NOT_FOUND)
            if (old.status == PaymentStatus.REVERSED) refuse(Problem.ALREADY_REVERSED)
            check(Rules.amount(p.amount))
            val used = old.amount - books.unallocated(old)
            if (old.status.counts) check(Rules.atMost(used, p.amount, Problem.MORE_THAN_UNALLOCATED))
            val new =
                p.copy(
                    weddingId = w,
                    status = old.status,
                    funding = old.funding,
                    depositId = old.depositId,
                    createdAt = old.createdAt,
                    updatedAt = now,
                )
            from(new)
            dao.change(new)
            log("payment", p.id, "changed", p.payee, facts(old), facts(new), reason)
            p.id
        }

    suspend fun setPaymentStatus(w: String, op: String, id: String, status: PaymentStatus, reason: String = "") =
        desk.write(w, op, "payment.status") {
            val p = books.payment(id) ?: refuse(Problem.NOT_FOUND)
            if (p.status == PaymentStatus.REVERSED) refuse(Problem.ALREADY_REVERSED)
            if (p.funding == Funding.DEPOSIT) refuse(Problem.STILL_IN_USE)
            if (!status.counts && books.refunded(p).isPositive) refuse(Problem.STILL_IN_USE)
            if (status == PaymentStatus.REVERSED) check(Rules.text(reason, "reason"))
            // A relative may already have been paid back for it.
            if (!status.counts && p.funding == Funding.MEMBER)
                books.byMember
                    .find { it.member.id == p.memberId }
                    ?.let { if (it.due < p.amount) refuse(Problem.STILL_IN_USE) }
            val mine = dao.listAllocation(w).filter { it.paymentId == id && it.releasedAt == null }
            if (status == PaymentStatus.BOUNCED || status == PaymentStatus.REVERSED)
                mine.forEach { dao.change(it.copy(releasedAt = now)) }
            // A cheque that clears later can only cover what is still due by then.
            else if (status.counts && !p.status.counts)
                mine.forEach { a ->
                    val due = books.expense(a.expenseId)?.let(books::due) ?: Money.ZERO
                    if (a.amount > due)
                        dao.change(if (due.isPositive) a.copy(amount = due) else a.copy(releasedAt = now))
                }
            dao.change(
                p.copy(
                    status = status,
                    reversedAt = if (status == PaymentStatus.REVERSED) now else null,
                    reversalReason = reason,
                    updatedAt = now,
                )
            )
            log(
                "payment",
                id,
                status.name.lowercase(),
                p.payee,
                mapOf("status" to p.status.name),
                mapOf("status" to status.name),
                reason,
            )
            id
        }

    suspend fun allocate(w: String, op: String, paymentId: String, expenseId: String, amount: Money) =
        desk.write(w, op, "allocate") {
            val p = books.payment(paymentId) ?: refuse(Problem.NOT_FOUND)
            val e = active(expenseId)
            check(Rules.allocation(amount, books.due(e), books.unallocated(p)))
            Allocation(newId(), w, p.id, e.id, amount, now).let {
                dao.add(it)
                log(
                    "payment",
                    p.id,
                    "allocated",
                    p.payee,
                    after = mapOf("expense" to e.title, "amount" to Format.money(amount)),
                )
                it.id
            }
        }

    suspend fun acknowledge(w: String, op: String, paymentId: String, by: String, on: LocalDate) =
        desk.write(w, op, "acknowledge") {
            val p = books.payment(paymentId) ?: refuse(Problem.NOT_FOUND)
            check(Rules.text(by, "person"))
            dao.change(p.copy(ackBy = by, ackOn = on, updatedAt = now))
            log("payment", p.id, "acknowledged", p.payee, after = mapOf("by" to by))
            p.id
        }

    // ---- money that comes back
    suspend fun expectRefund(w: String, op: String, r: Refund) =
        desk.write(w, op, "refund.expect") {
            val p = books.payment(r.paymentId) ?: refuse(Problem.NOT_FOUND, "payment")
            val waiting =
                books.refunds
                    .filter { it.paymentId == p.id && it.status == RefundStatus.EXPECTED }
                    .sumMoney { it.amount }
            check(
                Rules.amount(r.amount),
                Rules.atMost(r.amount, books.unallocated(p) - waiting, Problem.MORE_THAN_UNALLOCATED),
            )
            dao.add(
                r.copy(weddingId = w, side = p.side, vendorId = p.vendorId, status = RefundStatus.EXPECTED, at = now)
            )
            log("refund", r.id, "expected", r.title, after = mapOf("amount" to Format.money(r.amount)))
            r.id
        }

    suspend fun receiveRefund(
        w: String,
        op: String,
        id: String,
        amount: Money,
        on: LocalDate,
        accountId: String,
        method: Method,
        reference: String,
    ) =
        desk.write(w, op, "refund.receive") {
            val r = books.refunds.find { it.id == id } ?: refuse(Problem.NOT_FOUND)
            if (r.status != RefundStatus.EXPECTED) refuse(Problem.ALREADY_RECORDED)
            check(Rules.amount(amount), Rules.atMost(amount, r.amount, Problem.MORE_THAN_DUE))
            account(accountId)
            dao.change(
                r.copy(
                    amount = amount,
                    status = RefundStatus.RECEIVED,
                    receivedOn = on,
                    accountId = accountId,
                    method = method,
                    reference = reference,
                    at = now,
                )
            )
            if (amount < r.amount) dao.add(r.copy(id = newId(), amount = r.amount - amount, at = now))
            log("refund", id, "received", r.title, after = mapOf("amount" to Format.money(amount)))
            id
        }

    suspend fun dropRefund(w: String, op: String, id: String, reason: String) =
        desk.write(w, op, "refund.drop") {
            val r =
                books.refunds.find { it.id == id && it.status == RefundStatus.EXPECTED } ?: refuse(Problem.NOT_FOUND)
            check(Rules.text(reason, "reason"))
            dao.change(r.copy(status = RefundStatus.CANCELLED, note = reason))
            log("refund", id, "dropped", r.title, reason = reason)
            id
        }

    // ---- deposits
    suspend fun addDeposit(w: String, op: String, d: Deposit) =
        desk.write(w, op, "deposit") {
            check(Rules.amount(d.amount), Rules.text(d.title, "title"))
            account(d.accountId)
            dao.add(d.copy(weddingId = w, at = now))
            log("deposit", d.id, "added", d.title, after = mapOf("amount" to Format.money(d.amount)))
            d.id
        }

    /** Ends a deposit, or part of it. What the vendor keeps becomes an expense that the deposit has already paid. */
    suspend fun closeDeposit(
        w: String,
        op: String,
        id: String,
        returned: Money,
        kept: Money,
        on: LocalDate,
        accountId: String?,
        keptCategoryId: String?,
        reason: String,
    ) =
        desk.write(w, op, "deposit.close") {
            val d = books.deposits.find { it.deposit.id == id } ?: refuse(Problem.NOT_FOUND)
            if (returned.isNegative || kept.isNegative) refuse(Problem.NOT_POSITIVE, "amount")
            check(Rules.amount(returned + kept), Rules.atMost(returned + kept, d.held, Problem.MORE_THAN_HELD))
            if (returned.isPositive) {
                val a = account(accountId ?: refuse(Problem.REQUIRED, "account"))
                dao.add(
                    DepositClose(newId(), w, id, DepositEnd.RETURNED, returned, on, a.id, reason = reason, at = now)
                )
            }
            if (kept.isPositive) {
                check(Rules.text(reason, "reason"))
                val e =
                    insertExpense(
                        NewExpense(
                            Expense(
                                newId(),
                                w,
                                d.deposit.side,
                                reason,
                                kept,
                                on,
                                keptCategoryId ?: refuse(Problem.REQUIRED, "category"),
                                d.deposit.ceremonyId,
                                d.deposit.vendorId,
                                source = Source.DEPOSIT,
                                sourceId = newId(),
                            )
                        )
                    )
                val p =
                    Payment(
                        newId(),
                        w,
                        d.deposit.side,
                        kept,
                        on,
                        d.deposit.method,
                        d.deposit.title,
                        Funding.DEPOSIT,
                        depositId = id,
                        vendorId = d.deposit.vendorId,
                        createdAt = now,
                        updatedAt = now,
                    )
                dao.add(p)
                dao.add(Allocation(newId(), w, p.id, e.id, kept, now))
                dao.add(
                    DepositClose(newId(), w, id, DepositEnd.KEPT, kept, on, expenseId = e.id, reason = reason, at = now)
                )
            }
            log(
                "deposit",
                id,
                "closed",
                d.deposit.title,
                after = mapOf("returned" to Format.money(returned), "kept" to Format.money(kept)),
                reason = reason,
            )
            id
        }

    // ---- between accounts, loans, relatives
    suspend fun transfer(w: String, op: String, t: Transfer) =
        desk.write(w, op, "transfer") {
            check(Rules.amount(t.amount))
            if (t.fromId == t.toId) refuse(Problem.DUPLICATE, "account")
            account(t.fromId)
            account(t.toId)
            dao.add(t.copy(weddingId = w, at = now))
            log(
                "transfer",
                t.id,
                "added",
                "${books.account(t.fromId)?.name} → ${books.account(t.toId)?.name}",
                after = mapOf("amount" to Format.money(t.amount)),
            )
            t.id
        }

    suspend fun reverseTransfer(w: String, op: String, id: String, reason: String) =
        desk.write(w, op, "transfer.reverse") {
            val t = books.transfers.find { it.id == id } ?: refuse(Problem.NOT_FOUND)
            check(Rules.text(reason, "reason"))
            dao.change(t.copy(status = EntryStatus.REVERSED))
            log("transfer", id, "reversed", Format.money(t.amount), reason = reason)
            id
        }

    suspend fun addLoan(w: String, op: String, l: Loan) =
        desk.write(w, op, "loan") {
            check(Rules.amount(l.principal), Rules.text(l.lender, "lender"))
            if (l.rateBp < 0 || l.months < 0) refuse(Problem.NOT_POSITIVE, "rate")
            account(l.accountId)
            dao.add(l.copy(weddingId = w, at = now))
            log("loan", l.id, "added", l.lender, after = mapOf("amount" to Format.money(l.principal)))
            l.id
        }

    suspend fun repayLoan(w: String, op: String, r: LoanRepayment) =
        desk.write(w, op, "loan.repay") {
            val l = books.loans.find { it.loan.id == r.loanId } ?: refuse(Problem.NOT_FOUND)
            if (r.principal.isNegative || r.interest.isNegative) refuse(Problem.NOT_POSITIVE, "amount")
            check(
                Rules.amount(r.principal + r.interest),
                Rules.atMost(r.principal, l.open, Problem.MORE_THAN_DUE, "principal"),
            )
            account(r.accountId)
            dao.add(r.copy(weddingId = w, at = now))
            log(
                "loan",
                l.loan.id,
                "repaid",
                l.loan.lender,
                after = mapOf("principal" to Format.money(r.principal), "interest" to Format.money(r.interest)),
            )
            r.id
        }

    suspend fun reimburse(w: String, op: String, r: Reimbursement) =
        desk.write(w, op, "reimburse") {
            val m = books.byMember.find { it.member.id == r.memberId } ?: refuse(Problem.NOT_FOUND, "member")
            check(Rules.amount(r.amount), Rules.atMost(r.amount, m.due, Problem.MORE_THAN_DUE))
            account(r.accountId)
            dao.add(r.copy(weddingId = w, at = now))
            log("member", m.member.id, "reimbursed", m.member.name, after = mapOf("amount" to Format.money(r.amount)))
            r.id
        }

    // ---- contributions and gifts
    suspend fun pledge(w: String, op: String, c: Contribution) =
        desk.write(w, op, "contribution") {
            check(Rules.amount(c.pledged), Rules.text(c.name, "name"))
            dao.add(c.copy(weddingId = w, at = now))
            log("contribution", c.id, "pledged", c.name, after = mapOf("amount" to Format.money(c.pledged)))
            c.id
        }

    suspend fun changePledge(w: String, op: String, c: Contribution) =
        desk.write(w, op, "contribution.change") {
            val old = books.contributions.find { it.contribution.id == c.id } ?: refuse(Problem.NOT_FOUND)
            check(Rules.amount(c.pledged), Rules.text(c.name, "name"))
            dao.change(c.copy(weddingId = w, at = old.contribution.at))
            log(
                "contribution",
                c.id,
                if (c.cancelled) "cancelled" else "changed",
                c.name,
                mapOf("amount" to Format.money(old.contribution.pledged)),
                mapOf("amount" to Format.money(c.pledged)),
            )
            c.id
        }

    /** More than was promised is welcome; the promise then counts as kept. */
    suspend fun receiveContribution(w: String, op: String, r: ContributionReceipt) =
        desk.write(w, op, "contribution.receive") {
            val c = books.contributions.find { it.contribution.id == r.contributionId } ?: refuse(Problem.NOT_FOUND)
            check(Rules.amount(r.amount))
            account(r.accountId)
            dao.add(r.copy(weddingId = w, at = now))
            log(
                "contribution",
                c.contribution.id,
                "received",
                c.contribution.name,
                after = mapOf("amount" to Format.money(r.amount)),
            )
            r.id
        }

    suspend fun saveGift(
        w: String,
        op: String,
        g: Gift,
        /** The envelope it was read from. */
        scanId: String? = null,
    ) =
        desk.write(w, op, "gift") {
            check(
                Rules.text(g.person, "person"),
                if (g.kind.isMoney) Rules.amount(g.value) else g.value?.let { Rules.amount(it) },
            )
            if (g.kind.isMoney) g.accountId?.let { account(it) }
            if (g.expenseId != null) active(g.expenseId)
            val new = g.copy(weddingId = w, accountId = g.accountId.takeIf { g.kind.isMoney })
            val old = books.gifts.find { it.id == g.id }
            if (old == null) dao.add(new.copy(at = now)) else dao.change(new.copy(at = old.at))
            log(
                "gift",
                g.id,
                if (old == null) "added" else "changed",
                g.person,
                old?.let(::facts).orEmpty(),
                facts(new),
            )
            scanId?.let { scanDone(it, "gift", g.id) }
            g.id
        }

    suspend fun reverseGift(w: String, op: String, id: String, reason: String) =
        desk.write(w, op, "gift.reverse") {
            val g = books.gifts.find { it.id == id } ?: refuse(Problem.NOT_FOUND)
            check(Rules.text(reason, "reason"))
            dao.change(g.copy(status = EntryStatus.REVERSED))
            log("gift", id, "reversed", g.person, reason = reason)
            id
        }

    // ---- from scans: the entry, its papers and the scan change together or not at all
    /** A checked bill becomes one expense. What it teaches is kept as a rule, if the user allows that. */
    suspend fun postScan(w: String, op: String, scanId: String, n: NewExpense, learn: ScanRule? = null) =
        desk.write(w, op, "scan.expense") {
            val pages = openScan(scanId)
            val e =
                insertExpense(
                    n.copy(
                        expense =
                            n.expense.copy(source = Source.SCAN, sourceId = scanId, documentId = pages.firstOrNull())
                    )
                )
            scanDone(scanId, "expense", e.id)
            learn?.let { learn(it) }
            e.id
        }

    /**
     * One paper, several expenses: a bill that is divided among ceremonies, or a note with one thing on each line.
     * [total] makes sure that nothing gets lost or doubled.
     */
    suspend fun postScanParts(
        w: String,
        op: String,
        scanId: String,
        parts: List<NewExpense>,
        total: Money? = null,
        learn: ScanRule? = null,
    ) =
        desk.write(w, op, "scan.parts") {
            val pages = openScan(scanId)
            if (parts.isEmpty()) refuse(Problem.REQUIRED, "lines")
            val sum = parts.sumMoney { it.expense.amount }
            if (total != null && sum != total)
                refuse(Problem.SPLIT_MISMATCH, "lines", Format.money(total - sum, plus = true))
            val made = parts.mapIndexed { i, n ->
                insertExpense(
                    n.copy(
                        expense =
                            n.expense.copy(
                                source = Source.SCAN,
                                sourceId = if (i == 0) scanId else "$scanId:$i",
                                documentId = pages.firstOrNull(),
                            ),
                        evenIfDouble = n.evenIfDouble || i > 0,
                    )
                )
            }
            scanDone(scanId, "expense", made.first().id)
            learn?.let { learn(it) }
            made.first().id
        }

    /**
     * The same bill was entered twice. One entry stays and gets the other's paper; the other is reversed and stays
     * visible as such. A payment on it has to be sorted out first.
     */
    suspend fun mergeDouble(w: String, op: String, keepId: String, dropId: String, reason: String) =
        desk.write(w, op, "merge") {
            val keep = active(keepId)
            val drop = active(dropId)
            if (keepId == dropId) refuse(Problem.FAILED)
            if (drop.sourceId != null && drop.source.isLinked) refuse(Problem.STILL_IN_USE)
            if (books.paid(drop).isPositive) refuse(Problem.STILL_IN_USE, "payment", Format.money(books.paid(drop)))
            if (keep.documentId == null && drop.documentId != null)
                dao.change(keep.copy(documentId = drop.documentId, updatedAt = now))
            for (d in dao.listDocument(w)) if (d.linkKind == "expense" && d.linkId == dropId)
                dao.change(d.copy(linkId = keepId))
            reverseNow(drop, reason)
            log("expense", keepId, "merged", keep.title, reason = reason)
            keepId
        }

    /** A checked slip becomes one payment. It stays "not verified" until somebody has seen it in the bank. */
    suspend fun postScanPayment(w: String, op: String, scanId: String, n: NewPayment) =
        desk.write(w, op, "scan.payment") {
            val pages = openScan(scanId)
            val p = insertPayment(n.copy(payment = n.payment.copy(documentId = pages.firstOrNull())))
            scanDone(scanId, "payment", p.id)
            p.id
        }

    /** The paper belongs to an entry that is there already. No sum changes. */
    suspend fun attachScan(w: String, op: String, scanId: String, kind: String, id: String) =
        desk.write(w, op, "scan.attach") {
            val pages = openScan(scanId)
            when (kind) {
                "expense" -> {
                    val e = active(id)
                    if (e.documentId == null) dao.change(e.copy(documentId = pages.firstOrNull(), updatedAt = now))
                    log("expense", id, "paper attached", e.title)
                }
                "payment" -> {
                    val p = books.payment(id) ?: refuse(Problem.NOT_FOUND)
                    if (p.documentId == null) dao.change(p.copy(documentId = pages.firstOrNull(), updatedAt = now))
                    log("payment", id, "paper attached", p.payee)
                }
                "vendor" -> books.vendor(id) ?: refuse(Problem.NOT_FOUND)
                "contract" -> {
                    val c = books.contract(id) ?: refuse(Problem.NOT_FOUND)
                    if (c.documentId == null) dao.change(c.copy(documentId = pages.firstOrNull()))
                    log("contract", id, "paper attached", c.title)
                }
            }
            scanDone(scanId, kind, id)
            id
        }

    // ---- accounts and people
    suspend fun saveAccount(w: String, op: String, a: Account) =
        desk.write(w, op, "account") {
            check(Rules.text(a.name, "name"))
            val old = books.account(a.id)
            if (a.archived && books.byAccount.find { it.account.id == a.id }?.balance?.isZero == false)
                refuse(Problem.STILL_IN_USE)
            if (a.isDefault)
                books.accounts
                    .filter { it.isDefault && it.id != a.id }
                    .forEach { dao.change(it.copy(isDefault = false)) }
            if (old == null) dao.add(a.copy(weddingId = w, position = books.accounts.size, createdAt = now))
            else dao.change(a.copy(weddingId = w, createdAt = old.createdAt))
            log(
                "account",
                a.id,
                if (old == null) "added" else "changed",
                a.name,
                old?.let { mapOf("name" to it.name, "opening" to Format.money(it.opening)) }.orEmpty(),
                mapOf("name" to a.name, "opening" to Format.money(a.opening)),
            )
            a.id
        }

    suspend fun saveMember(w: String, op: String, m: Member) =
        desk.write(w, op, "member") {
            check(Rules.text(m.name, "name"))
            val old = books.member(m.id)
            if (old == null) dao.add(m.copy(weddingId = w, createdAt = now))
            else dao.change(m.copy(weddingId = w, createdAt = old.createdAt))
            log(
                "member",
                m.id,
                if (old == null) "added" else "changed",
                m.name,
                old?.let { mapOf("role" to it.role.name) }.orEmpty(),
                mapOf("role" to m.role.name),
            )
            m.id
        }

    // ---- budget
    suspend fun setBudget(w: String, op: String, budget: Money?, reserve: Money?, reason: String = "") =
        desk.write(w, op, "budget") {
            if (budget != null) check(Rules.amount(budget))
            if (reserve != null) {
                if (reserve.isNegative) refuse(Problem.NOT_POSITIVE, "reserve")
                check(
                    Rules.atMost(books.reserveDrawn, reserve, Problem.STILL_IN_USE, "reserve"),
                    budget?.let { Rules.atMost(reserve, it, Problem.MORE_THAN_AVAILABLE, "reserve") },
                )
            }
            if (budget != wedding.budget)
                change(
                    BudgetChange(
                        newId(),
                        w,
                        BudgetChangeKind.TOTAL,
                        before = wedding.budget,
                        after = budget,
                        amount = (budget ?: Money.ZERO) - (wedding.budget ?: Money.ZERO),
                        reason = reason,
                    )
                )
            if (reserve != wedding.reserve)
                change(
                    BudgetChange(
                        newId(),
                        w,
                        BudgetChangeKind.RESERVE,
                        before = wedding.reserve,
                        after = reserve,
                        amount = (reserve ?: Money.ZERO) - (wedding.reserve ?: Money.ZERO),
                        reason = reason,
                    )
                )
            dao.change(wedding.copy(budget = budget, reserve = reserve, updatedAt = now))
            w
        }

    suspend fun setCaps(w: String, op: String, caps: Map<String, Money?>, reason: String = "") =
        desk.write(w, op, "caps") {
            for ((id, cap) in caps) {
                val c = books.category(id) ?: refuse(Problem.NOT_FOUND, "category")
                if (cap?.isNegative == true) refuse(Problem.NOT_POSITIVE, "cap")
                if (c.cap != cap) {
                    if (c.locked) refuse(Problem.CATEGORY_LOCKED, "category", c.name)
                    cap(c, cap, reason)
                }
            }
            w
        }

    /** Moves planned money from one category to another. The total stays the same. */
    suspend fun moveCap(w: String, op: String, from: String, to: String, amount: Money, reason: String = "") =
        desk.write(w, op, "cap.move") {
            val a = books.category(from) ?: refuse(Problem.NOT_FOUND, "from")
            val b = books.category(to) ?: refuse(Problem.NOT_FOUND, "to")
            if (a.id == b.id) refuse(Problem.DUPLICATE, "to")
            (listOf(a, b).find { it.locked })?.let { refuse(Problem.CATEGORY_LOCKED, "category", it.name) }
            check(Rules.amount(amount), Rules.atMost(amount, a.cap ?: Money.ZERO, Problem.MORE_THAN_AVAILABLE))
            dao.change(a.copy(cap = a.cap!! - amount))
            dao.change(b.copy(cap = (b.cap ?: Money.ZERO) + amount))
            change(BudgetChange(newId(), w, BudgetChangeKind.MOVE, a.id, b.id, amount = amount, reason = reason))
            w
        }

    suspend fun drawReserve(w: String, op: String, toCategory: String, amount: Money, reason: String) =
        desk.write(w, op, "reserve.draw") {
            val c = books.category(toCategory) ?: refuse(Problem.NOT_FOUND, "category")
            check(
                Rules.amount(amount),
                Rules.atMost(amount, books.reserveLeft ?: Money.ZERO, Problem.MORE_THAN_AVAILABLE),
            )
            dao.change(c.copy(cap = (c.cap ?: Money.ZERO) + amount))
            change(
                BudgetChange(
                    newId(),
                    w,
                    BudgetChangeKind.RESERVE_DRAW,
                    toCategoryId = c.id,
                    amount = amount,
                    reason = reason,
                )
            )
            w
        }

    /** A change of a cap that someone else in the family has to agree to. It has no effect until then. */
    suspend fun requestCap(w: String, op: String, categoryId: String, amount: Money, reason: String, by: String) =
        desk.write(w, op, "cap.request") {
            val c = books.category(categoryId) ?: refuse(Problem.NOT_FOUND, "category")
            check(Rules.amount(amount), Rules.text(reason, "reason"))
            val id = newId()
            dao.add(
                BudgetChange(
                    id,
                    w,
                    BudgetChangeKind.CAP,
                    c.id,
                    before = c.cap,
                    after = (c.cap ?: Money.ZERO) + amount,
                    amount = amount,
                    reason = reason,
                    requestedBy = by,
                    status = Approval.PENDING,
                    at = now,
                )
            )
            id
        }

    suspend fun decideCap(w: String, op: String, changeId: String, agree: Boolean, by: String) =
        desk.write(w, op, "cap.decide") {
            val r = books.approvals.find { it.id == changeId } ?: refuse(Problem.ALREADY_RECORDED)
            if (agree) {
                val c = books.category(r.categoryId) ?: refuse(Problem.NOT_FOUND)
                dao.change(c.copy(cap = (c.cap ?: Money.ZERO) + r.amount))
            }
            dao.change(
                r.copy(status = if (agree) Approval.APPLIED else Approval.DECLINED, decidedBy = by, decidedAt = now)
            )
            log(
                "budget",
                r.id,
                if (agree) "approved" else "declined",
                r.reason,
                after = mapOf("amount" to Format.money(r.amount), "by" to by),
            )
            r.id
        }

    suspend fun saveCategory(w: String, op: String, c: Category) =
        desk.write(w, op, "category") {
            check(Rules.text(c.name, "name"))
            val old = books.category(c.id)
            if (
                books.categories.any {
                    it.id != c.id && !it.archived && it.parentId == c.parentId && it.name.equals(c.name.trim(), true)
                }
            )
                refuse(Problem.DUPLICATE, "name")
            if (c.cap?.isNegative == true) refuse(Problem.NOT_POSITIVE, "cap")
            if (old == null) {
                dao.add(c.copy(weddingId = w, name = c.name.trim(), position = books.categories.size))
                if (c.cap != null)
                    change(
                        BudgetChange(
                            newId(),
                            w,
                            BudgetChangeKind.CAP,
                            c.id,
                            after = c.cap,
                            amount = c.cap!!,
                            reason = c.name,
                        )
                    )
            } else {
                if (c.cap != old.cap) cap(old, c.cap, "")
                dao.change(c.copy(weddingId = w))
            }
            c.id
        }

    suspend fun lockCategories(w: String, op: String, locked: Map<String, Boolean>) =
        desk.write(w, op, "category.lock") {
            for ((id, l) in locked) {
                val c = books.category(id) ?: refuse(Problem.NOT_FOUND)
                if (c.locked != l) {
                    dao.change(c.copy(locked = l))
                    log("category", id, if (l) "locked" else "unlocked", c.name)
                }
            }
            w
        }

    // ---- vendors, quotes, contracts, instalments
    suspend fun saveVendor(w: String, op: String, v: Vendor) =
        desk.write(w, op, "vendor") {
            check(Rules.text(v.name, "name"))
            if (v.gstin.isNotBlank() && !GSTIN.matches(v.gstin.trim().uppercase()))
                refuse(Problem.NOT_A_NUMBER, "gstin")
            val old = books.vendor(v.id)
            val new = v.copy(weddingId = w, name = v.name.trim(), gstin = v.gstin.trim().uppercase(), updatedAt = now)
            if (old == null) dao.add(new.copy(createdAt = now)) else dao.change(new.copy(createdAt = old.createdAt))
            log(
                "vendor",
                v.id,
                if (old == null) "added" else "changed",
                v.name,
                old?.let { mapOf("stage" to it.stage.name, "phone" to it.phone) }.orEmpty(),
                mapOf("stage" to v.stage.name, "phone" to v.phone),
            )
            v.id
        }

    suspend fun saveQuote(w: String, op: String, q: Quote, lines: List<QuoteLine>) =
        desk.write(w, op, "quote") {
            check(Rules.amount(q.base), Rules.text(q.subject, "subject"))
            if (books.vendor(q.vendorId) == null) refuse(Problem.NOT_FOUND, "vendor")
            val old = dao.getQuote(w, q.id)
            if (old == null) dao.add(q.copy(weddingId = w, createdAt = now))
            else {
                dao.change(q.copy(weddingId = w, createdAt = old.createdAt))
                dao.listQuoteLine(w).filter { it.quoteId == q.id }.forEach { dao.deleteQuoteLine(w, it.id) }
            }
            lines.forEachIndexed { i, l -> dao.add(l.copy(weddingId = w, quoteId = q.id, position = i)) }
            q.id
        }

    /**
     * Takes one quote and declines the others for the same thing. The contract starts as a draft with the quoted total.
     */
    suspend fun chooseQuote(w: String, op: String, quoteId: String, contractId: String) =
        desk.write(w, op, "quote.choose") {
            val t = books.quotes.find { it.quote.id == quoteId } ?: refuse(Problem.NOT_FOUND)
            val q = t.quote
            val v = t.vendor ?: refuse(Problem.NOT_FOUND)
            books.quotes
                .filter { it.quote.subject.equals(q.subject, true) }
                .forEach {
                    dao.change(
                        it.quote.copy(status = if (it.quote.id == q.id) QuoteStatus.CHOSEN else QuoteStatus.DECLINED)
                    )
                }
            dao.change(
                v.copy(
                    stage = if (v.stage == VendorStage.ENQUIRY) VendorStage.SHORTLISTED else v.stage,
                    updatedAt = now,
                )
            )
            dao.add(
                Contract(
                    contractId,
                    w,
                    v.side,
                    v.id,
                    title = q.subject,
                    agreed = t.total,
                    categoryId = q.categoryId,
                    ceremonyId = q.ceremonyId,
                    createdAt = now,
                    updatedAt = now,
                )
            )
            log("contract", contractId, "drafted", v.name, after = mapOf("agreed" to Format.money(t.total)))
            contractId
        }

    suspend fun saveContract(w: String, op: String, c: Contract) =
        desk.write(w, op, "contract") {
            check(Rules.amount(c.agreed), Rules.text(c.title, "title"))
            val v = books.vendor(c.vendorId) ?: refuse(Problem.NOT_FOUND, "vendor")
            val old = books.contract(c.id)
            if (old == null) dao.add(c.copy(weddingId = w, createdAt = now, updatedAt = now))
            else dao.change(c.copy(weddingId = w, createdAt = old.createdAt, updatedAt = now))
            if (
                c.status == ContractStatus.SIGNED &&
                    v.stage in listOf(VendorStage.ENQUIRY, VendorStage.SHORTLISTED, VendorStage.STANDBY)
            )
                dao.change(v.copy(stage = VendorStage.BOOKED, updatedAt = now))
            log(
                "contract",
                c.id,
                if (old == null) "added" else "changed",
                v.name,
                old?.let { mapOf("agreed" to Format.money(it.agreed), "status" to it.status.name) }.orEmpty(),
                mapOf("agreed" to Format.money(c.agreed), "status" to c.status.name),
            )
            c.id
        }

    /** Ends a contract. A cancellation fee is an expense; what was paid beyond it is money the vendor owes back. */
    suspend fun cancelContract(
        w: String,
        op: String,
        id: String,
        fee: Money,
        categoryId: String?,
        on: LocalDate,
        reason: String,
    ) =
        desk.write(w, op, "contract.cancel") {
            val c = books.contract(id) ?: refuse(Problem.NOT_FOUND)
            if (c.status == ContractStatus.CANCELLED) refuse(Problem.ALREADY_REVERSED)
            check(Rules.text(reason, "reason"))
            if (fee.isNegative) refuse(Problem.NOT_POSITIVE, "fee")
            dao.change(c.copy(status = ContractStatus.CANCELLED, updatedAt = now))
            books.milestones.filter { it.contractId == id && !it.waived }.forEach { dao.change(it.copy(waived = true)) }
            if (fee.isPositive) {
                val e =
                    insertExpense(
                        NewExpense(
                            Expense(
                                newId(),
                                w,
                                c.side,
                                reason,
                                fee,
                                on,
                                categoryId ?: c.categoryId ?: refuse(Problem.REQUIRED, "category"),
                                c.ceremonyId,
                                c.vendorId,
                                id,
                            )
                        )
                    )
                payOldest(e, books.advances.filter { it.first.vendorId == c.vendorId })
            }
            books.vendor(c.vendorId)?.let { v ->
                if (books.contracts.none { it.vendorId == v.id && it.id != id && it.status.binds })
                    dao.change(v.copy(stage = VendorStage.CANCELLED, updatedAt = now))
            }
            log("contract", id, "cancelled", c.title, after = mapOf("fee" to Format.money(fee)), reason = reason)
            id
        }

    suspend fun saveMilestone(w: String, op: String, m: Milestone) =
        desk.write(w, op, "milestone") {
            check(Rules.amount(m.amount), Rules.text(m.title, "title"))
            if (books.milestone(m.id) == null) dao.add(m.copy(weddingId = w, createdAt = now))
            else dao.change(m.copy(weddingId = w))
            m.id
        }

    suspend fun saveMilestones(w: String, op: String, contractId: String, list: List<Milestone>) =
        desk.write(w, op, "milestones") {
            val c = books.contract(contractId) ?: refuse(Problem.NOT_FOUND)
            list.forEach { check(Rules.amount(it.amount), Rules.text(it.title, "title")) }
            if (list.sumMoney { it.amount } != c.agreed)
                refuse(
                    Problem.SPLIT_MISMATCH,
                    "milestones",
                    Format.money(c.agreed - list.sumMoney { it.amount }, plus = true),
                )
            books.milestones
                .filter { it.contractId == contractId }
                .forEach {
                    if (books.paidOn(it).isPositive) refuse(Problem.STILL_IN_USE) else dao.deleteMilestone(w, it.id)
                }
            list.forEachIndexed { i, m ->
                dao.add(
                    m.copy(
                        weddingId = w,
                        contractId = contractId,
                        vendorId = c.vendorId,
                        side = c.side,
                        position = i,
                        createdAt = now,
                    )
                )
            }
            contractId
        }

    // ---- private Mahr: beside the books, never in them
    suspend fun saveMahr(w: String, op: String, m: Mahr) =
        desk.write(w, op, "mahr") {
            if (m.prompt.isNegative || m.deferred.isNegative || m.promptGoldMg < 0 || m.deferredGoldMg < 0)
                refuse(Problem.NOT_POSITIVE, "amount")
            val old = dao.getMahr(w, m.id)
            if (old == null) {
                if (dao.listMahr(w).isNotEmpty()) refuse(Problem.DUPLICATE)
                dao.add(m.copy(weddingId = w, at = now))
            } else {
                val b = com.wedledger.core.finance.MahrBook(m, dao.listMahrPayment(w))
                if (MahrPart.entries.any { b.open(it).isNegative || b.openGold(it) < 0 })
                    refuse(Problem.STILL_IN_USE, "amount")
                dao.change(m.copy(weddingId = w, at = old.at))
            }
            m.id
        }

    suspend fun payMahr(w: String, op: String, p: MahrPayment) =
        desk.write(w, op, "mahr.pay") {
            val m = dao.getMahr(w, p.mahrId) ?: refuse(Problem.NOT_FOUND)
            val b = com.wedledger.core.finance.MahrBook(m, dao.listMahrPayment(w))
            if (p.amount.isNegative || p.goldMg < 0 || (p.amount.isZero && p.goldMg == 0L))
                refuse(Problem.NOT_POSITIVE, "amount")
            check(Rules.atMost(p.amount, b.open(p.part), Problem.MORE_THAN_DUE))
            if (p.goldMg > b.openGold(p.part)) refuse(Problem.MORE_THAN_DUE, "gold", "${b.openGold(p.part) / 1000.0} g")
            dao.add(p.copy(weddingId = w, at = now))
            p.id
        }

    suspend fun reverseMahrPayment(w: String, op: String, id: String) =
        desk.write(w, op, "mahr.reverse") {
            val p = dao.getMahrPayment(w, id) ?: refuse(Problem.NOT_FOUND)
            if (p.status == EntryStatus.REVERSED) refuse(Problem.ALREADY_REVERSED)
            dao.change(p.copy(status = EntryStatus.REVERSED))
            id
        }

    // ---- closing
    suspend fun signOff(w: String, op: String, what: String, who: String) =
        desk.write(w, op, "signoff") {
            dao.add(SignOff(newId(), w, what, who, now))
            log("wedding", w, "signed off", "$what · $who")
            w
        }

    /**
     * After closing nothing can be written any more until the books are opened again. Open points stop it, unless the
     * user accepts them by name.
     */
    suspend fun close(w: String, op: String, evenIfOpen: Boolean, reason: String = "") =
        desk.write(w, op, "close") {
            if (!books.isSound) refuse(Problem.TOTAL_MISMATCH)
            if (!books.closing.isReady) {
                if (!evenIfOpen) refuse(Problem.STILL_IN_USE)
                check(Rules.text(reason, "reason"))
            }
            dao.change(wedding.copy(status = WeddingStatus.CLOSED, closedAt = now, updatedAt = now))
            log("wedding", w, "closed", wedding.title, reason = reason)
            w
        }

    suspend fun setStatus(w: String, op: String, status: WeddingStatus, reason: String = "") =
        desk.write(w, op, "status", evenIfClosed = true) {
            dao.change(
                wedding.copy(
                    status = status,
                    closedAt = if (status == WeddingStatus.ACTIVE) null else wedding.closedAt ?: now,
                    updatedAt = now,
                )
            )
            log(
                "wedding",
                w,
                status.name.lowercase(),
                wedding.title,
                mapOf("status" to wedding.status.name),
                mapOf("status" to status.name),
                reason,
            )
            w
        }

    suspend fun changeWedding(w: String, op: String, new: Wedding) =
        desk.write(w, op, "wedding") {
            check(Rules.text(new.title, "title"))
            if (new.startDate != null && new.endDate != null && new.endDate!! < new.startDate)
                refuse(Problem.DATE_ORDER, "endDate")
            dao.change(
                new.copy(
                    id = w,
                    budget = wedding.budget,
                    reserve = wedding.reserve,
                    status = wedding.status,
                    closedAt = wedding.closedAt,
                    createdAt = wedding.createdAt,
                    updatedAt = now,
                )
            )
            log(
                "wedding",
                w,
                "changed",
                new.title,
                mapOf("title" to wedding.title, "mode" to wedding.mode.name, "from" to Format.date(wedding.startDate)),
                mapOf("title" to new.title, "mode" to new.mode.name, "from" to Format.date(new.startDate)),
            )
            w
        }

    private companion object {
        val GSTIN = Regex("[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]")
    }
}

/** Records with a source id of their own keep their amount in step with it. */
internal val Source.isLinked
    get() = this == Source.GROCERY || this == Source.LABOUR || this == Source.DEPOSIT || this == Source.EQUIPMENT

// ---- steps shared by several actions, always inside one Entry
internal fun Entry.active(id: String?): Expense {
    val e = books.expense(id) ?: refuse(Problem.NOT_FOUND, "expense")
    if (e.status == EntryStatus.REVERSED) refuse(Problem.ALREADY_REVERSED, "expense")
    return e
}

internal fun Entry.account(id: String): Account {
    val a = books.account(id) ?: refuse(Problem.NOT_FOUND, "account")
    if (a.archived) refuse(Problem.NOT_FOUND, "account")
    return a
}

internal fun Entry.from(p: Payment) {
    when (p.funding) {
        Funding.ACCOUNT -> account(p.accountId ?: refuse(Problem.REQUIRED, "account"))
        Funding.MEMBER -> if (books.member(p.memberId) == null) refuse(Problem.REQUIRED, "member")
        Funding.DEPOSIT -> if (p.depositId == null) refuse(Problem.REQUIRED, "deposit")
    }
}

internal suspend fun Entry.change(c: BudgetChange) = dao.add(c.copy(at = now))

internal suspend fun Entry.cap(c: Category, cap: Money?, reason: String) {
    dao.change(c.copy(cap = cap))
    change(
        BudgetChange(
            newId(),
            w,
            BudgetChangeKind.CAP,
            c.id,
            before = c.cap,
            after = cap,
            amount = (cap ?: Money.ZERO) - (c.cap ?: Money.ZERO),
            reason = reason,
        )
    )
}

internal suspend fun Entry.insertExpense(n: NewExpense): Expense {
    val e = n.expense
    check(
        Rules.amount(e.amount),
        Rules.text(e.title, "title"),
        Rules.split(e.amount, n.splits.values),
        e.tax?.let { Rules.atMost(it, e.amount, Problem.TOTAL_MISMATCH, "tax") },
        if (n.lines.isNotEmpty() && n.lines.sumMoney { it.amount } != e.amount)
            Issue(Problem.TOTAL_MISMATCH, "lines", Format.money(e.amount - n.lines.sumMoney { it.amount }, plus = true))
        else null,
    )
    val c = books.category(e.categoryId) ?: refuse(Problem.REQUIRED, "category")
    val root = books.rootOf(c.id)!!
    if ((c.locked || root.locked) && !n.evenIfLocked) refuse(Problem.CATEGORY_LOCKED, "category", root.name)
    if (!n.evenIfDouble && e.invoiceNo.isNotBlank() && e.vendorId != null)
        books.expenses
            .find { it.vendorId == e.vendorId && it.invoiceNo.trim().equals(e.invoiceNo.trim(), true) }
            ?.let { refuse(Problem.DUPLICATE, "invoice", it.title) }
    val new =
        e.copy(
            weddingId = w,
            title = e.title.trim(),
            nature = root.nature,
            status = EntryStatus.ACTIVE,
            createdAt = now,
            updatedAt = now,
        )
    dao.add(new)
    n.lines.forEachIndexed { i, l -> dao.add(l.copy(weddingId = w, expenseId = e.id, position = i)) }
    n.splits.forEach { (s, m) -> dao.add(ExpenseSplit(newId(), w, e.id, s, m)) }
    log("expense", e.id, "added", new.title, after = facts(new))
    n.payNow?.let { p ->
        check(Rules.amount(p.amount), Rules.atMost(p.amount, e.amount, Problem.MORE_THAN_DUE, "payment"))
        insertPayment(
            NewPayment(
                p.copy(
                    vendorId = e.vendorId,
                    workerId = e.workerId,
                    payee = p.payee.ifBlank { books.vendor(e.vendorId)?.name ?: new.title },
                ),
                listOf(e.id to p.amount),
                n.evenIfDouble,
            ),
            mapOf(e.id to e.amount),
        )
    }
    return new
}

/** [just] holds bills written in this same action, which the books read at its start don't know yet. */
internal suspend fun Entry.insertPayment(n: NewPayment, just: Map<String, Money> = emptyMap()): Payment {
    val p = n.payment.copy(weddingId = w, createdAt = now, updatedAt = now)
    check(Rules.amount(p.amount))
    from(p)
    if (p.funding == Funding.DEPOSIT) refuse(Problem.FAILED)
    if (p.method == Method.CHEQUE && p.reference.isBlank()) refuse(Problem.REQUIRED, "reference")
    if (!n.evenIfDouble && p.reference.isNotBlank())
        books.counted
            .find { it.reference.trim().equals(p.reference.trim(), true) }
            ?.let { refuse(Problem.DUPLICATE, "reference", it.payee) }
    dao.add(p)
    log("payment", p.id, "added", p.payee, after = facts(p))
    val on =
        n.on
            ?: Rules.oldestFirst(
                p.amount,
                books.expenses
                    .filter {
                        (p.vendorId != null && it.vendorId == p.vendorId) ||
                            (p.workerId != null && it.workerId == p.workerId)
                    }
                    .sortedWith(compareBy({ it.date }, { it.createdAt }))
                    .map { it.id to books.due(it) },
            )
    var free = p.amount
    val due = HashMap(just)
    for ((id, m) in on) {
        val d = due[id] ?: books.due(active(id))
        check(Rules.allocation(m, d, free))
        dao.add(Allocation(newId(), w, p.id, id, m, now))
        free -= m
        due[id] = d - m
    }
    // A weekly or monthly payment plans the next one as soon as it is paid in full, until the wedding is over.
    books.milestone(p.milestoneId)?.let { m ->
        if (m.repeat != Repeat.NONE && p.status.counts && books.paidOn(m) + p.amount >= m.amount) {
            val next = m.dueOn?.let { if (m.repeat == Repeat.WEEKLY) it.plusWeeks(1) else it.plusMonths(1) }
            val end = wedding.endDate ?: wedding.startDate
            if (
                next != null &&
                    (end == null || next <= end) &&
                    books.milestones.none { it.title == m.title && it.vendorId == m.vendorId && it.dueOn == next }
            )
                dao.add(m.copy(id = newId(), dueOn = next, createdAt = now))
        }
    }
    return p
}

/** Loosens payments until they aren't more than the bill any more. Returns how much came free, by payment. */
internal suspend fun Entry.fit(e: Expense, net: Money): Map<String, Money> {
    val live =
        dao.listAllocation(w).filter {
            it.expenseId == e.id && it.releasedAt == null && books.payment(it.paymentId)?.status?.counts == true
        }
    val free = LinkedHashMap<String, Money>()
    for ((id, left) in Rules.loosen(net, live)) {
        val a = live.first { it.id == id }
        dao.change(if (left.isZero) a.copy(releasedAt = now) else a.copy(amount = left))
        free[a.paymentId] = (free[a.paymentId] ?: Money.ZERO) + a.amount - left
    }
    return free
}

internal suspend fun Entry.creditNow(
    e: Expense,
    kind: CreditKind,
    amount: Money,
    on: LocalDate,
    reason: String,
    refundBy: LocalDate? = null,
    expectRefund: Boolean = false,
): String {
    check(Rules.amount(amount), Rules.atMost(amount, books.net(e), Problem.MORE_THAN_BOUGHT))
    val c = Credit(newId(), w, e.id, kind, amount, on, reason, now)
    dao.add(c)
    val free = fit(e, books.net(e) - amount)
    if (books.splits(e).isNotEmpty()) Unit // the parts keep their proportion; the engine applies it to what is left
    if (e.held > (books.net(e) - amount - books.paid(e)).orZeroIfNegative())
        dao.change(e.copy(held = (books.net(e) - amount - books.paid(e)).orZeroIfNegative(), updatedAt = now))
    if (expectRefund)
        for ((pid, m) in free) books
            .payment(pid)
            ?.takeIf { it.funding != Funding.DEPOSIT }
            ?.let {
                dao.add(
                    Refund(
                        newId(),
                        w,
                        it.side,
                        e.title,
                        m,
                        pid,
                        it.vendorId,
                        expectedOn = refundBy,
                        note = reason,
                        at = now,
                    )
                )
            }
    log(
        "expense",
        e.id,
        kind.name.lowercase(),
        e.title,
        mapOf("net" to Format.money(books.net(e))),
        mapOf("net" to Format.money(books.net(e) - amount)),
        reason,
    )
    return c.id
}

internal suspend fun Entry.reverseNow(e: Expense, reason: String) {
    dao.listAllocation(w)
        .filter { it.expenseId == e.id && it.releasedAt == null }
        .forEach { dao.change(it.copy(releasedAt = now)) }
    dao.change(
        e.copy(
            status = EntryStatus.REVERSED,
            held = Money.ZERO,
            reversedAt = now,
            reversalReason = reason,
            updatedAt = now,
        )
    )
    log("expense", e.id, "reversed", e.title, facts(e), reason = reason)
}

/** Uses advances that are already with the vendor for a new bill. */
internal suspend fun Entry.payOldest(e: Expense, advances: List<Pair<Payment, Money>>) {
    var due = e.amount
    for ((p, free) in advances.sortedBy { it.first.date }) {
        if (!due.isPositive) break
        val m = minOf(due, free)
        dao.add(Allocation(newId(), w, p.id, e.id, m, now))
        due -= m
    }
}

internal fun Entry.facts(e: Expense) =
    mapOf(
        "title" to e.title,
        "amount" to Format.money(e.amount),
        "date" to Format.date(e.date),
        "category" to (books.category(e.categoryId)?.name ?: ""),
        "ceremony" to (books.ceremony(e.ceremonyId)?.name ?: ""),
        "vendor" to (books.vendor(e.vendorId)?.name ?: ""),
        "side" to e.side.name,
    )

internal fun Entry.facts(p: Payment) =
    mapOf(
        "payee" to p.payee,
        "amount" to Format.money(p.amount),
        "date" to Format.date(p.date),
        "method" to p.method.name,
        "reference" to p.reference,
        "account" to (books.account(p.accountId)?.name ?: books.member(p.memberId)?.name ?: ""),
    )

internal fun Entry.facts(g: Gift) =
    mapOf("person" to g.person, "kind" to g.kind.name, "value" to Format.money(g.value), "item" to g.item)
