package com.wedledger.feature.money

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

internal fun Screens.accounts() {
    screen(Scr.S096) { CashBook() }
    screen(Scr.S097) { Digital() }
    screen(Scr.S098) { Reimbursements() }
    screen(Scr.S099) { Reconcile() }
    screen(Scr.S100) { Statement() }
    screen(Scr.S104) { Deposits() }
    screen(Scr.S108) { Pool() }
    screen(Scr.S109) { Receipts() }
    screen(Scr.S110) { AccountSetup() }
    screen(Scr.S113) { Taxes() }
    screen(Scr.S115) { Closing() }
}

private fun accountOptions(b: Books) =
    b.accounts.filter { !it.archived }.map { Option(it.id, it.name, it.last4.ifBlank { null }?.let { x -> "*$x" }) }

private val DIGITAL = listOf(AccountKind.BANK, AccountKind.UPI, AccountKind.WALLET)

@Composable
private fun FlowLine(b: Books, f: Books.Flow, showAccount: Boolean = false) {
    val go = LocalGo.current
    val what =
        t(
            when (f.kind) {
                Books.Flow.Kind.PAYMENT -> R.string.payment
                Books.Flow.Kind.REFUND -> R.string.refund
                Books.Flow.Kind.DEPOSIT -> R.string.deposit
                Books.Flow.Kind.DEPOSIT_BACK -> R.string.deposit_back
                Books.Flow.Kind.CONTRIBUTION -> R.string.contribution
                Books.Flow.Kind.GIFT -> R.string.gift
                Books.Flow.Kind.LOAN -> R.string.loan
                Books.Flow.Kind.REPAYMENT -> R.string.loan_repayment
                Books.Flow.Kind.REIMBURSEMENT -> R.string.reimbursement
                Books.Flow.Kind.TRANSFER -> R.string.transfer
            }
        )
    val to =
        when (f.kind) {
            Books.Flow.Kind.PAYMENT -> Scr.S093
            Books.Flow.Kind.REFUND -> Scr.S111
            Books.Flow.Kind.DEPOSIT,
            Books.Flow.Kind.DEPOSIT_BACK -> Scr.S104
            Books.Flow.Kind.CONTRIBUTION -> Scr.S233
            Books.Flow.Kind.GIFT -> Scr.S225
            Books.Flow.Kind.REIMBURSEMENT -> Scr.S098
            else -> null
        }
    Line(
        f.title.ifBlank { what },
        listOfNotNull(dayMonth(f.date), what, b.account(f.accountId)?.name.takeIf { showAccount }).joinToString(" · "),
        value = rs(f.amount, true),
        valueTone = if (f.amount.isNegative) Tone.PLAIN else Tone.GOOD,
        onClick = to?.let { { go(it, f.recordId) } },
    )
}

@Composable
private fun TransferSheet(b: Books, from: String, to: String, m: ScreenModel, onClose: () -> Unit) {
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f = rememberForm("$from>$to") { mapOf("from" to from, "to" to to, "date" to b.today.toString()) }
    Sheet(t(R.string.between_accounts), onClose) {
        Txt(t(R.string.transfer_note), Wl.type.body, Wl.color.soft)
        f.MoneyBox("amount", t(R.string.amount))
        Beside(align = Alignment.Top) {
            f.Pick("from", t(R.string.from), accountOptions(b), Modifier.weight(1f))
            f.Pick("to", t(R.string.to), accountOptions(b), Modifier.weight(1f))
        }
        f.Date("date", t(R.string.date))
        f.Text("ref", t(R.string.reference), hint = t(R.string.optional), last = true)
        f.OtherIssues("amount", "from", "to")
        MainButton(
            t(R.string.save),
            {
                val a = f.money("amount")
                if (a == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
                else
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.ledger.transfer(
                            w,
                            op,
                            Transfer(newId(), w, f["from"], f["to"], a, f.date("date") ?: b.today, f["ref"].trim()),
                        )
                    }
            },
            icon = Sym.SwapHoriz,
            kind = Kind.DARK,
            busy = m.busy,
        )
    }
}

@Composable
private fun CashBook() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S096)
    val boxes = b.byAccount.filter { it.account.kind == AccountKind.CASH }
    val ids = boxes.map { it.account.id }.toSet()
    val f = b.flows.filter { it.accountId in ids }
    var move by rememberSaveable { mutableStateOf(false) }
    val got = f.filter { it.kind == Books.Flow.Kind.TRANSFER }.sumMoney { it.amount }
    val spent = f.filter { it.kind == Books.Flow.Kind.PAYMENT }.sumMoney { -it.amount }
    val bank = b.accounts.find { it.kind in DIGITAL && !it.archived }?.id.orEmpty()
    Page(
        Scr.S096,
        state = null,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.take_from_bank), { move = true }, it, Sym.SwapHoriz, Kind.OUTLINE) },
                { MainButton(t(R.string.log_cash_outlay), { go(Scr.S092) }, it) },
            )
        },
    ) {
        block { Heading(t(R.string.cashbook_and_petty_cash), t(R.string.physical_cash)) }
        block {
            Panel {
                Caps(t(R.string.cash_in_hand))
                BigValue(
                    rs(boxes.sumMoney { it.balance }),
                    tone = if (boxes.sumMoney { it.balance }.isNegative) Tone.BAD else Tone.PLAIN,
                )
                Row {
                    Txt(t(R.string.withdrawn_amount, rs(got)), Wl.type.mono, modifier = Modifier.weight(1f))
                    Txt(t(R.string.spent_amount, rs(spent)), Wl.type.mono)
                }
            }
        }
        if (f.isEmpty())
            block { Empty(Sym.Payments, t(R.string.no_cash_yet), t(R.string.no_cash_note), actionIcon = null) }
        else rows(f, { it.kind.name + it.recordId + it.accountId + it.amount.paise }) { FlowLine(b, it) }
    }
    if (move) TransferSheet(b, bank, ids.firstOrNull().orEmpty(), m) { move = false }
}

@Composable
private fun Digital() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S097)
    val l = b.counted.filter { it.method == Method.UPI || it.method == Method.BANK }
    Page(
        Scr.S097,
        state = null,
        bottom = { MainButton(t(R.string.record_payment), { go(Scr.S092) }, icon = Sym.Add) },
    ) {
        block {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Heading(
                    t(R.string.upi_and_bank_transfers),
                    t(R.string.digital_rail_n, l.count { it.reference.isNotBlank() }),
                )
                Txt(rs(l.sumMoney { it.amount }), Wl.type.key)
            }
        }
        if (l.isEmpty())
            block {
                Empty(Sym.AccountBalance, t(R.string.no_payments_yet), t(R.string.no_payments_note), actionIcon = null)
            }
        else
            rows(l, { it.id }) { p ->
                Line(
                    p.payee.ifBlank { t(R.string.payment) },
                    listOf(p.reference.ifBlank { t(R.string.no_reference) }, p.method.label(), dayMonth(p.date))
                        .joinToString(" · "),
                    value = rs(p.amount),
                    tag = if (p.status == PaymentStatus.UNVERIFIED) p.status.label() else null,
                    tagTone = Tone.WARN,
                    onClick = { go(Scr.S093, p.id) },
                )
            }
        block(gap = 8) { SectionTitle(t(R.string.accounts)) }
        block {
            Rows(
                *b.byAccount
                    .filter { it.account.kind in DIGITAL }
                    .map { a ->
                        @Composable {
                            Line(
                                a.account.name,
                                a.account.last4.ifBlank { null }?.let { "*$it" },
                                value = rs(a.balance),
                                valueTone = if (a.balance.isNegative) Tone.BAD else Tone.PLAIN,
                                onClick = { go(Scr.S110) },
                            )
                        }
                    }
                    .toTypedArray()
            )
        }
    }
}

@Composable
private fun Reimbursements() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S098)
    val l = b.byMember.filter { it.due.isPositive }
    val done = b.byMember.filter { it.spent.isPositive && it.due.isZero }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Page(
        Scr.S098,
        state = null,
        bottom = { MainButton(t(R.string.relative_paid_something), { go(Scr.S081) }, icon = Sym.Add) },
    ) {
        block {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Heading(t(R.string.pending_reimbursements), t(R.string.family_out_of_pocket))
                Txt(rs(l.sumMoney { it.due }), Wl.type.key)
            }
        }
        if (l.isEmpty())
            block { Empty(Sym.CheckCircle, t(R.string.nobody_waits), t(R.string.nobody_waits_note), actionIcon = null) }
        else
            cards(l, { it.member.id }) { x ->
                val bills = b.counted.filter { it.memberId == x.member.id && it.funding == Funding.MEMBER }
                Panel {
                    Beside(gap = 0.dp) {
                        Column(Modifier.weight(1f)) {
                            Txt(x.member.name, Wl.type.labelL)
                            Txt(
                                listOf(bills.take(2).joinToString(", ") { it.payee }, t(R.string.bills_n, bills.size))
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · "),
                                Wl.type.label,
                                Wl.color.soft,
                            )
                        }
                        Txt(rs(x.due), Wl.type.mono)
                    }
                    SmallButton(
                        t(R.string.settle),
                        { open = x.member.id },
                        kind = if (x == l.first()) Kind.PRIMARY else Kind.QUIET,
                    )
                }
            }
        if (done.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.paid_back)) }
            rows(done, { it.member.id }) { x -> Line(x.member.name, value = rs(x.paidBack), valueTone = Tone.GOOD) }
        }
    }
    open?.let { id ->
        val x = b.byMember.find { it.member.id == id } ?: return@let
        val f =
            rememberForm(id) {
                mapOf(
                    "amount" to Form.text(x.due),
                    "account" to b.defaultPayer().drop(2),
                    "method" to Method.UPI.name,
                    "date" to b.today.toString(),
                )
            }
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        Sheet(t(R.string.pay_back_to, x.member.name), { open = null }) {
            f.MoneyBox("amount", t(R.string.amount))
            f.Pick("account", t(R.string.paid_from), accountOptions(b))
            Beside(align = Alignment.Top) {
                f.Pick(
                    "method",
                    t(R.string.rail),
                    Method.entries.map { Option(it.name, it.label()) },
                    Modifier.weight(1f),
                )
                f.Date("date", t(R.string.date), Modifier.weight(1f))
            }
            f.Text("ref", t(R.string.reference), hint = t(R.string.optional), last = true)
            f.OtherIssues("amount", "account")
            Note(t(R.string.pay_back_note))
            MainButton(
                t(R.string.settle),
                {
                    f.money("amount")?.let { a ->
                        m.send(
                            f,
                            {
                                shell.say(saved)
                                open = null
                            },
                        ) { w, op ->
                            m.ledger.reimburse(
                                w,
                                op,
                                Reimbursement(
                                    newId(),
                                    w,
                                    id,
                                    a,
                                    f.date("date") ?: b.today,
                                    f["account"],
                                    f.enum("method", Method.UPI),
                                    f["ref"].trim(),
                                ),
                            )
                        }
                    } ?: run { f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount")) }
                },
                icon = Sym.Check,
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
}

@Composable
private fun Reconcile() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S099)
    val seen = b.counted.filter { it.status == PaymentStatus.CLEARED }
    val open = b.counted.filter { it.status == PaymentStatus.UNVERIFIED }
    val cash = seen.filter { it.method == Method.CASH }.sumMoney { it.amount }
    val others =
        b.findings.filter {
            it !is com.wedledger.core.finance.Finding.Unverified && it !is com.wedledger.core.finance.Finding.Advance
        }
    Page(Scr.S099) {
        block {
            Figure(
                t(R.string.reconciled_balance),
                rs(seen.sumMoney { it.amount }),
                t(R.string.entries_matched, seen.size, b.counted.size),
                tag = t(if (open.isEmpty() && b.isSound) R.string.matched else R.string.check),
                tagTone = if (open.isEmpty() && b.isSound) Tone.GOOD else Tone.WARN,
            )
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.upi_and_bank_matched),
                        value = rs(seen.sumMoney { it.amount } - cash),
                        valueTone = Tone.GOOD,
                    )
                },
                { Line(t(R.string.cashbook_verified), value = rs(cash)) },
                {
                    Line(
                        t(R.string.unmatched_entries),
                        value = "${open.size} (${rs(open.sumMoney { it.amount })})",
                        valueTone = if (open.isEmpty()) Tone.GOOD else Tone.WARN,
                    )
                },
            )
        }
        block { m.Refusal() }
        if (open.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.compare_with_statement)) }
            rows(open, { it.id }) { p ->
                Line(
                    p.payee,
                    listOf(dayMonth(p.date), p.method.label(), p.reference)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    value = rs(p.amount),
                    onClick = { go(Scr.S093, p.id) },
                    trailing = {
                        SmallButton(
                            t(R.string.seen),
                            { m.send { w, op -> m.ledger.setPaymentStatus(w, op, p.id, PaymentStatus.CLEARED) } },
                        )
                    },
                )
            }
        }
        if (others.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.please_look_at)) }
            rows(others, { it.hashCode() }) { FindingLine(b, it) }
        }
        block(gap = 8) { SectionTitle(t(R.string.cross_checks)) }
        rows(b.proofs, { it.name }) { ProofLine(it) }
        block { Txt(t(R.string.cross_checks_note), Wl.type.label, Wl.color.soft) }
    }
}

@Composable
private fun Statement() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S100)
    val f = rememberForm("statement") { mapOf("totals" to "1", "refs" to "1", "mask" to "1") }
    Page(
        Scr.S100,
        state = null,
        bottom = {
            MainButton(
                t(R.string.generate_pdf_statement),
                {
                    go(
                        Scr.S284,
                        "statement:" +
                            listOf("totals", "refs", "mask").joinToString("") { if (f.flag(it)) "1" else "0" },
                    )
                },
                icon = Sym.PictureAsPdf,
            )
        },
    ) {
        block {
            Heading(
                t(R.string.ledger_statement),
                t(R.string.on_device_statement),
                t(R.string.statement_for, b.wedding.title),
            )
        }
        block {
            Rows(
                { f.Toggle("totals", t(R.string.include_category_totals)) },
                { f.Toggle("refs", t(R.string.include_vendor_utr_references)) },
                { f.Toggle("mask", t(R.string.mask_private_family_notes)) },
            )
        }
        block { Note(t(R.string.mahr_never_in_report), Sym.ShieldLock) }
    }
}

@Composable
private fun Deposits() {
    val m = model()
    val b = books() ?: return Loading(Scr.S104)
    val l = b.deposits.filter { it.deposit.status == EntryStatus.ACTIVE }.sortedByDescending { it.held }
    var add by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    Page(Scr.S104, bottom = { MainButton(t(R.string.add_deposit), { add = true }, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.refundable_deposits_held),
                rs(b.depositsHeld),
                t(R.string.deposits_note),
                tag = t(R.string.refundable),
                tagTone = Tone.GOOD,
            )
        }
        if (l.isEmpty())
            block { Empty(Sym.Lock, t(R.string.no_deposits), t(R.string.no_deposits_note), actionIcon = null) }
        else
            rows(l, { it.deposit.id }) { x ->
                val d = x.deposit
                val late = x.held.isPositive && d.refundDue != null && d.refundDue!! < b.today
                Line(
                    d.title,
                    listOfNotNull(
                            b.vendor(d.vendorId)?.name,
                            if (x.held.isPositive) d.refundDue?.let { t(R.string.refund_due_on, dayMonth(it)) }
                            else t(R.string.ended),
                        )
                        .joinToString(" · "),
                    value = rs(if (x.held.isPositive) x.held else d.amount),
                    tag =
                        when {
                            late -> t(R.string.overdue)
                            x.held.isZero && x.kept.isZero -> t(R.string.returned)
                            x.held.isZero -> t(R.string.kept_amount, rs(x.kept))
                            else -> null
                        },
                    tagTone = if (late) Tone.BAD else if (x.kept.isPositive) Tone.WARN else Tone.GOOD,
                    soft = x.held.isZero,
                    onClick = if (x.held.isPositive) ({ open = d.id }) else null,
                )
            }
    }
    if (add) {
        val f = rememberForm("deposit") { mapOf("account" to b.defaultPayer().drop(2), "date" to b.today.toString()) }
        Sheet(t(R.string.add_deposit), { add = false }) {
            ClosedNote()
            f.Text("title", t(R.string.what_for))
            f.MoneyBox("amount", t(R.string.amount))
            f.Pick(
                "vendor",
                t(R.string.vendor),
                b.vendors.filter { !it.archived }.map { Option(it.id, it.name) },
                none = t(R.string.none),
            )
            Beside(align = Alignment.Top) {
                f.Pick("account", t(R.string.paid_from), accountOptions(b), Modifier.weight(1f))
                f.Date("date", t(R.string.date), Modifier.weight(1f))
            }
            f.Date("due", t(R.string.refund_due), optional = true)
            f.Text("ref", t(R.string.reference), hint = t(R.string.optional), last = true)
            f.OtherIssues("title", "amount", "account")
            MainButton(
                t(R.string.save),
                {
                    val a = f.money("amount")
                    if (a == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
                    else
                        m.send(
                            f,
                            {
                                shell.say(saved)
                                add = false
                            },
                        ) { w, op ->
                            m.ledger.addDeposit(
                                w,
                                op,
                                Deposit(
                                    newId(),
                                    w,
                                    b.wedding.mode.defaultSide,
                                    f["title"].trim(),
                                    a,
                                    f.date("date") ?: b.today,
                                    f["account"],
                                    f.or("vendor"),
                                    reference = f["ref"].trim(),
                                    refundDue = f.date("due"),
                                ),
                            )
                        }
                },
                icon = Sym.Check,
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
    open?.let { id ->
        val x = b.deposits.find { it.deposit.id == id } ?: return@let
        val f =
            rememberForm(id) {
                mapOf(
                    "back" to Form.text(x.held),
                    "account" to x.deposit.accountId,
                    "date" to b.today.toString(),
                    "category" to com.wedledger.core.data.Catalogue.categoryId(b.wedding.id, "damage"),
                )
            }
        val back = f.moneyOrZero("back")
        val kept = f.moneyOrZero("kept")
        Sheet(x.deposit.title, { open = null }) {
            Txt(t(R.string.still_held, rs(x.held)), Wl.type.body, Wl.color.soft)
            Beside(align = Alignment.Top) {
                f.MoneyBox("back", t(R.string.given_back), Modifier.weight(1f))
                f.MoneyBox("kept", t(R.string.kept_by_vendor), Modifier.weight(1f))
            }
            f.Pick("account", t(R.string.into_account), accountOptions(b))
            f.Date("date", t(R.string.date))
            if (kept?.isPositive == true) {
                f.Pick("category", t(R.string.category), categoryOptions(b))
                f.Text("reason", t(R.string.why_kept), last = true)
                Note(t(R.string.kept_note))
            }
            f.OtherIssues("back", "kept", "account", "category", "reason")
            MainButton(
                t(R.string.save),
                {
                    if (back == null || kept == null)
                        f.issues = listOf(Issue(Problem.NOT_A_NUMBER, if (back == null) "back" else "kept"))
                    else
                        m.send(
                            f,
                            {
                                shell.say(saved)
                                open = null
                            },
                        ) { w, op ->
                            m.ledger.closeDeposit(
                                w,
                                op,
                                id,
                                back,
                                kept,
                                f.date("date") ?: b.today,
                                f.or("account"),
                                f.or("category"),
                                f["reason"].trim(),
                            )
                        }
                },
                icon = Sym.Check,
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
}

@Composable
private fun Pool() {
    val go = LocalGo.current
    val title = t(R.string.family_pool)
    val b = books() ?: return Loading(Scr.S108, title)
    val l = b.contributions.filter { !it.contribution.cancelled }
    Page(Scr.S108, title, bottom = { MainButton(t(R.string.add_contribution), { go(Scr.S231) }, icon = Sym.Add) }) {
        block {
            Figure(t(R.string.pooled_wedding_fund), rs(b.contributed), t(R.string.pool_note, l.size, rs(b.pledgedOpen)))
        }
        if (l.isEmpty())
            block {
                Empty(Sym.Groups, t(R.string.no_contributions), t(R.string.no_contributions_note), actionIcon = null)
            }
        else
            rows(l, { it.contribution.id }) { x ->
                Line(
                    x.contribution.name,
                    if (x.open.isZero) t(R.string.received_in_full)
                    else t(R.string.received_and_pledged, rs(x.received), rs(x.open)),
                    value = rs(x.contribution.pledged),
                    valueTone = if (x.open.isZero) Tone.GOOD else Tone.PLAIN,
                    onClick = { go(Scr.S233, x.contribution.id) },
                )
            }
    }
}

@Composable
private fun Receipts() {
    val go = LocalGo.current
    val title = t(R.string.receipt_vault)
    val b = books() ?: return Loading(Scr.S109, title)
    val p = papers() ?: return Loading(Scr.S109, title)
    val l = p.documents.filter { it.linkKind == "expense" || it.linkKind == "payment" }
    val without = b.expenses.filter { e -> e.documentId == null && l.none { it.linkId == e.id } }
    Page(Scr.S109, title) {
        block {
            Figure(
                t(R.string.encrypted_offline_vault),
                l.size.toString(),
                t(R.string.vault_note, Actions.size(l.sumOf { it.bytes })),
                unit = t(R.string.receipts),
            )
        }
        if (l.isNotEmpty()) rows(l, { it.id }) { DocumentLine(it) { go(Scr.S279, it.id) } }
        else block { Empty(Sym.Description, t(R.string.no_receipts), t(R.string.no_receipts_note), actionIcon = null) }
        if (without.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.bills_without_receipt, without.size)) }
            rows(without.take(30), { it.id }) { BillLine(b, it) { go(Scr.S082, it.id) } }
        }
    }
}

@Composable
private fun AccountSetup() {
    val m = model()
    val b = books() ?: return Loading(Scr.S110)
    val l = b.byAccount.filter { !it.account.archived }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var move by rememberSaveable { mutableStateOf(false) }
    Page(
        Scr.S110,
        bottom = {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.between_accounts),
                        { move = true },
                        it,
                        Sym.SwapHoriz,
                        Kind.OUTLINE,
                        l.size > 1,
                    )
                },
                { MainButton(t(R.string.add_account), { open = newId() }, it, Sym.Add) },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.configured_payment_accounts),
                l.size.toString(),
                t(R.string.local_labels_only_no_live_bank_credentials_stored),
                unit = t(R.string.accounts),
            )
        }
        rows(l, { it.account.id }) { x ->
            val a = x.account
            Line(
                a.name,
                listOf(
                        a.last4.ifBlank { null }?.let { "*$it" },
                        a.handle.ifBlank { null },
                        a.kind.label(),
                        t(R.string.awaiting_amount, rs(x.awaiting)).takeIf { x.awaiting.isPositive },
                    )
                    .filterNotNull()
                    .joinToString(" · "),
                value = rs(x.balance),
                valueTone = if (x.balance.isNegative) Tone.BAD else Tone.PLAIN,
                tag = if (a.isDefault) t(R.string.default_) else null,
                tagTone = Tone.GOOD,
                onClick = { open = a.id },
            )
        }
    }
    if (move)
        TransferSheet(b, l.getOrNull(0)?.account?.id.orEmpty(), l.getOrNull(1)?.account?.id.orEmpty(), m) {
            move = false
        }
    open?.let { id ->
        val old = b.account(id)
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val f =
            rememberForm(id) {
                mapOf(
                    "name" to (old?.name ?: ""),
                    "kind" to (old?.kind ?: AccountKind.BANK).name,
                    "last4" to (old?.last4 ?: ""),
                    "handle" to (old?.handle ?: ""),
                    "opening" to Form.text(old?.opening?.takeIf { !it.isZero }),
                    "default" to if (old?.isDefault == true) "1" else "0",
                    "side" to (old?.side ?: b.wedding.mode.defaultSide).name,
                )
            }
        fun now(w: String) =
            (old ?: Account(id, w, b.wedding.mode.defaultSide, "", AccountKind.BANK)).copy(
                name = f["name"].trim(),
                kind = f.enum("kind", AccountKind.BANK),
                last4 = f["last4"].filter(Char::isDigit).takeLast(4),
                handle = f["handle"].trim(),
                opening = f.moneyOrZero("opening") ?: Money.ZERO,
                isDefault = f.flag("default"),
                side = f.enum("side", b.wedding.mode.defaultSide),
            )
        Sheet(t(if (old == null) R.string.add_account else R.string.edit_account), { open = null }) {
            ClosedNote()
            f.Text("name", t(R.string.name), hint = t(R.string.account_name_hint))
            f.Pick("kind", t(R.string.kind), AccountKind.entries.map { Option(it.name, it.label()) })
            Beside(align = Alignment.Top) {
                f.NumberBox("last4", t(R.string.last_4_digits), Modifier.weight(1f), "4910")
                f.MoneyBox("opening", t(R.string.opening_balance), Modifier.weight(1f))
            }
            f.Text(
                "handle",
                t(R.string.upi_id),
                hint = t(R.string.optional),
                caps = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                last = true,
            )
            if (b.wedding.mode == Mode.BOTH)
                f.Pick(
                    "side",
                    t(R.string.whose_account),
                    listOf(Side.SHARED, Side.GROOM, Side.BRIDE).map { Option(it.name, it.label()) },
                )
            f.Toggle("default", t(R.string.use_first))
            f.OtherIssues("name", "opening")
            MainButton(
                t(R.string.save),
                {
                    if (f.moneyOrZero("opening") == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "opening"))
                    else
                        m.send(
                            f,
                            {
                                shell.say(saved)
                                open = null
                            },
                        ) { w, op ->
                            m.ledger.saveAccount(w, op, now(w))
                        }
                },
                icon = Sym.Check,
                kind = Kind.DARK,
                busy = m.busy,
            )
            if (old != null)
                LinkText(
                    t(R.string.close_account),
                    {
                        m.send(null, { open = null }) { w, op ->
                            m.ledger.saveAccount(w, op, old.copy(archived = true, isDefault = false))
                        }
                    },
                    tone = Tone.SOFT,
                )
            m.Refusal()
        }
    }
}

@Composable
fun AccountKind.label() =
    t(
        when (this) {
            AccountKind.CASH -> R.string.cash
            AccountKind.BANK -> R.string.bank_account
            AccountKind.UPI -> R.string.upi
            AccountKind.CARD -> R.string.card
            AccountKind.WALLET -> R.string.wallet
        }
    )

private val TDS =
    ListSpec(
        "tds",
        R.string.tds_entry,
        listOf(
            field(Field.What.TITLE, R.string.payee_name, true),
            field(Field.What.AMOUNT, R.string.amount_deducted, true),
            field(Field.What.MEASURE, R.string.rate_and_section),
            field(Field.What.DATE, R.string.date),
            field(Field.What.VENDOR, R.string.vendor),
        ),
        listOf(
            ListState("open", R.string.to_be_deposited, Tone.WARN),
            ListState("paid", R.string.deposited, Tone.GOOD, true),
        ),
    )

@Composable
private fun Taxes() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S113)
    val p = plans()
    val edit = rememberRegister(TDS, m)
    val l = b.byTaxRate.toList()
    val tds = p?.list(TDS.name).orEmpty()
    Page(Scr.S113, bottom = { MainButton(t(R.string.tds_entry), edit::add, icon = Sym.Add, kind = Kind.OUTLINE) }) {
        block {
            Figure(
                t(R.string.total_gst_recorded),
                rs(b.taxRecorded),
                t(
                    R.string.gst_note,
                    l.sumOf { it.second.second },
                    l.joinToString(" / ") { pct(it.first) }.ifBlank { "—" },
                ),
            )
        }
        if (l.isEmpty()) block { Note(t(R.string.no_tax_yet)) }
        else
            rows(l, { it.first }) { (bp, x) ->
                val c =
                    b.expenses
                        .filter { it.taxBp == bp && it.tax != null }
                        .mapNotNull { b.rootOf(it.categoryId) }
                        .distinct()
                        .take(3)
                Line(
                    pct(bp) + " · " + c.map { it.label() }.joinToString(", "),
                    t(R.string.bills_n, x.second),
                    value = rs(x.first),
                    onClick = { go(Scr.S275) },
                )
            }
        if (tds.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.tds_deducted)) }
            rows(tds, { it.id }) { x ->
                val s = TDS.state(x)!!
                Line(
                    x.title,
                    listOf(x.measure, dayMonth(x.date).takeIf { x.date != null }.orEmpty())
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    value = rs(x.amount),
                    tag = t(s.label),
                    tagTone = s.tone,
                    onClick = { edit.open(x) },
                )
            }
        }
    }
}

/**
 * Before the books are closed: everything that is still open, and the families' consent. Closing stops any further
 * change.
 */
@Composable
private fun Closing() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S115)
    val c = b.closing
    val p = papers()
    val sides = if (b.wedding.mode == Mode.BOTH) listOf(Side.GROOM, Side.BRIDE) else listOf(b.wedding.mode.defaultSide)
    val signed = p?.signOffs.orEmpty().filter { it.what == "ledger" }.map { it.who }
    val steps = c.steps + sides.map { it.name in signed }
    val open = steps.count { !it }
    val closed = b.wedding.status != WeddingStatus.ACTIVE
    var why by rememberSaveable { mutableStateOf(false) }
    val close =
        rememberAsk(t(R.string.close_the_ledger), t(R.string.close_note), t(R.string.close_books)) {
            m.send(onDone = { go(Scr.S400) }) { w, op -> m.ledger.close(w, op, false) }
        }
    val again =
        rememberAsk(t(R.string.open_the_books_again), t(R.string.open_again_note), t(R.string.open)) {
            m.send { w, op -> m.ledger.setStatus(w, op, WeddingStatus.ACTIVE) }
        }
    Page(
        Scr.S115,
        bottom = {
            if (closed) MainButton(t(R.string.open_the_books_again), again, icon = Sym.LockOpen, kind = Kind.OUTLINE)
            else {
                MainButton(t(R.string.open_final_settlement), { go(Scr.S400) }, kind = Kind.OUTLINE)
                MainButton(
                    t(R.string.close_books),
                    { if (c.isReady) close() else why = true },
                    icon = Sym.Lock,
                    kind = Kind.DARK,
                )
            }
        },
    ) {
        block {
            Figure(
                t(R.string.pre_closure_checklist),
                if (closed) t(R.string.closed) else "${steps.count { it } * 100 / steps.size}%",
                t(R.string.closing_note),
                tag = if (closed) null else if (open == 0) t(R.string.ready) else t(R.string.items_left, open),
                tagTone = if (open == 0) Tone.GOOD else Tone.WARN,
            )
        }
        block { m.Refusal() }
        block {
            @Composable
            fun step(name: Int, ok: Boolean, value: String, to: Scr) =
                Line(
                    t(name),
                    value = if (ok) null else value,
                    valueTone = Tone.WARN,
                    tag = if (ok) t(R.string.ready) else null,
                    tagTone = Tone.GOOD,
                    arrow = !ok,
                    onClick = { go(to) },
                )
            Rows(
                { step(R.string.vendor_dues_settled, c.due.isZero, t(R.string.due_amount, rs(c.due)), Scr.S101) },
                {
                    step(
                        R.string.security_deposits_refunded,
                        c.deposits.isZero,
                        t(R.string.held_amount, rs(c.deposits)),
                        Scr.S104,
                    )
                },
                { step(R.string.advances_matched, c.advances.isZero, rs(c.advances), Scr.S103) },
                { step(R.string.payments_verified, c.unverified == 0, c.unverified.toString(), Scr.S099) },
                { step(R.string.relatives_paid_back, c.membersDue.isZero, rs(c.membersDue), Scr.S098) },
                { step(R.string.refunds_arrived, c.refundsOpen.isZero, rs(c.refundsOpen), Scr.S111) },
                { step(R.string.totals_agree, c.sound, t(R.string.check), Scr.S099) },
            )
        }
        if (!closed) {
            block(gap = 8) { SectionTitle(t(R.string.consent)) }
            rows(sides, { it.name }) { s ->
                val ok = s.name in signed
                Line(
                    s.label(),
                    if (ok) t(R.string.signed_off) else t(R.string.not_signed_off),
                    plainSub = true,
                    tag = if (ok) t(R.string.ready) else null,
                    tagTone = Tone.GOOD,
                    trailing =
                        if (ok) null
                        else
                            ({
                                SmallButton(
                                    t(R.string.agree),
                                    { m.send { w, op -> m.ledger.signOff(w, op, "ledger", s.name) } },
                                )
                            }),
                )
            }
        }
    }
    if (why) {
        val f = rememberForm("why") { emptyMap() }
        Sheet(t(R.string.close_with_open_points), { why = false }) {
            Note(t(R.string.close_open_note, open), Sym.Warning, Tone.WARN)
            f.Text("reason", t(R.string.reason), lines = 2, last = true)
            f.OtherIssues("reason")
            MainButton(
                t(R.string.close_books),
                {
                    m.send(
                        f,
                        {
                            why = false
                            go(Scr.S400)
                        },
                    ) { w, op ->
                        m.ledger.close(w, op, true, f["reason"])
                    }
                },
                icon = Sym.Lock,
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
}
