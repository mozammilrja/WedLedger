package com.wedledger.feature.money

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.NewPayment
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Due
import com.wedledger.core.finance.Rules
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.time.LocalDate

internal fun Screens.payments() {
    screen(Scr.S092) { PaymentForm(it) }
    screen(Scr.S093) { PaymentDetail(it) }
    screen(Scr.S094) { EditPayment(it) }
    screen(Scr.S095) { FilterPayments() }
    screen(Scr.S101) { Schedule() }
    screen(Scr.S102) { Overdue() }
    screen(Scr.S103) { Advances() }
    screen(Scr.S105) { Cheques() }
    screen(Scr.S106) { Cards() }
    screen(Scr.S107) { Divide(it) }
    screen(Scr.S111) { Refunds() }
    screen(Scr.S112) { Holds(it) }
    screen(Scr.S114) { Acknowledged(it) }
}

fun Due.link() = milestone?.let { "m:${it.id}" } ?: "e:${expense!!.id}"

@Composable
internal fun Due.whenText(today: LocalDate): String =
    daysLeft(today).let { d ->
        when {
            d == null -> t(R.string.no_date)
            d < 0 -> t(R.string.overdue_by_days, -d)
            d == 0L -> t(R.string.due_today)
            else -> t(R.string.days_left, d)
        }
    }

@Composable
internal fun DueRow(d: Due, today: LocalDate, onClick: () -> Unit) {
    val left = d.daysLeft(today)
    Line(
        d.title,
        listOfNotNull(d.vendor?.name?.takeIf { it != d.title }, d.on?.let { t(R.string.due_on, dayMonth(it)) })
            .joinToString(" · "),
        value = rs(d.amount),
        tag = d.whenText(today),
        tagTone = if (left == null) Tone.SOFT else if (left < 0) Tone.BAD else if (left <= 3) Tone.WARN else Tone.SOFT,
        plainTag = true,
        onClick = onClick,
    )
}

/**
 * Recording a payment. [arg]: e: a bill, m: an instalment, v: a vendor or supplier, w: a worker. It says beforehand
 * which bills the money goes to and what stays as an advance, so nothing disappears into a total.
 */
@Composable
private fun PaymentForm(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S092)
    val k = kitchen()
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val id = arg?.drop(2)
    val bill = if (arg?.startsWith("e:") == true) b.expense(id) else null
    val plan = if (arg?.startsWith("m:") == true) b.milestone(id) else null
    val worker = if (arg?.startsWith("w:") == true) k?.workers?.find { it.id == id } else null
    val vendor = b.vendor(bill?.vendorId ?: plan?.vendorId ?: id?.takeIf { arg.startsWith("v:") })
    val open = bill?.let(b::due) ?: plan?.let { it.amount - b.paidOn(it) }
    val f =
        rememberForm(arg) {
            mapOf(
                "id" to newId(),
                "amount" to Form.text(open?.takeIf { it.isPositive }),
                "vendor" to (vendor?.id ?: ""),
                "payee" to (vendor?.name ?: worker?.name ?: bill?.title ?: plan?.title ?: ""),
                "method" to Method.UPI.name,
                "payer" to b.defaultPayer(),
                "ref" to "",
                "date" to b.today.toString(),
                "cheque" to "",
                "verified" to "1",
                "use" to "auto",
                "emi" to "",
                "note" to "",
            )
        }
    val who = b.vendor(f.or("vendor"))
    val amount = f.money("amount")
    val method = f.enum("method", Method.UPI)
    val pdc = method == Method.CHEQUE && f.date("cheque")?.let { it > b.today } == true
    val bills =
        if (bill != null) listOf(bill)
        else
            b.expenses
                .filter {
                    b.due(it).isPositive &&
                        ((who != null && it.vendorId == who.id) || (worker != null && it.workerId == worker.id))
                }
                .sortedWith(compareBy({ it.date }, { it.createdAt }))
    val split =
        if (amount == null || f["use"] == "none") emptyList()
        else Rules.oldestFirst(amount, bills.map { it.id to b.due(it) })
    val rest = amount?.minus(split.map { it.second }.total())
    fun send(double: Boolean = false) {
        val a = amount
        if (a == null) {
            f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
            return
        }
        val months = f.int("emi")
        m.send(
            f,
            { x ->
                shell.say(saved)
                go.instead(Scr.S093, x)
            },
        ) { w, op ->
            m.ledger.pay(
                w,
                op,
                NewPayment(
                    Payment(
                            f["id"],
                            w,
                            bill?.side ?: who?.side ?: worker?.side ?: b.wedding.mode.defaultSide,
                            a,
                            f.date("date") ?: b.today,
                            method,
                            f["payee"].trim().ifBlank { who?.name.orEmpty() },
                            vendorId = who?.id,
                            workerId = worker?.id,
                            milestoneId = plan?.id,
                            ceremonyId = bill?.ceremonyId ?: plan?.ceremonyId,
                            reference = f["ref"].trim(),
                            status =
                                if (pdc) PaymentStatus.AWAITING
                                else if (f.flag("verified")) PaymentStatus.CLEARED else PaymentStatus.UNVERIFIED,
                            chequeDate = f.date("cheque"),
                            emiMonths = months,
                            emiPaid = months?.let { 0 },
                            emiAmount =
                                months?.takeIf { it > 0 }?.let { com.wedledger.core.finance.LoanMath.emi(a, 0, it) },
                            note = f["note"].trim(),
                        )
                        .paidFrom(f["payer"]),
                    split,
                    double,
                ),
            )
        }
    }
    Page(
        Scr.S092,
        bottom = {
            if (f.issues.any { it.problem == Problem.DUPLICATE })
                MainButton(
                    t(R.string.save_anyway),
                    { send(true) },
                    icon = Sym.Warning,
                    kind = Kind.OUTLINE,
                    busy = m.busy,
                )
            MainButton(t(R.string.record_payment), { send() }, icon = Sym.CheckCircle, kind = Kind.DARK, busy = m.busy)
        },
    ) {
        block { ClosedNote() }
        block { f.Amount("amount", t(R.string.payment_amount), note = open?.let { t(R.string.open_amount, rs(it)) }) }
        block {
            Panel(gap = 12.dp) {
                if (bill == null && plan == null && worker == null)
                    f.Pick(
                        "vendor",
                        t(R.string.payee_vendor),
                        b.vendors
                            .filter { !it.archived }
                            .map {
                                Option(
                                    it.id,
                                    it.name,
                                    b.vendorLine(it.id)
                                        ?.billDue
                                        ?.takeIf { d -> d.isPositive }
                                        ?.let { d -> t(R.string.due_amount, rs(d)) },
                                )
                            },
                        none = t(R.string.someone_else),
                    ) { v ->
                        f["payee"] = b.vendor(v)?.name.orEmpty()
                    }
                if (who == null) f.Text("payee", t(R.string.payee_name))
                Beside(align = Alignment.Top) {
                    f.Pick(
                        "method",
                        t(R.string.rail),
                        Method.entries.map { Option(it.name, it.label()) },
                        Modifier.weight(1f),
                    )
                    f.Text(
                        "ref",
                        t(if (method == Method.CHEQUE) R.string.cheque_number else R.string.utr_ref),
                        Modifier.weight(1f),
                        hint = if (method == Method.CHEQUE) "409124" else t(R.string.optional),
                        caps = androidx.compose.ui.text.input.KeyboardCapitalization.Characters,
                    )
                }
                f.issue("reference")?.let { Note(it.sentence(), Sym.Warning, Tone.WARN) }
                Beside(align = Alignment.Top) {
                    f.Pick("payer", t(R.string.paid_from), payerOptions(b), Modifier.weight(1f))
                    f.Date("date", t(R.string.date), Modifier.weight(1f))
                }
                if (method == Method.CHEQUE) {
                    f.Date("cheque", t(R.string.date_on_cheque), optional = true)
                    if (pdc) Note(t(R.string.pdc_note), Sym.Schedule, Tone.INFO)
                }
                if (method == Method.CARD)
                    f.Pick(
                        "emi",
                        t(R.string.emi),
                        listOf(3, 6, 9, 12, 18, 24).map { Option(it.toString(), t(R.string.months_n, it)) },
                        none = t(R.string.paid_at_once),
                    )
                if (!pdc && method != Method.CASH)
                    f.Toggle("verified", t(R.string.seen_in_the_account), t(R.string.seen_note))
                f.Text("note", t(R.string.note), last = true)
            }
        }
        if (amount?.isPositive == true && (bills.isNotEmpty() || rest?.isPositive == true)) {
            block(gap = 8) { SectionTitle(t(R.string.where_it_goes)) }
            block {
                Rows(
                    *(split.map { (e, x) ->
                            @Composable {
                                val y = b.expense(e)!!
                                Line(
                                    y.title,
                                    t(R.string.due_after, rs(b.due(y) - x)),
                                    value = rs(x),
                                    valueTone = Tone.GOOD,
                                    plainSub = true,
                                )
                            }
                        } +
                            (if (rest?.isPositive == true)
                                listOf<@Composable () -> Unit> {
                                    Line(
                                        t(R.string.stays_as_advance),
                                        t(R.string.advance_note),
                                        value = rs(rest),
                                        valueTone = Tone.INFO,
                                        plainSub = true,
                                    )
                                }
                            else emptyList()) +
                            (if (bills.isNotEmpty() && bill == null)
                                listOf<@Composable () -> Unit> {
                                    SwitchLine(
                                        t(R.string.use_for_oldest_bills),
                                        f["use"] != "none",
                                        { f["use"] = if (it) "auto" else "none" },
                                    )
                                }
                            else emptyList()))
                        .toTypedArray()
                )
            }
        }
        block { f.OtherIssues("amount", "vendor", "payee", "method", "reference", "payer", "date", "cheque", "note") }
    }
}

@Composable
private fun PaymentDetail(id: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S093)
    val p =
        b.payment(id)
            ?: b.payments.firstOrNull()
            ?: return Page(Scr.S093) {
                block {
                    Empty(
                        Sym.Payments,
                        t(R.string.no_payments_yet),
                        t(R.string.no_payments_note),
                        t(R.string.record_payment),
                    ) {
                        go(Scr.S092)
                    }
                }
            }
    val on = b.expensesOf(p)
    val free = b.unallocated(p)
    val v = p.vendorId?.let(b::vendorLine)
    var use by rememberSaveable { mutableStateOf(false) }
    var back by rememberSaveable { mutableStateOf(false) }
    val docs = papers()?.of("payment", p.id).orEmpty()
    val a = LocalActions.current
    val attach = a.pickDocument("payment", p.id, DocKind.RECEIPT)
    val open = b.expenses.filter { b.due(it).isPositive && (p.vendorId == null || it.vendorId == p.vendorId) }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    Page(
        Scr.S093,
        bottom =
            if (p.status == PaymentStatus.REVERSED || p.funding == Funding.DEPOSIT) null
            else
                ({
                    MainButton(t(R.string.edit_payment), { go(Scr.S094, p.id) }, icon = Sym.Edit, kind = Kind.OUTLINE)
                }),
    ) {
        block {
            Panel {
                Beside(gap = 0.dp) {
                    Caps(t(if (p.status.counts) R.string.settled_payment else R.string.payment), Modifier.weight(1f))
                    Tag(
                        p.status.label(),
                        when (p.status) {
                            PaymentStatus.CLEARED -> Tone.GOOD
                            PaymentStatus.BOUNCED,
                            PaymentStatus.REVERSED -> Tone.BAD
                            else -> Tone.WARN
                        },
                    )
                }
                BigValue(rs(p.amount))
                Txt(p.payee.ifBlank { t(R.string.payment) }, Wl.type.title)
                Small(listOf(p.reference, day(p.date)).filter { it.isNotBlank() }.joinToString(" · "))
            }
        }
        if (p.status == PaymentStatus.UNVERIFIED)
            block {
                Note(
                    t(R.string.unverified_note),
                    Sym.Info,
                    Tone.WARN,
                    action = {
                        SmallButton(
                            t(R.string.seen),
                            {
                                m.send(onDone = { shell.say(saved) }) { w, op ->
                                    m.ledger.setPaymentStatus(w, op, p.id, PaymentStatus.CLEARED)
                                }
                            },
                        )
                    },
                )
            }
        block { m.Refusal() }
        block {
            Rows(
                {
                    Fact(
                        t(R.string.payment_rail),
                        listOfNotNull(
                                p.method.label(),
                                b.account(p.accountId)?.let { x ->
                                    x.name + x.last4.ifBlank { null }?.let { " *$it" }.orEmpty()
                                } ?: b.member(p.memberId)?.name,
                                t(R.string.from_deposit).takeIf { p.funding == Funding.DEPOSIT },
                            )
                            .joinToString(" · "),
                        mono = false,
                    )
                },
                b.milestone(p.milestoneId)?.let { x -> { Fact(t(R.string.milestone), x.title, mono = false) } },
                p.chequeDate?.let { d -> { Fact(t(R.string.date_on_cheque), day(d)) } },
                if (v != null)
                    ({ Fact(t(R.string.remaining_vendor_balance), rs(v.due), onClick = { go(Scr.S119, v.vendor.id) }) })
                else null,
                if (p.ackBy.isNotBlank()) ({ Fact(t(R.string.acknowledged_by), p.ackBy, mono = false) }) else null,
                if (p.note.isNotBlank()) ({ Fact(t(R.string.note), p.note, mono = false) }) else null,
            )
        }
        block(gap = 8) { SectionTitle(t(R.string.used_for)) }
        block {
            Rows(
                *(on.map { (e, x) ->
                        @Composable { Line(e.title, dayMonth(e.date), value = rs(x), onClick = { go(Scr.S082, e.id) }) }
                    } +
                        (if (free.isPositive)
                            listOf<@Composable () -> Unit> {
                                Line(
                                    t(R.string.advance_without_bill),
                                    t(R.string.advance_note),
                                    value = rs(free),
                                    valueTone = Tone.INFO,
                                    plainSub = true,
                                )
                            }
                        else emptyList()) +
                        (if (b.refunded(p).isPositive)
                            listOf<@Composable () -> Unit> {
                                Line(t(R.string.came_back), value = rs(b.refunded(p)), valueTone = Tone.GOOD)
                            }
                        else emptyList()))
                    .toTypedArray()
            )
        }
        if (docs.isNotEmpty()) rows(docs, { "d" + it.id }) { DocumentLine(it) { go(Scr.S279, it.id) } }
        block {
            Rows(
                if (free.isPositive && open.isNotEmpty())
                    ({
                        Line(
                            t(R.string.use_for_a_bill),
                            icon = Sym.Receipt,
                            iconTone = Tone.SOFT,
                            arrow = true,
                            onClick = { use = true },
                        )
                    })
                else null,
                if (free.isPositive)
                    ({
                        Line(
                            t(R.string.vendor_gives_it_back),
                            icon = Sym.Undo,
                            iconTone = Tone.SOFT,
                            arrow = true,
                            onClick = { back = true },
                        )
                    })
                else null,
                {
                    Line(
                        t(R.string.attach_receipt),
                        icon = Sym.AttachFile,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = attach,
                    )
                },
                {
                    Line(
                        t(R.string.vendor_acknowledgement),
                        icon = Sym.Verified,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S114, p.id) },
                    )
                },
            )
        }
    }
    if (use) {
        val f =
            rememberForm("use") {
                mapOf(
                    "bill" to (open.firstOrNull()?.id ?: ""),
                    "amount" to Form.text(open.firstOrNull()?.let { minOf(b.due(it), free) }),
                )
            }
        Sheet(t(R.string.use_for_a_bill), { use = false }) {
            f.Pick(
                "bill",
                t(R.string.bill),
                open.map { Option(it.id, it.title, t(R.string.due_amount, rs(b.due(it)))) },
            ) { x ->
                f["amount"] = Form.text(b.expense(x)?.let { minOf(b.due(it), free) })
            }
            f.MoneyBox("amount", t(R.string.amount))
            f.OtherIssues("bill", "amount")
            MainButton(
                t(R.string.save),
                {
                    f.money("amount")?.let { x ->
                        m.send(f, { use = false }) { w, op -> m.ledger.allocate(w, op, p.id, f["bill"], x) }
                    }
                },
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
    if (back) {
        val title = p.payee.ifBlank { t(R.string.refund) }
        val f = rememberForm("back") { mapOf("amount" to Form.text(free)) }
        Sheet(t(R.string.vendor_gives_it_back), { back = false }) {
            f.MoneyBox("amount", t(R.string.amount))
            f.Date("by", t(R.string.expected_by), optional = true)
            f.Text("note", t(R.string.note), last = true)
            f.OtherIssues("amount")
            MainButton(
                t(R.string.save),
                {
                    f.money("amount")?.let { x ->
                        m.send(
                            f,
                            {
                                back = false
                                go(Scr.S111)
                            },
                        ) { w, op ->
                            m.ledger.expectRefund(
                                w,
                                op,
                                Refund(newId(), w, p.side, title, x, p.id, expectedOn = f.date("by"), note = f["note"]),
                            )
                        }
                    }
                },
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
}

@Composable
private fun EditPayment(id: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S094)
    val p = b.payment(id) ?: b.payments.firstOrNull() ?: return PaymentDetail(id)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm(p.id) {
            mapOf(
                "amount" to Form.text(p.amount),
                "ref" to p.reference,
                "status" to p.status.name,
                "date" to p.date.toString(),
                "method" to p.method.name,
                "payer" to if (p.funding == Funding.MEMBER) "m:${p.memberId}" else "a:${p.accountId}",
                "reason" to "",
                "emi" to (p.emiPaid?.toString() ?: ""),
            )
        }
    val s = f.enum("status", p.status)
    Page(
        Scr.S094,
        bottom = {
            MainButton(
                t(R.string.save_changes),
                {
                    val a = f.money("amount")
                    if (a == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
                    else
                        m.send(
                            f,
                            {
                                shell.say(saved)
                                go.back()
                            },
                        ) { w, op ->
                            val n =
                                p.copy(
                                        amount = a,
                                        reference = f["ref"].trim(),
                                        date = f.date("date") ?: p.date,
                                        method = f.enum("method", p.method),
                                        emiPaid = f.int("emi"),
                                    )
                                    .let {
                                        if (p.funding == Funding.ACCOUNT) it.copy(accountId = f["payer"].drop(2))
                                        else it
                                    }
                            val r =
                                if (n != p && s != PaymentStatus.REVERSED)
                                    m.ledger.changePayment(w, op, n, f["reason"].trim())
                                else com.wedledger.core.common.Outcome.Done(p.id)
                            if (r is com.wedledger.core.common.Outcome.Done && s != p.status)
                                m.ledger.setPaymentStatus(w, "$op:s", p.id, s, f["reason"].trim())
                            else r
                        }
                },
                icon = Sym.Save,
                kind = Kind.DARK,
                busy = m.busy,
            )
        },
    ) {
        block { ClosedNote() }
        block {
            f.Amount(
                "amount",
                t(R.string.adjust_payment_entry),
                note = listOf(p.reference, p.payee).filter { it.isNotBlank() }.joinToString(" · "),
            )
        }
        block {
            Panel(gap = 12.dp) {
                f.Text("ref", t(R.string.utr_reference))
                f.Pick(
                    "status",
                    t(R.string.settlement_status),
                    PaymentStatus.entries.map { Option(it.name, it.label()) },
                )
                Beside(align = Alignment.Top) {
                    f.Pick(
                        "method",
                        t(R.string.rail),
                        Method.entries.map { Option(it.name, it.label()) },
                        Modifier.weight(1f),
                    )
                    f.Date("date", t(R.string.date), Modifier.weight(1f))
                }
                if (p.funding == Funding.ACCOUNT)
                    f.Pick("payer", t(R.string.paid_from), payerOptions(b).filter { it.id.startsWith("a:") })
                if (p.emiMonths != null) f.NumberBox("emi", t(R.string.instalments_paid_of, p.emiMonths!!))
                f.Text("reason", t(R.string.audit_note), hint = t(R.string.why_changed), last = true)
                if (!s.counts && p.status.counts) Note(t(R.string.status_opens_bills), Sym.Warning, Tone.WARN)
            }
        }
        block { f.OtherIssues("amount", "ref", "status", "method", "date", "payer", "reason") }
    }
}

@Composable
private fun FilterPayments() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S095)
    var way by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf("new") }
    val n = b.payments.count { way.isBlank() || it.method.name == way }
    Page(
        Scr.S095,
        bottom = {
            MainButton(t(R.string.apply_filters_n, n), { go.instead(Scr.S091, "f:$way:$order") }, kind = Kind.DARK)
        },
    ) {
        block {
            Panel {
                Caps(t(R.string.payment_rail))
                Chips {
                    Chip(t(R.string.all_rails), way.isBlank(), { way = "" })
                    Method.entries
                        .filter { x ->
                            b.payments.any { it.method == x } || x in listOf(Method.UPI, Method.BANK, Method.CASH)
                        }
                        .forEach { x -> Chip(x.label(), way == x.name, { way = x.name }) }
                }
            }
        }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caps(t(R.string.sort_order))
                Rows(
                    { ChoiceLine(t(R.string.newest_first), order == "new", { order = "new" }) },
                    { ChoiceLine(t(R.string.highest_amount_first), order == "high", { order = "high" }) },
                    { ChoiceLine(t(R.string.pending_verification_first), order == "open", { order = "open" }) },
                )
            }
        }
    }
}

@Composable
private fun Schedule() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S101)
    val soon = b.dueWithin(30)
    val late = b.overdue
    val rest = b.dues - soon.toSet() - late.toSet()
    val next = soon.firstOrNull()?.daysLeft(b.today)
    val on = prefs().remindDues
    Page(
        Scr.S101,
        bottom = { MainButton(t(R.string.schedule_a_payment), { go(Scr.S084) }, icon = Sym.Add, kind = Kind.OUTLINE) },
    ) {
        block {
            Figure(
                t(R.string.upcoming_dues_30_days),
                rs(soon.sumMoney { it.amount }),
                listOfNotNull(
                        next?.let { if (it == 0L) t(R.string.next_due_today) else t(R.string.next_due_in, it) },
                        t(if (on) R.string.reminders_on else R.string.reminders_off),
                    )
                    .joinToString(" · "),
                tag = t(R.string.n_due, soon.size),
                tagTone = if (soon.isEmpty()) Tone.GOOD else Tone.WARN,
            )
        }
        if (late.isNotEmpty())
            block {
                Note(
                    t(R.string.overdue_total, late.size, rs(late.sumMoney { it.amount })),
                    Sym.Warning,
                    Tone.BAD,
                    action = { SmallButton(t(R.string.open), { go(Scr.S102) }) },
                )
            }
        if (soon.isEmpty() && rest.isEmpty())
            block { Empty(Sym.CheckCircle, t(R.string.nothing_due), t(R.string.nothing_due_note), actionIcon = null) }
        rows(soon, { it.link() }) { d -> DueRow(d, b.today) { go(Scr.S092, d.link()) } }
        if (rest.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.later_or_without_date)) }
            rows(rest, { it.link() }) { d -> DueRow(d, b.today) { go(Scr.S092, d.link()) } }
        }
    }
}

@Composable
private fun Overdue() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S102)
    val l = b.overdue
    Page(Scr.S102) {
        block {
            Figure(
                t(R.string.overdue_payables),
                rs(l.sumMoney { it.amount }),
                t(if (l.isEmpty()) R.string.nothing_overdue else R.string.past_settlement_date, l.size),
                tag = t(if (l.isEmpty()) R.string.all_good else R.string.action_needed),
                tagTone = if (l.isEmpty()) Tone.GOOD else Tone.ACCENT,
                tone = if (l.isEmpty()) Tone.PLAIN else Tone.ACCENT,
            )
        }
        rows(l, { it.link() }) { d ->
            Line(
                d.title,
                listOfNotNull(d.whenText(b.today), dayMonth(d.on)).joinToString(" · "),
                trailing = {
                    SmallButton(t(R.string.pay_amount, rs(d.amount)), { go(Scr.S092, d.link()) }, kind = Kind.DARK)
                },
            )
        }
    }
}

@Composable
private fun Advances() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S103)
    val l = b.advances
    Page(Scr.S103, bottom = { MainButton(t(R.string.record_an_advance), { go(Scr.S092) }, icon = Sym.Add) }) {
        block { Figure(t(R.string.advances_without_bill_), rs(b.advanceTotal), t(R.string.advances_note)) }
        if (l.isEmpty())
            block {
                Empty(Sym.Savings, t(R.string.no_open_advances), t(R.string.no_open_advances_note), actionIcon = null)
            }
        else
            rows(l, { it.first.id }) { (p, x) ->
                val value = p.vendorId?.let(b::vendorLine)?.value
                Line(
                    p.payee.ifBlank { t(R.string.advance) },
                    listOfNotNull(
                            dayMonth(p.date),
                            value
                                ?.takeIf { it.isPositive }
                                ?.let { t(R.string.percent_of_contract, share(x.basisPointsOf(it))) },
                        )
                        .joinToString(" · "),
                    value = rs(x),
                    valueTone = Tone.INFO,
                    onClick = { go(Scr.S093, p.id) },
                )
            }
    }
}

@Composable
private fun Cheques() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S105)
    val l = b.payments.filter { it.method == Method.CHEQUE || it.method == Method.DRAFT }
    val ok = l.count { it.status == PaymentStatus.CLEARED }
    val wait = l.filter { it.status == PaymentStatus.AWAITING }
    Page(Scr.S105, bottom = { MainButton(t(R.string.add_a_cheque), { go(Scr.S092) }, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.issued_cheques_and_drafts),
                rs(
                    l.filter { it.status != PaymentStatus.REVERSED && it.status != PaymentStatus.BOUNCED }
                        .sumMoney { it.amount }
                ),
                t(R.string.cheques_note, ok, wait.size),
            )
        }
        block { m.Refusal() }
        if (l.isEmpty())
            block { Empty(Sym.Receipt, t(R.string.no_cheques), t(R.string.no_cheques_note), actionIcon = null) }
        else
            rows(l, { it.id }) { p ->
                Line(
                    listOf(
                            if (p.status == PaymentStatus.AWAITING) "PDC"
                            else if (p.method == Method.DRAFT) "DD" else "CHQ",
                            "#${p.reference}",
                            "· ${p.payee}",
                        )
                        .joinToString(" "),
                    listOfNotNull(p.status.label(), dayMonth(p.chequeDate ?: p.date), b.account(p.accountId)?.name)
                        .joinToString(" · "),
                    value = rs(p.amount),
                    onClick = { go(Scr.S093, p.id) },
                    trailing =
                        if (p.status == PaymentStatus.AWAITING)
                            ({
                                SmallButton(
                                    t(R.string.mark_cleared),
                                    {
                                        m.send { w, op ->
                                            m.ledger.setPaymentStatus(w, op, p.id, PaymentStatus.CLEARED)
                                        }
                                    },
                                )
                            })
                        else null,
                )
            }
    }
}

@Composable
private fun Cards() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S106)
    val l = b.counted.filter { it.method == Method.CARD }
    val emi = l.filter { (it.emiMonths ?: 0) > (it.emiPaid ?: 0) }
    Page(
        Scr.S106,
        bottom = {
            MainButton(t(R.string.emi_calculator), { go(Scr.S254) }, icon = Sym.Calculate, kind = Kind.OUTLINE)
        },
    ) {
        block {
            Figure(
                t(R.string.card_and_emi_spend),
                rs(l.sumMoney { it.amount }),
                t(R.string.emi_note, emi.size, rs(emi.sumMoney { it.emiAmount ?: Money.ZERO })),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.CreditCard,
                    t(R.string.no_card_payments),
                    t(R.string.no_card_payments_note),
                    actionIcon = null,
                )
            }
        else
            rows(l, { it.id }) { p ->
                Line(
                    p.payee,
                    p.emiMonths?.let { n ->
                        t(R.string.emi_of, p.emiPaid ?: 0, n) + " · " + t(R.string.per_month, rs(p.emiAmount))
                    } ?: (t(R.string.paid_at_once) + " · " + dayMonth(p.date)),
                    value = rs(p.amount),
                    onClick = { go(Scr.S094, p.id) },
                )
            }
        block { Note(t(R.string.card_note)) }
    }
}

/** Dividing one bill between the families: by guests, in percent or in rupees. The parts have to add up exactly. */
@Composable
private fun Divide(id: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S107)
    val shared = b.expenses.filter { it.side == Side.SHARED }
    var pick by rememberSaveable {
        mutableStateOf(id ?: shared.firstOrNull { b.splits(it).isEmpty() }?.id ?: shared.firstOrNull()?.id.orEmpty())
    }
    val e = b.expense(pick)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    if (e == null)
        return Page(Scr.S107) {
            block {
                Empty(Sym.Balance, t(R.string.nothing_to_divide), t(R.string.nothing_to_divide_note), actionIcon = null)
            }
        }
    val g = guests()
    val f =
        rememberForm(e.id) {
            val s = b.splits(e)
            mapOf(
                "g" to Form.text(s.find { it.side == Side.GROOM }?.amount),
                "b" to Form.text(s.find { it.side == Side.BRIDE }?.amount),
            )
        }
    val x = f.money("g") ?: Money.ZERO
    val y = f.money("b") ?: Money.ZERO
    fun set(p: Long, q: Long) {
        if (p + q <= 0) return
        val (u, v) = e.amount.split(listOf(p, q))
        f["g"] = Form.text(u)
        f["b"] = Form.text(v)
    }
    fun paidBy(s: Side) = b.paymentsFor(e).filter { it.first.side == s }.sumMoney { it.second }
    val side = { s: Side -> g?.households?.filter { it.side == s }?.sumOf { it.seats } ?: 0 }
    val owes = b.families
    Page(
        Scr.S107,
        bottom = {
            MainButton(
                t(R.string.save_division),
                {
                    if (x + y != e.amount)
                        f.issues = listOf(Issue(Problem.SPLIT_MISMATCH, "split", rs(e.amount - x - y, true)))
                    else
                        m.send(
                            f,
                            {
                                shell.say(saved)
                                go.back()
                            },
                        ) { w, op ->
                            m.ledger.split(w, op, e.id, mapOf(Side.GROOM to x, Side.BRIDE to y))
                        }
                },
                kind = Kind.DARK,
                busy = m.busy,
            )
        },
    ) {
        block {
            Figure(
                t(R.string.joint_invoice_total),
                rs(e.amount),
                e.title,
                tag = if (x + y == e.amount) t(R.string.adds_up) else t(R.string.open_part, rs(e.amount - x - y)),
                tagTone = if (x + y == e.amount) Tone.GOOD else Tone.WARN,
            )
        }
        if (id == null && shared.size > 1)
            block {
                val pf = rememberForm("which") { mapOf("e" to pick) }
                pf.Pick("e", t(R.string.which_bill), shared.map { Option(it.id, it.title, rs(b.net(it))) }) {
                    pick = it
                }
            }
        block {
            Chips {
                val n = side(Side.GROOM)
                val k = side(Side.BRIDE)
                if (n + k > 0)
                    Chip(t(R.string.by_guests, n, k), false, { set(n.toLong(), k.toLong()) }, icon = Sym.Group)
                for (p in listOf(60L to 40L, 40L to 60L, 50L to 50L, 100L to 0L, 0L to 100L)) Chip(
                    "${p.first} : ${p.second}",
                    false,
                    { set(p.first, p.second) },
                )
            }
        }
        block {
            Panel(gap = 12.dp) {
                f.MoneyBox("g", Side.GROOM.label() + (x.basisPointsOf(e.amount)?.let { " · " + pct(it) } ?: ""))
                if (paidBy(Side.GROOM).isPositive) Small(t(R.string.paid_amount, rs(paidBy(Side.GROOM))))
                f.MoneyBox(
                    "b",
                    Side.BRIDE.label() + (y.basisPointsOf(e.amount)?.let { " · " + pct(it) } ?: ""),
                    last = true,
                )
                if (paidBy(Side.BRIDE).isPositive) Small(t(R.string.paid_amount, rs(paidBy(Side.BRIDE))))
            }
        }
        block { f.OtherIssues() }
        block { Note(t(R.string.divide_note)) }
        if (!owes.groomOwesBride.isZero)
            block {
                Line(
                    t(R.string.net_settlement_balance),
                    t(if (owes.groomOwesBride.isPositive) R.string.groom_owes_bride else R.string.bride_owes_groom),
                    value = rs(if (owes.groomOwesBride.isNegative) -owes.groomOwesBride else owes.groomOwesBride),
                    plainSub = true,
                    arrow = true,
                    onClick = { go(Scr.S235) },
                )
            }
    }
}

@Composable
private fun Refunds() {
    val m = model()
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S111)
    val l = b.refunds.filter { it.status != RefundStatus.CANCELLED }.sortedBy { it.status }
    val got = l.filter { it.status == RefundStatus.RECEIVED }.sumMoney { it.amount }
    val wait = l.filter { it.status == RefundStatus.EXPECTED }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Page(Scr.S111) {
        block {
            Figure(
                t(R.string.expected_refunds),
                rs(got + wait.sumMoney { it.amount }),
                t(R.string.refunds_note, rs(got), rs(wait.sumMoney { it.amount })),
            )
        }
        if (l.isEmpty())
            block { Empty(Sym.Undo, t(R.string.no_refunds), t(R.string.no_refunds_note), actionIcon = null) }
        else
            rows(l, { it.id }) { r ->
                val done = r.status == RefundStatus.RECEIVED
                Line(
                    r.title,
                    if (done) t(R.string.credited_on, dayMonth(r.receivedOn))
                    else r.expectedOn?.let { t(R.string.expected_on, dayMonth(it)) } ?: t(R.string.waiting),
                    value = rs(r.amount, done),
                    valueTone = if (done) Tone.GOOD else Tone.WARN,
                    onClick = { if (done) go(Scr.S093, r.paymentId) else open = r.id },
                )
            }
    }
    open?.let { id ->
        val r = b.refunds.find { it.id == id } ?: return@let
        val f =
            rememberForm(id) {
                mapOf(
                    "amount" to Form.text(r.amount),
                    "date" to b.today.toString(),
                    "account" to b.defaultPayer().drop(2),
                    "method" to Method.BANK.name,
                )
            }
        Sheet(t(R.string.refund_received), { open = null }) {
            f.MoneyBox("amount", t(R.string.amount))
            f.Pick(
                "account",
                t(R.string.into_account),
                b.accounts.filter { !it.archived }.map { Option(it.id, it.name) },
            )
            Beside(align = Alignment.Top) {
                f.Pick(
                    "method",
                    t(R.string.rail),
                    Method.entries.map { Option(it.name, it.label()) },
                    Modifier.weight(1f),
                )
                f.Date("date", t(R.string.date), Modifier.weight(1f))
            }
            f.Text("ref", t(R.string.reference), last = true)
            f.OtherIssues("amount", "account")
            MainButton(
                t(R.string.money_has_arrived),
                {
                    f.money("amount")?.let { x ->
                        m.send(f, { open = null }) { w, op ->
                            m.ledger.receiveRefund(
                                w,
                                op,
                                id,
                                x,
                                f.date("date") ?: b.today,
                                f["account"],
                                f.enum("method", Method.BANK),
                                f["ref"].trim(),
                            )
                        }
                    }
                },
                icon = Sym.Check,
                kind = Kind.DARK,
                busy = m.busy,
            )
            val why = t(R.string.wont_come)
            LinkText(
                why,
                { m.send(null, { open = null }) { w, op -> m.ledger.dropRefund(w, op, id, why) } },
                tone = Tone.SOFT,
            )
        }
    }
}

/** Money held back until something is put right. [id] opens the form for one bill. */
@Composable
private fun Holds(id: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S112)
    val l = b.expenses.filter { it.held.isPositive }
    var open by rememberSaveable { mutableStateOf(id?.takeIf { x -> b.expense(x)?.held?.isZero == true }) }
    var choose by rememberSaveable { mutableStateOf(false) }
    Page(Scr.S112, bottom = { MainButton(t(R.string.hold_a_payment), { choose = true }, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.amount_on_hold),
                rs(l.sumMoney { it.held }),
                t(R.string.holds_note),
                tag = t(R.string.open_holds_n, l.size),
                tagTone = if (l.isEmpty()) Tone.GOOD else Tone.WARN,
            )
        }
        block { m.Refusal() }
        if (l.isEmpty()) block { Empty(Sym.Gavel, t(R.string.no_holds), t(R.string.no_holds_note), actionIcon = null) }
        else
            cards(l, { it.id }) { e ->
                Panel {
                    Row {
                        Txt(e.title, Wl.type.labelL, modifier = Modifier.weight(1f))
                        Txt(rs(e.held), Wl.type.mono)
                    }
                    Txt(e.holdReason, Wl.type.body, Wl.color.soft)
                    Chips {
                        SmallButton(t(R.string.review_linked_invoice), { go(Scr.S082, e.id) })
                        SmallButton(
                            t(R.string.release),
                            { m.send { w, op -> m.ledger.hold(w, op, e.id, Money.ZERO, "") } },
                            kind = Kind.OUTLINE,
                        )
                    }
                }
            }
    }
    if (choose)
        ChooseSheet(
            t(R.string.which_bill),
            b.expenses
                .filter { b.due(it).isPositive }
                .map { Option(it.id, it.title, t(R.string.due_amount, rs(b.due(it)))) },
            null,
            { choose = false },
        ) {
            choose = false
            open = it
        }
    open?.let { x ->
        b.expense(x)?.let { e ->
            val f = rememberForm("h$x") { mapOf("amount" to Form.text(b.due(e))) }
            Sheet(t(R.string.hold_a_payment), { open = null }) {
                Txt(e.title, Wl.type.labelL)
                f.MoneyBox("amount", t(R.string.amount_held_back))
                f.Text("reason", t(R.string.reason), lines = 2, last = true)
                f.OtherIssues("amount", "reason")
                MainButton(
                    t(R.string.hold),
                    {
                        f.money("amount")?.let { a ->
                            m.send(f, { open = null }) { w, op -> m.ledger.hold(w, op, e.id, a, f["reason"]) }
                        }
                    },
                    kind = Kind.DARK,
                    busy = m.busy,
                )
            }
        }
    }
}

@Composable
private fun Acknowledged(id: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S114)
    val a = LocalActions.current
    val p = b.payment(id) ?: b.counted.firstOrNull()
    if (p == null)
        return Page(Scr.S114) {
            block { Empty(Sym.Verified, t(R.string.no_payments_yet), t(R.string.no_payments_note), actionIcon = null) }
        }
    val v = b.vendorLine(p.vendorId)
    val signed = p.ackBy.isNotBlank()
    val f = rememberForm(p.id) { mapOf("by" to (v?.vendor?.contact ?: ""), "on" to b.today.toString()) }
    val text = t(R.string.ack_text, rs(p.amount), day(p.date), b.wedding.title, p.reference.ifBlank { "—" })
    Page(
        Scr.S114,
        bottom = {
            if (signed) MainButton(t(R.string.share_receipt), { a.share(text) }, icon = Sym.Share, kind = Kind.OUTLINE)
            else
                MainButton(
                    t(R.string.mark_as_acknowledged),
                    {
                        m.send(f) { w, op ->
                            m.ledger.acknowledge(w, op, p.id, f["by"].trim(), f.date("on") ?: b.today)
                        }
                    },
                    icon = Sym.Verified,
                    busy = m.busy,
                )
        },
    ) {
        block {
            Panel {
                Icon(Sym.Verified, 28.dp, if (signed) Wl.color.good else Wl.color.outline)
                Caps(t(if (signed) R.string.signed_vendor_receipt else R.string.not_acknowledged_yet))
                BigValue(rs(p.amount))
                Txt(
                    if (signed) t(R.string.acknowledged_on, p.ackBy, day(p.ackOn)) else p.payee,
                    Wl.type.body,
                    Wl.color.soft,
                )
            }
        }
        block {
            Rows(
                { Fact(t(R.string.receipt_id), "ACK-${p.id.filter(Char::isLetterOrDigit).take(8).uppercase()}") },
                { Fact(t(R.string.authorized_signatory), p.ackBy.ifBlank { null }, mono = false) },
                { Fact(t(R.string.balance_carried_forward), rs(v?.due)) },
            )
        }
        if (!signed) {
            block {
                Panel(gap = 12.dp) {
                    f.Text("by", t(R.string.authorized_signatory))
                    f.Date("on", t(R.string.date))
                    f.OtherIssues("by")
                }
            }
            block {
                MainButton(
                    t(R.string.ask_vendor_to_confirm),
                    {
                        if (v != null && v.vendor.phone.isNotBlank()) a.whatsApp(v.vendor.phone, text)
                        else a.share(text)
                    },
                    icon = Sym.Send,
                    kind = Kind.OUTLINE,
                )
            }
        }
        val others = b.counted.filter { it.ackBy.isNotBlank() && it.id != p.id }
        if (others.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.vendor_acknowledgements)) }
            rows(others, { it.id }) { x ->
                Line(
                    x.payee,
                    x.ackBy + " · " + dayMonth(x.ackOn),
                    value = rs(x.amount),
                    onClick = { go(Scr.S114, x.id) },
                )
            }
        }
    }
}
