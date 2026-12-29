package com.wedledger.feature.money

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.NewExpense
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

fun Screens.money() {
    budget()
    payments()
    accounts()
    screen(Scr.S081) { ExpenseForm(Scr.S081, it) }
    screen(Scr.S082) { ExpenseDetail(it) }
    screen(Scr.S083) { ExpenseForm(Scr.S083, it?.let { x -> "e:$x" }) }
    screen(Scr.S084) { Scheduled() }
    screen(Scr.S085) { Find(it) }
    screen(Scr.S086) { Tags() }
    screen(Scr.S089) { CsvPreview() }
    screen(Scr.S091) { LedgerList(it) }
}

/**
 * Adding and changing an expense. [arg] says what is already known: c: a category, y: a ceremony, v: a vendor, k: a
 * contract, e: the expense to change. A second bill with the same number, a locked category and a cap that would be
 * exceeded are said before saving, not after.
 */
@Composable
private fun ExpenseForm(scr: Scr, arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(scr)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val old = arg?.takeIf { it.startsWith("e:") }?.let { b.expense(it.drop(2)) }
    fun known(k: String) = arg?.takeIf { it.startsWith("$k:") }?.drop(2).orEmpty()
    val deal = b.contract(known("k"))
    val f =
        rememberForm(arg) {
            mapOf(
                "id" to (old?.id ?: newId()),
                "amount" to Form.text(old?.amount ?: deal?.let(b::unbilled)?.takeIf { it.isPositive }),
                "title" to (old?.title ?: deal?.title ?: ""),
                "category" to (old?.categoryId ?: deal?.categoryId ?: known("c")),
                "ceremony" to (old?.ceremonyId ?: deal?.ceremonyId ?: known("y")),
                "vendor" to (old?.vendorId ?: deal?.vendorId ?: known("v")),
                "date" to (old?.date ?: b.today).toString(),
                "side" to (old?.side ?: b.wedding.mode.defaultSide).name,
                "invoice" to (old?.invoiceNo ?: ""),
                "tax" to (old?.taxBp?.let { (it / 100).toString() } ?: ""),
                "due" to (old?.dueOn?.toString() ?: ""),
                "tags" to (old?.tags ?: ""),
                "note" to (old?.note ?: ""),
                "pay" to if (old == null) "1" else "0",
                "payer" to b.defaultPayer(),
                "method" to Method.UPI.name,
                "paid" to "",
                "ref" to "",
                "reason" to "",
            )
        }
    var more by rememberSaveable { mutableStateOf(old != null) }
    val amount = f.money("amount")
    val cat = b.categoryLine(b.rootOf(f["category"])?.id)
    val after =
        cat?.cap?.let { c ->
            amount?.let {
                cat.sum.actual + it -
                    (old?.takeIf { o -> b.rootOf(o.categoryId)?.id == cat.category.id }?.let(b::net) ?: Money.ZERO) -
                    c
            }
        }
    val pays = f.flag("pay") && old == null
    fun send(double: Boolean = false, locked: Boolean = false) {
        val a = amount
        if (a == null) {
            f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
            return
        }
        if (f["category"].isBlank()) {
            f.issues = listOf(Issue(Problem.REQUIRED, "category"))
            return
        }
        val paid = if (f["paid"].isBlank()) a else f.money("paid")
        if (pays && paid == null) {
            f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "payment"))
            return
        }
        val bp = f.bp("tax")
        m.send(
            f,
            { id ->
                shell.say(saved)
                if (old == null) go.instead(Scr.S082, id) else go.back()
            },
        ) { w, op ->
            val e =
                (old ?: Expense(f["id"], w, b.wedding.mode.defaultSide, "", a, b.today, "")).copy(
                    side = f.enum("side", b.wedding.mode.defaultSide),
                    title = f["title"].ifBlank { b.vendor(f.or("vendor"))?.name.orEmpty() },
                    amount = a,
                    date = f.date("date") ?: b.today,
                    categoryId = f["category"],
                    ceremonyId = f.or("ceremony"),
                    vendorId = f.or("vendor"),
                    contractId = old?.contractId ?: deal?.id,
                    invoiceNo = f["invoice"].trim(),
                    billed = f["invoice"].isNotBlank() || old?.billed == true,
                    taxBp = bp,
                    tax = bp?.let { a.taxInside(it) },
                    dueOn = f.date("due"),
                    tags = f["tags"].trim(),
                    note = f["note"].trim(),
                )
            if (old != null) m.ledger.changeExpense(w, op, e, reason = f["reason"].trim())
            else
                m.ledger.addExpense(
                    w,
                    op,
                    NewExpense(
                        e,
                        payNow =
                            if (pays)
                                Payment(
                                        newId(),
                                        w,
                                        e.side,
                                        paid!!,
                                        e.date,
                                        f.enum("method", Method.UPI),
                                        "",
                                        reference = f["ref"].trim(),
                                    )
                                    .paidFrom(f["payer"])
                            else null,
                        evenIfDouble = double,
                        evenIfLocked = locked,
                    ),
                )
        }
    }
    Page(
        scr,
        bottom = {
            val stop = f.issues.firstOrNull { it.problem == Problem.DUPLICATE || it.problem == Problem.CATEGORY_LOCKED }
            if (stop != null)
                MainButton(
                    t(R.string.save_anyway),
                    { send(stop.problem == Problem.DUPLICATE, true) },
                    icon = Sym.Warning,
                    kind = Kind.OUTLINE,
                    busy = m.busy,
                )
            if (old == null)
                ButtonPair(
                    { MainButton(t(R.string.scan_bill), { go(Scr.S302) }, it, Sym.QrCodeScanner, Kind.OUTLINE) },
                    { MainButton(t(R.string.save_expense), { send() }, it, Sym.Check, Kind.DARK, busy = m.busy) },
                )
            else {
                val gone =
                    rememberAsk(
                        t(R.string.take_back_expense),
                        t(R.string.take_back_note),
                        t(R.string.take_back),
                        true,
                    ) {
                        if (f["reason"].isBlank()) {
                            f.issues = listOf(Issue(Problem.REQUIRED, "reason"))
                        } else
                            m.send(
                                f,
                                {
                                    shell.say(saved)
                                    go.instead(Scr.S091)
                                },
                            ) { w, op ->
                                m.ledger.reverseExpense(w, "$op:back", old.id, f["reason"])
                            }
                    }
                ButtonPair(
                    { MainButton(t(R.string.delete), gone, it, Sym.Delete, Kind.DANGER) },
                    { MainButton(t(R.string.update), { send() }, it, Sym.Save, Kind.DARK, busy = m.busy) },
                )
            }
        },
    ) {
        block { ClosedNote() }
        block {
            f.Amount(
                "amount",
                t(if (old == null) R.string.expense_amount else R.string.modify_amount),
                if (old == null) listOf(5_000, 25_000, 50_000) else emptyList(),
                old?.let { t(R.string.original_amount, rs(it.amount)) },
            )
        }
        if (after?.isPositive == true)
            block { Note(t(R.string.would_exceed, cat!!.category.label(), rs(after)), Sym.Warning, Tone.WARN) }
        block {
            Panel(gap = 12.dp) {
                f.Text(
                    "title",
                    t(R.string.description),
                    hint = b.vendor(f.or("vendor"))?.name ?: t(R.string.what_was_it_for),
                )
                Beside(align = Alignment.Top) {
                    f.Pick("category", t(R.string.category), categoryOptions(b), Modifier.weight(1f))
                    f.Pick(
                        "ceremony",
                        t(R.string.ceremony),
                        b.ceremonies.map { Option(it.id, it.label()) },
                        Modifier.weight(1f),
                        none = t(R.string.whole_wedding),
                    )
                }
                f.Pick(
                    "vendor",
                    t(R.string.vendor),
                    b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                    none = t(R.string.none),
                    addText = t(R.string.add_vendor),
                    onAdd = { go(Scr.S118) },
                )
                if (b.wedding.mode == Mode.BOTH)
                    f.Pick(
                        "side",
                        t(R.string.whose_expense),
                        listOf(Side.SHARED, Side.GROOM, Side.BRIDE).map { Option(it.name, it.label()) },
                    )
                if (old == null) {
                    SwitchLine(t(R.string.paid_now), f.flag("pay"), { f["pay"] = it }, t(R.string.paid_now_note))
                    if (pays) {
                        Beside(align = Alignment.Top) {
                            f.Pick(
                                "method",
                                t(R.string.payment_mode),
                                Method.entries.map { Option(it.name, it.label()) },
                                Modifier.weight(1f),
                            )
                            f.Pick("payer", t(R.string.paid_by), payerOptions(b), Modifier.weight(1f))
                        }
                        Beside(align = Alignment.Top) {
                            f.MoneyBox(
                                "paid",
                                t(R.string.of_which_paid),
                                Modifier.weight(1f),
                                hint = amount?.let { Format.group(it.paise / 100) } ?: "0",
                            )
                            f.Text("ref", t(R.string.reference), Modifier.weight(1f), hint = "UTR")
                        }
                        (f.issue("payment") ?: f.issue("reference") ?: f.issue("account"))?.let {
                            Note(it.sentence(), Sym.Error, Tone.BAD)
                        }
                    }
                }
                if (old != null) f.Text("reason", t(R.string.audit_note), hint = t(R.string.why_changed))
            }
        }
        block {
            if (!more) LinkText(t(R.string.more_details), { more = true })
            else
                Panel(gap = 12.dp) {
                    f.Date("date", t(R.string.date))
                    Beside(align = Alignment.Top) {
                        f.Text("invoice", t(R.string.invoice_number), Modifier.weight(1f))
                        f.Pick(
                            "tax",
                            t(R.string.gst_included),
                            listOf("0", "3", "5", "12", "18", "28").map { Option(it, "$it%") },
                            Modifier.weight(1f),
                            none = t(R.string.not_known),
                        )
                    }
                    f.Date("due", t(R.string.due_date), optional = true)
                    f.Text(
                        "tags",
                        t(R.string.tags),
                        hint = "#gst #shared",
                        caps = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                    )
                    f.Text("note", t(R.string.note), lines = 2, last = true)
                    amount?.let { a ->
                        f.bp("tax")
                            ?.takeIf { it > 0 }
                            ?.let { Txt(t(R.string.contains_tax, rs(a.taxInside(it))), Wl.type.label, Wl.color.soft) }
                    }
                }
        }
        block {
            f.OtherIssues(
                "amount",
                "title",
                "category",
                "ceremony",
                "vendor",
                "side",
                "method",
                "payer",
                "payment",
                "reference",
                "account",
                "reason",
                "invoice",
                "tax",
                "due",
            )
        }
    }
}

@Composable
private fun ExpenseDetail(id: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S082)
    val e =
        b.expense(id)
            ?: b.expenses.firstOrNull()
            ?: return Page(Scr.S082) {
                block {
                    Empty(
                        Sym.ReceiptLong,
                        t(R.string.no_expenses_yet),
                        t(R.string.no_expenses_note),
                        t(R.string.add_expense),
                    ) {
                        go(Scr.S081)
                    }
                }
            }
    val due = b.due(e)
    val pays = b.paymentsFor(e)
    val credits = b.credits(e)
    val docs = papers()?.of("expense", e.id).orEmpty() + listOfNotNull(papers()?.document(e.documentId))
    val a = LocalActions.current
    val attach =
        a.pickDocument("expense", e.id, DocKind.BILL) { d ->
            m.send { w, op -> m.ledger.changeExpense(w, op, e.copy(documentId = d)) }
        }
    val live = e.status == EntryStatus.ACTIVE
    var less by rememberSaveable { mutableStateOf(false) }
    val parts = b.splits(e)
    val history = papers()?.history.orEmpty().filter { it.recordId == e.id }
    Page(
        Scr.S082,
        bottom =
            if (!live) null
            else
                ({
                    ButtonPair(
                        { MainButton(t(R.string.edit), { go(Scr.S083, e.id) }, it, Sym.Edit, Kind.OUTLINE) },
                        {
                            MainButton(
                                if (due.isPositive) t(R.string.pay_amount, rs(due)) else t(R.string.add_payment),
                                { go(Scr.S092, "e:${e.id}") },
                                it,
                                Sym.Payments,
                                Kind.DARK,
                                due.isPositive,
                            )
                        },
                    )
                }),
    ) {
        block {
            Panel {
                Beside(gap = 0.dp) {
                    Caps(t(R.string.recorded_expense), Modifier.weight(1f))
                    if (!live) Tag(t(R.string.reversed), Tone.BAD)
                    else if (e.billed) Tag(t(R.string.verified_bill), Tone.GOOD)
                    else Tag(t(R.string.without_bill), Tone.WARN)
                }
                BigValue(rs(b.net(e)))
                if (credits.isNotEmpty())
                    Txt(t(R.string.billed_less, rs(e.amount), rs(e.amount - b.net(e))), Wl.type.label, Wl.color.soft)
                Txt(e.title, Wl.type.title)
                Small(listOf(e.invoiceNo, day(e.date)).filter { it.isNotBlank() }.joinToString(" · "))
            }
        }
        if (!live)
            block { Note(t(R.string.was_reversed, e.reversalReason, day(e.reversedAt?.let(::at))), Sym.Undo, Tone.BAD) }
        block {
            Rows(
                {
                    Fact(
                        t(R.string.category),
                        listOfNotNull(
                                b.rootOf(e.categoryId).label(),
                                b.category(e.categoryId)?.takeIf { it.parentId != null }?.label(),
                            )
                            .joinToString(" › "),
                        mono = false,
                    )
                },
                { Fact(t(R.string.ceremony), b.ceremony(e.ceremonyId).label(), mono = false) },
                e.vendorId?.let { v ->
                    { Fact(t(R.string.vendor), b.vendor(v)?.name, mono = false, onClick = { go(Scr.S119, v) }) }
                },
                {
                    Fact(
                        t(R.string.whose_expense),
                        if (parts.isEmpty()) e.side.label()
                        else parts.map { it.side.label() + " " + rs(it.amount) }.joinToString(", "),
                        mono = false,
                        onClick = if (b.wedding.mode == Mode.BOTH && live) ({ go(Scr.S107, e.id) }) else null,
                    )
                },
                e.tax?.let { x -> { Fact(t(R.string.gst_included_pct, pct(e.taxBp)), rs(x)) } },
                { Fact(t(R.string.paid), rs(b.paid(e)), Tone.GOOD) },
                { Fact(t(R.string.still_due), rs(due), if (due.isPositive) Tone.BAD else Tone.GOOD) },
                e.dueOn?.let { d ->
                    { Fact(t(R.string.due_date), day(d), if (due.isPositive && d < b.today) Tone.BAD else Tone.PLAIN) }
                },
                if (e.held.isPositive)
                    ({ Fact(t(R.string.on_hold), rs(e.held), Tone.WARN, onClick = { go(Scr.S112, e.id) }) })
                else null,
            )
        }
        if (e.note.isNotBlank()) block { Panel { Txt(e.note) } }
        if (e.tags.isNotBlank())
            block {
                Chips {
                    e.tags
                        .split(' ')
                        .filter { it.isNotBlank() }
                        .forEach { x -> Chip(x, false, { go(Scr.S085, "t:$x") }) }
                }
            }
        if (pays.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.payments)) }
            rows(pays, { "p" + it.first.id }) { (p, x) ->
                Line(
                    p.payee,
                    listOfNotNull(dayMonth(p.date), p.method.label(), p.reference.ifBlank { null }).joinToString(" · "),
                    value = rs(x),
                    valueTone = Tone.GOOD,
                    onClick = { go(Scr.S093, p.id) },
                )
            }
        }
        if (credits.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.returns_and_credits)) }
            rows(credits, { it.id }) { c ->
                Line(
                    c.reason.ifBlank { t(R.string.credit) },
                    dayMonth(c.date),
                    value = rs(-c.amount),
                    valueTone = Tone.GOOD,
                )
            }
        }
        if (docs.isNotEmpty())
            rows(docs.distinctBy { it.id }, { "d" + it.id }) { DocumentLine(it) { go(Scr.S279, it.id) } }
        if (live)
            block {
                Rows(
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
                            t(R.string.return_or_discount),
                            t(R.string.return_or_discount_note),
                            icon = Sym.AssignmentReturn,
                            iconTone = Tone.SOFT,
                            plainSub = true,
                            arrow = true,
                            onClick = { less = true },
                        )
                    },
                    if (due.isPositive)
                        ({
                            Line(
                                t(R.string.hold_part_of_it),
                                icon = Sym.Gavel,
                                iconTone = Tone.SOFT,
                                arrow = true,
                                onClick = { go(Scr.S112, e.id) },
                            )
                        })
                    else null,
                )
            }
        if (history.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.history)) }
            rows(history, { "h" + it.id }) { h -> HistoryLine(h) }
        }
    }
    if (less) CreditSheet(b, e, m) { less = false }
}

/** "changed · 28 Dec", and below what it was before and after. */
@Composable
fun HistoryLine(h: AuditEntry) {
    val was = h.before.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    val now = h.after.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    Line(
        h.action.replaceFirstChar { it.uppercase() },
        dayMonth(at(h.at)),
        below = {
            if (was.isNotEmpty()) for ((k, v) in was) Txt("$k: $v → ${now[k] ?: "—"}", Wl.type.label, Wl.color.soft)
            if (h.reason.isNotBlank()) Txt("„${h.reason}“", Wl.type.label, Wl.color.soft)
        },
    )
}

@Composable
private fun CreditSheet(b: Books, e: Expense, m: ScreenModel, onClose: () -> Unit) {
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm("credit") {
            mapOf("kind" to CreditKind.RETURN.name, "date" to b.today.toString(), "refund" to "1")
        }
    val over = f.money("amount")?.let { b.paid(e) - (b.net(e) - it) }?.takeIf { it.isPositive }
    Sheet(t(R.string.return_or_discount), onClose) {
        f.Pick(
            "kind",
            t(R.string.kind),
            listOf(
                    CreditKind.RETURN to R.string.goods_returned,
                    CreditKind.CANCELLATION to R.string.service_cancelled,
                    CreditKind.DISCOUNT to R.string.later_discount,
                    CreditKind.CORRECTION to R.string.billing_mistake,
                )
                .map { Option(it.first.name, t(it.second)) },
        )
        f.MoneyBox("amount", t(R.string.amount))
        f.Text("reason", t(R.string.reason))
        f.Date("date", t(R.string.date))
        if (over != null) {
            Note(t(R.string.paid_too_much, rs(over)), Sym.Info, Tone.INFO)
            f.Toggle("refund", t(R.string.expect_money_back))
            if (f.flag("refund")) f.Date("by", t(R.string.expected_by), optional = true)
        }
        f.OtherIssues("amount", "reason", "kind")
        MainButton(
            t(R.string.save),
            {
                f.money("amount")?.let { a ->
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.ledger.credit(
                            w,
                            op,
                            e.id,
                            f.enum("kind", CreditKind.RETURN),
                            a,
                            f.date("date") ?: b.today,
                            f["reason"],
                            f.date("by"),
                            f.flag("refund"),
                        )
                    }
                } ?: run { f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount")) }
            },
            kind = Kind.DARK,
            busy = m.busy,
        )
    }
}

@Composable
private fun Scheduled() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S084)
    val soon = b.dues.filter { it.on != null && it.on!! <= b.today.plusDays(14) }
    val later = b.dues.filter { it.on != null && it.on!! > b.today.plusDays(14) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Page(Scr.S084, bottom = { MainButton(t(R.string.schedule_a_payment), { open = newId() }, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.scheduled_next_14_days),
                rs(soon.sumMoney { it.amount }),
                t(R.string.scheduled_note),
                tag = t(R.string.payments_n, soon.size),
                tagTone = if (soon.isEmpty()) Tone.GOOD else Tone.WARN,
            )
        }
        if (soon.isEmpty() && later.isEmpty())
            block {
                Empty(
                    Sym.Schedule,
                    t(R.string.nothing_scheduled),
                    t(R.string.nothing_scheduled_note),
                    actionIcon = null,
                )
            }
        rows(soon, { it.link() }) { d -> DueRow(d, b.today) { go(Scr.S092, d.link()) } }
        if (later.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.later)) }
            rows(later, { it.link() }) { d ->
                DueRow(d, b.today) { d.milestone?.let { open = it.id } ?: go(Scr.S092, d.link()) }
            }
        }
    }
    open?.let { MilestoneSheet(b, it, null, m) { open = null } }
}

/** One planned payment. With "every week" or "every month" the next one is planned as soon as this one is paid. */
@Composable
fun MilestoneSheet(b: Books, id: String, vendorId: String?, m: ScreenModel, onClose: () -> Unit) {
    val old = b.milestone(id)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm(id) {
            mapOf(
                "title" to (old?.title ?: ""),
                "amount" to Form.text(old?.amount),
                "on" to (old?.dueOn?.toString() ?: ""),
                "vendor" to (old?.vendorId ?: vendorId ?: ""),
                "repeat" to (old?.repeat ?: Repeat.NONE).name,
                "ceremony" to (old?.ceremonyId ?: ""),
                "remind" to if (old?.remind != false) "1" else "0",
            )
        }
    Sheet(t(R.string.schedule_a_payment), onClose) {
        ClosedNote()
        f.Text("title", t(R.string.what_for))
        Beside(align = Alignment.Top) {
            f.MoneyBox("amount", t(R.string.amount), Modifier.weight(1f))
            f.Date("on", t(R.string.due_date), Modifier.weight(1f))
        }
        f.Pick(
            "vendor",
            t(R.string.vendor),
            b.vendors.filter { !it.archived }.map { Option(it.id, it.name) },
            none = t(R.string.none),
        )
        Beside(align = Alignment.Top) {
            f.Pick(
                "repeat",
                t(R.string.repeats),
                listOf(
                        Repeat.NONE to R.string.once,
                        Repeat.WEEKLY to R.string.every_week,
                        Repeat.MONTHLY to R.string.every_month,
                    )
                    .map { Option(it.first.name, t(it.second)) },
                Modifier.weight(1f),
            )
            f.Pick(
                "ceremony",
                t(R.string.ceremony),
                b.ceremonies.map { Option(it.id, it.label()) },
                Modifier.weight(1f),
                none = t(R.string.whole_wedding),
            )
        }
        f.Toggle("remind", t(R.string.remind_me))
        f.OtherIssues("title", "amount", "on")
        MainButton(
            t(R.string.save),
            {
                val a = f.money("amount")
                if (a == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
                else if (f.date("on") == null) f.issues = listOf(Issue(Problem.REQUIRED, "on"))
                else
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.ledger.saveMilestone(
                            w,
                            op,
                            (old
                                    ?: Milestone(
                                        id,
                                        w,
                                        b.vendor(f.or("vendor"))?.side ?: b.wedding.mode.defaultSide,
                                        "",
                                        a,
                                    ))
                                .copy(
                                    title = f["title"].trim(),
                                    amount = a,
                                    dueOn = f.date("on"),
                                    vendorId = f.or("vendor"),
                                    repeat = f.enum("repeat", Repeat.NONE),
                                    ceremonyId = f.or("ceremony"),
                                    remind = f.flag("remind"),
                                ),
                        )
                    }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
        if (old != null)
            LinkText(
                t(R.string.not_needed_any_more),
                { m.send(null, { onClose() }) { w, op -> m.ledger.saveMilestone(w, op, old.copy(waived = true)) } },
                tone = Tone.SOFT,
            )
    }
}

/** [arg]: t: a tag, s: a side, q: words. */
@Composable
private fun Find(arg: String?) {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S085)
    val f =
        rememberForm("find") {
            mapOf("q" to (arg?.takeIf { it.startsWith("t:") || it.startsWith("q:") }?.drop(2) ?: ""), "only" to "")
        }
    val q = f["q"].trim().lowercase()
    val only = f["only"]
    val hits =
        remember(b, q, only) {
            b.expenses.filter { e ->
                (q.isEmpty() ||
                    listOf(
                            e.title,
                            e.invoiceNo,
                            e.tags,
                            e.note,
                            b.vendor(e.vendorId)?.name,
                            b.category(e.categoryId)?.let { it.name + " " + it.nameHi },
                            b.rootOf(e.categoryId)?.name,
                            b.ceremony(e.ceremonyId)?.let { it.name + " " + it.nameHi },
                            (e.amount.paise / 100).toString(),
                        )
                        .any { it?.lowercase()?.contains(q) == true }) &&
                    when (only) {
                        "UPI" -> b.paymentsFor(e).any { it.first.method == Method.UPI }
                        "CASH" -> b.paymentsFor(e).any { it.first.method == Method.CASH }
                        "GST" -> e.tax?.isPositive == true
                        "DUE" -> b.due(e).isPositive
                        else -> true
                    }
            }
        }
    Page(Scr.S085) {
        block(gap = 12) {
            f.Text(
                "q",
                null,
                hint = t(R.string.search_vendor_receipt_or_ceremony),
                before = null,
                caps = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                last = true,
            )
        }
        block {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                for ((k, n) in
                    listOf(
                        "" to t(R.string.all_count, b.expenses.size),
                        "UPI" to t(R.string.upi_only),
                        "CASH" to t(R.string.cash),
                        "GST" to t(R.string.gst_bills),
                        "DUE" to t(R.string.dues),
                    )) Chip(n, only == k, { f["only"] = k })
            }
        }
        if (hits.isEmpty())
            block {
                Empty(
                    Sym.SearchOff,
                    t(R.string.no_matches),
                    t(R.string.no_matches_note),
                    if (q.isNotEmpty() || only.isNotEmpty()) t(R.string.clear_filters) else null,
                    Sym.Close,
                ) {
                    f["q"] = ""
                    f["only"] = ""
                }
            }
        else {
            block(gap = 8) {
                Row {
                    Caps(t(R.string.entries_n, hits.size), Modifier.weight(1f))
                    Txt(rs(hits.sumMoney(b::net)), Wl.type.mono)
                }
            }
            rows(hits, { it.id }) { BillLine(b, it) { go(Scr.S082, it.id) } }
        }
    }
}

@Composable
private fun Tags() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S086)
    val l =
        remember(b) {
            b.expenses
                .flatMap { e -> e.tags.split(' ').filter { it.isNotBlank() }.map { it.lowercase() to e } }
                .groupBy({ it.first }, { it.second })
                .toList()
                .sortedByDescending { x -> x.second.sumMoney(b::net) }
        }
    Page(Scr.S086) {
        block {
            Figure(
                t(R.string.active_expense_labels),
                l.size.toString(),
                t(R.string.group_cross_category_bills_for_tax_split_or_reimbursement),
                unit = t(R.string.tags),
            )
        }
        if (l.isEmpty()) block { Empty(Sym.Sell, t(R.string.no_tags_yet), t(R.string.no_tags_note), actionIcon = null) }
        else
            rows(l, { it.first }) { (k, e) ->
                Line(
                    k,
                    t(R.string.entries_n, e.size),
                    value = rs(e.sumMoney(b::net)),
                    onClick = { go(Scr.S085, "t:$k") },
                )
            }
    }
}

@Composable
private fun CsvPreview() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S089)
    val l = b.expenses
    Page(Scr.S089, bottom = { MainButton(t(R.string.export_as_file), { go(Scr.S284, "csv") }, icon = Sym.Download) }) {
        block {
            Figure(
                t(R.string.structured_ledger_preview),
                l.size.toString(),
                t(R.string.includes_ceremony_tag_gst_split_payment_mode_and_host),
                unit = t(R.string.rows_ready),
            )
        }
        if (l.isNotEmpty())
            block {
                Panel(padding = PaddingValues(12.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
                        for (c in
                            listOf<Pair<Int, @Composable (Expense) -> String>>(
                                R.string.date to { dayMonth(it.date) },
                                R.string.description to { it.title.take(28) },
                                R.string.category to { b.rootOf(it.categoryId).label() },
                                R.string.amount to { rs(b.net(it)) },
                                R.string.paid to { rs(b.paid(it)) },
                                R.string.due to { rs(b.due(it)) },
                                R.string.invoice_number to { it.invoiceNo },
                            )) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Caps(t(c.first), maxLines = 1)
                            Rule(Modifier.width(40.dp))
                            l.take(12).forEach { Txt(c.second(it).ifBlank { "—" }, Wl.type.caps, maxLines = 1) }
                        }
                    }
                }
            }
    }
}

/** [arg] is a filter from screen 095, "f:method:order". */
@Composable
private fun LedgerList(arg: String?) {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S091)
    var tab by rememberSaveable { mutableIntStateOf(if (arg?.startsWith("f:") == true) 1 else 0) }
    val (way, order) =
        arg?.takeIf { it.startsWith("f:") }?.drop(2)?.split(':')?.let { it[0] to it.getOrElse(1) { "new" } }
            ?: ("" to "new")
    val pays =
        remember(b, way, order) {
            b.payments
                .filter { way.isBlank() || it.method.name == way }
                .let { l ->
                    when (order) {
                        "high" -> l.sortedByDescending { it.amount }
                        "open" -> l.sortedBy { it.status != PaymentStatus.UNVERIFIED }
                        else -> l
                    }
                }
        }
    Page(Scr.S091, back = null, brand = true) {
        block {
            Heading(t(R.string.expense_ledger), t(R.string.transactions_n, b.expenses.size + b.payments.size)) {
                SmallButton(t(R.string.add), { go(Scr.S081) }, kind = Kind.PRIMARY, icon = Sym.Add)
            }
        }
        block {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                Chip(t(R.string.bills), tab == 0, { tab = 0 })
                Chip(t(R.string.payments), tab == 1, { tab = 1 })
                Chip(t(R.string.cash), false, { go(Scr.S096) })
                Chip(t(R.string.upi_bank), false, { go(Scr.S097) })
                Chip(t(R.string.filter), false, { if (tab == 0) go(Scr.S085) else go(Scr.S095) }, icon = Sym.FilterList)
            }
        }
        if (tab == 0) {
            if (b.expenses.isEmpty())
                block {
                    Empty(
                        Sym.ReceiptLong,
                        t(R.string.no_expenses_yet),
                        t(R.string.no_expenses_note),
                        t(R.string.add_expense),
                    ) {
                        go(Scr.S081)
                    }
                }
            else rows(b.expenses, { it.id }) { BillLine(b, it) { go(Scr.S082, it.id) } }
        } else {
            if (pays.isEmpty())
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
            else rows(pays, { it.id }) { PaymentLine(b, it) { go(Scr.S093, it.id) } }
        }
        block(gap = 8) { SectionTitle(t(R.string.ledger_tools)) }
        rows(
            listOf(
                Triple(Sym.Schedule, R.string.payment_schedule, Scr.S101),
                Triple(Sym.Warning, R.string.overdue_payments, Scr.S102),
                Triple(Sym.FactCheck, R.string.reconciliation, Scr.S099),
                Triple(Sym.AccountBalance, R.string.accounts, Scr.S110),
                Triple(Sym.Savings, R.string.advances_and_tokens, Scr.S103),
                Triple(Sym.Lock, R.string.refundable_deposits, Scr.S104),
                Triple(Sym.Undo, R.string.refunds, Scr.S111),
                Triple(Sym.Person, R.string.pending_reimbursements, Scr.S098),
                Triple(Sym.Receipt, R.string.cheques_and_drafts, Scr.S105),
                Triple(Sym.CreditCard, R.string.cards_and_emi, Scr.S106),
                Triple(Sym.Balance, R.string.divide_a_bill, Scr.S107),
                Triple(Sym.Groups, R.string.family_pool, Scr.S108),
                Triple(Sym.Gavel, R.string.disputes_and_holds, Scr.S112),
                Triple(Sym.Percent, R.string.tax_ledger, Scr.S113),
                Triple(Sym.Description, R.string.receipt_vault, Scr.S109),
                Triple(Sym.Sell, R.string.tags, Scr.S086),
                Triple(Sym.CalendarMonth, R.string.scheduled_expenses, Scr.S084),
                Triple(Sym.TableView, R.string.csv_preview, Scr.S089),
                Triple(Sym.Summarize, R.string.ledger_statement, Scr.S100),
                Triple(Sym.Verified, R.string.vendor_acknowledgements, Scr.S114),
                Triple(Sym.TaskAlt, R.string.close_the_ledger, Scr.S115),
            ),
            { it.third },
        ) { (i, n, to) ->
            Line(t(n), icon = i, iconTone = Tone.SOFT, arrow = true, onClick = { go(to) })
        }
    }
}
