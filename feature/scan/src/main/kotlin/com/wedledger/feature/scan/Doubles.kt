package com.wedledger.feature.scan

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Outcome
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.Finding
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.reading.*
import com.wedledger.core.reading.Entry
import com.wedledger.core.scan.*
import com.wedledger.core.ui.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal fun Screens.doubles() {
    screen(Scr.S329) { Doubles() }
    screen(Scr.S330) { Compare(it) }
    screen(Scr.S331) { Bank(it) }
    screen(Scr.S332) { Orphans(it) }
    screen(Scr.S333) { Trail() }
    screen(Scr.S334) { Lockup() }
}

/** Two entries the user has said are different. They aren't reported again. */
private fun pair(a: String, b: String) = "different." + listOf(a, b).sorted().joinToString(".")

private class Pairing(val a: Expense, val b: Expense, val reason: Int)

private fun pairs(b: Books, p: Papers): List<Pairing> =
    b.findings
        .flatMap { f ->
            when (f) {
                    is Finding.SameInvoice -> f.expenses to R.string.same_number_same_vendor
                    is Finding.LooksDouble -> f.expenses to R.string.same_vendor_amount_day
                    else -> null
                }
                ?.let { (l, r) -> l.indices.flatMap { i -> (i + 1 until l.size).map { j -> Pairing(l[i], l[j], r) } } }
                .orEmpty()
        }
        .filter { x ->
            !p.flag(pair(x.a.id, x.b.id), false) &&
                !(x.a.source == Source.SCAN &&
                    x.b.source == Source.SCAN &&
                    x.a.sourceId?.substringBefore(':') == x.b.sourceId?.substringBefore(':'))
        }
        .distinctBy { setOf(it.a.id, it.b.id) }

@Composable
private fun Doubles() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S329)
    val p = papers() ?: return Loading(Scr.S329)
    val l = remember(b, p) { pairs(b, p) }
    val open =
        remember(b, p) {
            p.scans
                .filter { it.status == ScanStatus.REVIEW }
                .mapNotNull { s -> Links.of(s, s.reading, b, p).twins.firstOrNull { it.sure >= 78 }?.let { s to it } }
        }
    val refs = b.findings.filterIsInstance<Finding.SameReference>()
    Page(Scr.S329) {
        val n = l.size + open.size + refs.size
        block {
            Figure(
                t(R.string.duplicate_expense_detector),
                if (n == 0) t(R.string.nothing_double) else t(R.string.possible_n, n),
                if (l.isEmpty()) t(R.string.doubles_note)
                else t(R.string.worth_n, rs(l.sumMoney { minOf(it.a.amount, it.b.amount) })),
                tone = if (n == 0) Tone.GOOD else Tone.WARN,
            )
        }
        if (l.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.in_the_books)) }
            rows(l, { it.a.id + it.b.id }) { x ->
                Line(
                    x.a.title,
                    t(x.reason) + " · " + dayMonth(x.a.date) + " / " + dayMonth(x.b.date),
                    plainSub = true,
                    value = rs(x.a.amount),
                    tag = if (x.a.source != x.b.source) t(R.string.typed_and_scanned) else null,
                    tagTone = Tone.WARN,
                    onClick = { go(Scr.S330, "e:${x.a.id}:${x.b.id}") },
                )
            }
        }
        if (open.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.among_the_scans)) }
            rows(open, { it.first.id }) { (s, w) ->
                Line(
                    s.reading.value("vendor").ifEmpty { s.reading.value("payee") }.ifEmpty { s.kind.label() },
                    t(R.string.like_entry, w.title, dayMonth(w.date)),
                    plainSub = true,
                    value = Links.amount(s.reading)?.let { rs(it) },
                    tag = "${w.sure}%",
                    tagTone = Tone.WARN,
                    onClick = { go(Scr.S330, "${s.id}:${w.kind}:${w.id}") },
                )
            }
        }
        if (refs.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.same_payment_reference)) }
            block { Rows(*refs.map { x -> @Composable { FindingLine(b, x) } }.toTypedArray()) }
        }
        if (n == 0)
            block {
                Empty(
                    Sym.Verified,
                    t(R.string.nothing_double),
                    t(R.string.doubles_checked_note, b.expenses.size, b.counted.size),
                    actionIcon = null,
                )
            }
    }
}

private class Facts(val title: String, val amount: Money?, val date: LocalDate?, val number: String, val paper: String?)

/** Two things side by side. [arg]: <scan>:<kind>:<id>, or e:<expense>:<expense>. */
@Composable
private fun Compare(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S330)
    val p = papers() ?: return Loading(Scr.S330)
    val a = LocalActions.current
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val x = arg.orEmpty().split(':')
    val scan = p.scan(x.getOrNull(0))
    val two = x.getOrNull(0) == "e"
    val f = rememberForm("cmp$arg") { emptyMap() }
    val why = t(R.string.entered_twice)
    val desk = scanner().desk
    fun of(e: Expense) = Facts(b.vendor(e.vendorId)?.name ?: e.title, e.amount, e.date, e.invoiceNo, e.documentId)
    fun of(s: Scan) =
        s.reading.let { r ->
            Facts(
                r.value("vendor").ifEmpty { r.value("payee") },
                Links.amount(r),
                Links.date(r),
                r.value("invoice").ifEmpty { r.value("ref") },
                s.documentIds.firstOrNull(),
            )
        }
    val left = if (two) b.expense(x.getOrNull(1))?.let(::of) else scan?.let(::of)
    val right =
        if (two) b.expense(x.getOrNull(2))?.let(::of)
        else
            when (x.getOrNull(1)) {
                "expense" -> b.expense(x.getOrNull(2))?.let(::of)
                "payment" ->
                    b.payment(x.getOrNull(2))?.let { Facts(it.payee, it.amount, it.date, it.reference, it.documentId) }
                "scan" -> p.scan(x.getOrNull(2))?.let(::of)
                else -> null
            }
    if (left == null || right == null)
        return Page(Scr.S330) {
            block {
                Empty(
                    Sym.Compare,
                    t(R.string.nothing_double),
                    t(R.string.err_not_found),
                    t(R.string.find_double_entries),
                    null,
                ) {
                    go.instead(Scr.S329)
                }
            }
        }
    fun different() =
        m.send(
            onDone = {
                shell.say(saved)
                go.back()
            }
        ) { w, op ->
            m.registry.save(w, op, Setting(w, pair(if (two) x[1] else scan!!.id, x[2]), "1"))
        }
    fun same() {
        if (two) {
            val e = b.expense(x[1])!!
            val o = b.expense(x[2])!!
            /* The entry somebody already paid on is the one to keep. */ val keep =
                if (b.paid(o).isPositive && b.paid(e).isZero) o
                else if (e.documentId == null && o.documentId != null && b.paid(e).isZero && b.paid(o).isZero) e else e
            val drop = if (keep.id == e.id) o else e
            m.send(
                f,
                {
                    shell.say(saved)
                    go.instead(Scr.S082, keep.id)
                },
            ) { w, op ->
                m.ledger.mergeDouble(w, op, keep.id, drop.id, why)
            }
        } else if (x[1] == "scan")
            m.run {
                desk.discard(scan!!)
                shell.say(saved)
                go.back()
            }
        else
            m.send(
                f,
                {
                    shell.say(saved)
                    go.instead(Scr.S322, scan!!.id)
                },
            ) { w, op ->
                m.ledger.attachScan(w, op, scan!!.id, x[1], x[2])
            }
    }
    Page(
        Scr.S330,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.two_different), ::different, it, Sym.CallSplit, Kind.OUTLINE, busy = m.busy) },
                {
                    MainButton(
                        t(
                            if (two) R.string.keep_one
                            else if (x[1] == "scan") R.string.drop_this_photo else R.string.attach_photo
                        ),
                        ::same,
                        it,
                        Sym.Merge,
                        busy = m.busy,
                    )
                },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.merge_and_preserve_attachment),
                t(R.string.keep_one_entry),
                t(if (two) R.string.merge_note else R.string.attach_note),
            )
        }
        block {
            Beside(align = Alignment.Top) {
                for ((n, y) in
                    listOf(
                        (if (two) R.string.first_entry else R.string.new_photo) to left,
                        (if (two) R.string.second_entry else R.string.already_there) to right,
                    )) Panel(Modifier.weight(1f), padding = PaddingValues(12.dp)) {
                    Caps(t(n))
                    val d = p.document(y.paper)
                    if (d != null) a.Thumbnail(d, Modifier.fillMaxWidth().aspectRatio(1.2f))
                    else
                        Box(Modifier.fillMaxWidth().aspectRatio(1.2f), androidx.compose.ui.Alignment.Center) {
                            Txt(t(R.string.no_paper), Wl.type.label, Wl.color.soft)
                        }
                    Txt(y.title.ifBlank { "—" }, Wl.type.labelL, maxLines = 3)
                    Txt(y.amount?.let { rs(it) } ?: "—", Wl.type.mono)
                    Txt(day(y.date), Wl.type.label, Wl.color.soft)
                    if (y.number.isNotBlank()) Txt(y.number, Wl.type.caps, Wl.color.soft)
                }
            }
        }
        fun same(q: Boolean?) = if (q == null) R.string.not_known else if (q) R.string.the_same else R.string.different_
        block {
            Rows(
                *listOf(
                        R.string.amount to
                            (if (left.amount == null || right.amount == null) null else left.amount == right.amount),
                        R.string.date to
                            (if (left.date == null || right.date == null) null else left.date == right.date),
                        R.string.name to
                            (if (left.title.isBlank() || right.title.isBlank()) null
                            else Names.match(left.title, right.title) >= 80),
                        R.string.number_ to
                            (if (left.number.isBlank() || right.number.isBlank()) null
                            else left.number.equals(right.number, true)),
                    )
                    .map { (n, q) ->
                        @Composable {
                            Line(
                                t(n),
                                tag = t(same(q)),
                                tagTone = if (q == null) Tone.SOFT else if (q) Tone.WARN else Tone.GOOD,
                            )
                        }
                    }
                    .toTypedArray()
            )
        }
        block { f.OtherIssues() }
        block { m.Refusal() }
        if (two || x[1] == "expense")
            block {
                Rows({
                    Line(
                        t(R.string.sum_stays_at),
                        value = rs(if (two) b.total.actual - minOf(left.amount!!, right.amount!!) else b.total.actual),
                        valueTone = Tone.GOOD,
                    )
                })
            }
    }
}

/** How a line of the bank statement fits the payments that were entered. */
internal class Match(val i: Int, val e: Entry, val payment: Payment?, val exact: Boolean, val solved: String)

internal fun matches(s: Scan, b: Books): List<Match> {
    val r = s.reading
    val used = HashSet<String>()
    val out = arrayOfNulls<Match>(r.entries.size)
    fun day(e: Entry) = runCatching { LocalDate.parse(e.date) }.getOrNull()
    val solved = r.chosen
    // First by reference, which is certain; then by amount and day, each payment only once.
    r.entries.forEachIndexed { i, e ->
        if (e.ref.length >= 8)
            b.payments
                .find { it.id !in used && it.reference.filter(Char::isLetterOrDigit).equals(e.ref, true) }
                ?.let {
                    used += it.id
                    out[i] = Match(i, e, it, true, solved["b$i"].orEmpty())
                }
    }
    r.entries.forEachIndexed { i, e ->
        if (out[i] == null) {
            val v = money(e.out)
            val d = day(e)
            val p =
                if (v == null || d == null) null
                else
                    b.payments
                        .filter {
                            it.id !in used &&
                                it.status != PaymentStatus.REVERSED &&
                                it.amount == v &&
                                it.method != Method.CASH &&
                                kotlin.math.abs(ChronoUnit.DAYS.between(d, it.date)) <= 3
                        }
                        .minByOrNull { kotlin.math.abs(ChronoUnit.DAYS.between(d, it.date)) }
            if (p != null) used += p.id
            out[i] = Match(i, e, p, false, solved["b$i"].orEmpty())
        }
    }
    return out.map { it!! }
}

@Composable
private fun Bank(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val desk = scanner().desk
    val b = books() ?: return Loading(Scr.S331)
    val p = papers() ?: return Loading(Scr.S331)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val c = androidx.compose.ui.platform.LocalContext.current
    val a = LocalActions.current
    val s =
        p.scan(arg) ?: p.scans.firstOrNull { it.kind == ScanKind.BANK_STATEMENT && it.status != ScanStatus.DISCARDED }
    var none by remember { mutableStateOf(false) }
    val title = t(R.string.bank_statement)
    val take =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
        ) { u ->
            if (u != null)
                m.run {
                    val name = desk.incoming(u)
                    val csv =
                        name.mime.contains("csv") ||
                            name.mime.startsWith("text/") ||
                            name.name.endsWith(".csv", true) ||
                            name.name.endsWith(".txt", true)
                    if (csv) {
                        val text =
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching {
                                        c.contentResolver.openInputStream(u)!!.use {
                                            it.readBytes().take(5_000_000).toByteArray().decodeToString()
                                        }
                                    }
                                    .getOrDefault("")
                            }
                        val l = Statements.csv(text)
                        if (l.isEmpty()) none = true
                        else {
                            none = false
                            val id = newId()
                            val w = b.wedding.id
                            m.registry.save(
                                w,
                                newId(),
                                Scan(
                                    id,
                                    w,
                                    b.wedding.mode.defaultSide,
                                    ScanKind.BANK_STATEMENT,
                                    ScanStatus.REVIEW,
                                    text = name.name,
                                    fields = Reading(entries = l, kindSure = 100).text(),
                                    confidence = 97,
                                ),
                            )
                            go(Scr.S331, id)
                        }
                    } else {
                        val r =
                            desk.begin(b.wedding.id, b.wedding.mode.defaultSide, ScanKind.BANK_STATEMENT, listOf(name))
                        if (r is Outcome.Done) {
                            desk.read()
                            go(Scr.S331, r.value)
                        }
                    }
                }
        }
    val pick = {
        a.leavingForPicker()
        take.launch(
            arrayOf(
                "text/csv",
                "text/comma-separated-values",
                "text/plain",
                "application/vnd.ms-excel",
                "application/pdf",
                "image/*",
            )
        )
    }
    val busy = desk.now.now()?.takeIf { it.scan == s?.id }
    val l = remember(s, b) { s?.let { matches(it, b) }.orEmpty() }
    val outs = l.filter { it.e.out.isNotEmpty() }
    val hit = outs.filter { it.payment != null }
    val open = hit.filter {
        it.payment!!.status == PaymentStatus.UNVERIFIED || it.payment.status == PaymentStatus.AWAITING
    }
    val rest = outs.filter { it.payment == null && it.solved.isEmpty() }
    fun confirm() = m.run {
        val op = newId()
        var ok = 0
        for (x in open) if (
            m.ledger.setPaymentStatus(b.wedding.id, "$op:${x.i}", x.payment!!.id, PaymentStatus.CLEARED) is Outcome.Done
        )
            ok++
        shell.say(saved)
    }
    Page(
        Scr.S331,
        bottom = {
            if (open.isNotEmpty())
                MainButton(t(R.string.confirm_n_payments, open.size), { confirm() }, icon = Sym.Verified, busy = m.busy)
            else if (rest.isNotEmpty() && s != null)
                MainButton(t(R.string.solve_n, rest.size), { go(Scr.S332, s.id) }, icon = Sym.Rule)
            else MainButton(t(R.string.choose_statement), pick, icon = Sym.UploadFile)
        },
    ) {
        block {
            Figure(
                t(R.string.utr_and_statement_matching),
                if (outs.isEmpty()) "—" else "${hit.size} / ${outs.size}",
                if (s == null) t(R.string.statement_note)
                else s.text.lines().firstOrNull()?.take(60)?.ifBlank { null } ?: title,
                unit = if (outs.isEmpty()) null else t(R.string.found_),
            )
        }
        if (busy != null) block { Reading(busy) }
        if (none) block { Note(t(R.string.no_lines_in_file), Sym.Warning, Tone.WARN) }
        if (s == null)
            block {
                Empty(
                    Sym.AccountBalance,
                    t(R.string.no_statement_yet),
                    t(R.string.no_statement_note),
                    actionIcon = null,
                )
            }
        else if (l.isEmpty() && busy == null) block { Note(t(R.string.no_lines_in_file), Sym.Warning, Tone.WARN) }
        else
            rows(l, { "b${it.i}" }) { x ->
                val o = x.e.out.isNotEmpty()
                Line(
                    x.payment?.payee ?: x.e.text.ifBlank { "—" },
                    listOf(
                            runCatching { LocalDate.parse(x.e.date) }.getOrNull()?.let { dayMonth(it) } ?: x.e.date,
                            x.e.ref.ifBlank { null }?.let { "UTR $it" },
                        )
                        .filterNotNull()
                        .joinToString(" · "),
                    value = money(if (o) x.e.out else x.e.into)?.let { rs(if (o) -it else it, true) },
                    valueTone = if (o) Tone.PLAIN else Tone.GOOD,
                    tag =
                        when {
                            !o -> t(R.string.came_in)
                            x.payment != null -> t(if (x.exact) R.string.fits_by_reference else R.string.fits_by_amount)
                            x.solved == "ignore" -> t(R.string.not_the_wedding)
                            x.solved.isNotEmpty() -> t(R.string.solved)
                            else -> t(R.string.not_entered)
                        },
                    tagTone =
                        when {
                            !o -> Tone.SOFT
                            x.payment != null -> Tone.GOOD
                            x.solved.isNotEmpty() -> Tone.SOFT
                            else -> Tone.WARN
                        },
                    onClick =
                        if (x.payment != null) ({ go(Scr.S093, x.payment.id) })
                        else if (o) ({ go(Scr.S332, "${s.id}:${x.i}") }) else null,
                )
            }
        if (s != null) block { LinkText(t(R.string.another_statement), { pick() }) }
        block { m.Refusal() }
        block { Note(t(R.string.statement_stays_here), Sym.ShieldLock) }
    }
}

/** Lines of the statement that nobody has entered yet, and what they could be. */
@Composable
private fun Orphans(arg: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S332)
    val p = papers() ?: return Loading(Scr.S332)
    val s =
        p.scan(arg?.substringBefore(':'))
            ?: p.scans.firstOrNull { it.kind == ScanKind.BANK_STATEMENT && it.status != ScanStatus.DISCARDED }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val l =
        remember(s, b) {
            s?.let { matches(it, b) }
                .orEmpty()
                .filter { it.e.out.isNotEmpty() && it.payment == null && it.solved.isEmpty() }
        }
    val first = arg?.substringAfter(':', "")?.toIntOrNull()
    val list = l.sortedBy { it.i != first }
    val cash = b.accounts.firstOrNull { it.kind == AccountKind.CASH && !it.archived }
    val bank =
        b.accounts.firstOrNull { it.kind == AccountKind.BANK && it.isDefault && !it.archived }
            ?: b.accounts.firstOrNull { it.kind == AccountKind.BANK && !it.archived }
    var link by rememberSaveable { mutableStateOf<Int?>(null) }
    fun note(x: Match, what: String) =
        m.send(onDone = { shell.say(saved) }) { w, op ->
            m.registry.save(
                w,
                op,
                s!!.copy(fields = s.reading.let { r -> r.copy(chosen = r.chosen + ("b${x.i}" to what)) }.text()),
            )
        }
    fun drawn(x: Match) {
        val v = money(x.e.out) ?: return
        val d = runCatching { LocalDate.parse(x.e.date) }.getOrNull() ?: b.today
        if (cash == null || bank == null) return
        m.send(onDone = { note(x, "transfer") }) { w, op ->
            m.ledger.transfer(w, op, Transfer(newId(), w, bank.id, cash.id, v, d, note = x.e.text.take(120)))
        }
    }
    Page(
        Scr.S332,
        bottom = {
            MainButton(
                t(R.string.back_to_statement),
                { go.instead(Scr.S331, s?.id) },
                icon = Sym.AccountBalance,
                kind = Kind.OUTLINE,
            )
        },
    ) {
        block {
            Figure(
                t(R.string.exception_queue),
                if (l.isEmpty()) t(R.string.all_solved) else t(R.string.open_lines_n, l.size),
                t(R.string.orphans_note),
                tone = if (l.isEmpty()) Tone.GOOD else Tone.PLAIN,
            )
        }
        block { m.Refusal() }
        if (list.isEmpty())
            block {
                Empty(
                    Sym.Rule,
                    t(R.string.all_solved),
                    t(R.string.all_solved_note),
                    t(R.string.compare_with_the_bank),
                    null,
                ) {
                    go.instead(Scr.S331, s?.id)
                }
            }
        else
            cards(list, { "o${it.i}" }) { x ->
                val v = money(x.e.out) ?: Money.ZERO
                val d = runCatching { LocalDate.parse(x.e.date) }.getOrNull()
                val near = b.payments.filter { it.amount == v && it.status != PaymentStatus.REVERSED }
                val atm = Regex("""atm|cash wdl|self|नकद""", RegexOption.IGNORE_CASE).containsMatchIn(x.e.text)
                val due = b.expenses.filter { b.due(it) == v }
                Panel(padding = PaddingValues(12.dp)) {
                    Row {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                            Txt(x.e.text.ifBlank { "—" }, Wl.type.labelL, maxLines = 3)
                            Txt(
                                listOfNotNull(d?.let { day(it) }, x.e.ref.ifBlank { null }).joinToString(" · "),
                                Wl.type.caps,
                                Wl.color.soft,
                            )
                        }
                        Txt(rs(v), Wl.type.mono)
                    }
                    if (atm) Txt(t(R.string.looks_like_cash), Wl.type.label, Wl.color.info)
                    else
                        due.firstOrNull()?.let {
                            Txt(t(R.string.open_bill_fits, it.title), Wl.type.label, Wl.color.info)
                        }
                            ?: near.firstOrNull()?.let {
                                Txt(t(R.string.payment_fits, it.payee, dayMonth(it.date)), Wl.type.label, Wl.color.info)
                            }
                    Chips {
                        if (atm && cash != null && bank != null)
                            SmallButton(t(R.string.cash_drawn), { drawn(x) }, kind = Kind.PRIMARY, icon = Sym.Payments)
                        due.firstOrNull()?.let { e ->
                            SmallButton(t(R.string.pays_this_bill), { go(Scr.S092, "e:${e.id}") }, icon = Sym.Link)
                        }
                        SmallButton(
                            t(R.string.link_to_payment),
                            { link = x.i },
                            icon = Sym.Link,
                            enabled = b.payments.isNotEmpty(),
                        )
                        SmallButton(t(R.string.new_expense), { go(Scr.S081) }, icon = Sym.Add)
                        if (!atm && cash != null && bank != null)
                            SmallButton(t(R.string.cash_drawn), { drawn(x) }, icon = Sym.Payments)
                        SmallButton(
                            t(R.string.not_the_wedding),
                            { note(x, "ignore") },
                            icon = Sym.Close,
                            kind = Kind.OUTLINE,
                        )
                    }
                }
            }
    }
    link?.let { i ->
        l.find { it.i == i }
            ?.let { x ->
                val v = money(x.e.out)
                ChooseSheet(
                    t(R.string.link_to_payment),
                    b.payments
                        .filter { it.status != PaymentStatus.REVERSED }
                        .sortedBy { if (it.amount == v) 0 else 1 }
                        .take(60)
                        .map { Option(it.id, it.payee + " · " + rs(it.amount), day(it.date)) },
                    null,
                    { link = null },
                ) { id ->
                    val pay = b.payment(id)!!
                    link = null
                    m.send(onDone = { note(x, "p:$id") }) { w, op ->
                        if (x.e.ref.isNotBlank() && pay.reference.isBlank())
                            m.ledger.changePayment(w, op, pay.copy(reference = x.e.ref))
                        else m.registry.save(w, op, Setting(w, "bank.${x.e.ref.ifBlank { s!!.id + i }}", id))
                    }
                }
            }
    }
}

@Composable
private fun Trail() {
    val go = LocalGo.current
    val p = papers() ?: return Loading(Scr.S333)
    val l = p.history.filter { it.record == "scan" || it.action == "paper attached" || it.action == "merged" }
    val lang = LocalLang.current
    val scans = p.scans.associateBy { it.id }
    val f = rememberForm("trail") { mapOf("k" to "") }
    val shown = l.filter { f["k"].isEmpty() || it.action == f["k"] }
    fun word(a: String) =
        when (a) {
            "posted" -> R.string.entered
            "merged" -> R.string.merged_
            "paper attached" -> R.string.paper_attached
            else -> R.string.changed_
        }
    Page(
        Scr.S333,
        bottom = {
            MainButton(t(R.string.summary_and_lock), { go(Scr.S334) }, icon = Sym.VerifiedUser, kind = Kind.OUTLINE)
        },
    ) {
        block { Figure(t(R.string.immutable_scan_log), t(R.string.entries_n, l.size), t(R.string.trail_note)) }
        if (l.isNotEmpty())
            block {
                Chips {
                    Chip(t(R.string.all), f["k"].isEmpty(), { f["k"] = "" })
                    l.map { it.action }.distinct().forEach { a -> Chip(t(word(a)), f["k"] == a, { f["k"] = a }) }
                }
            }
        if (shown.isEmpty())
            block { Empty(Sym.History, t(R.string.nothing_here_yet), t(R.string.trail_empty), actionIcon = null) }
        else
            rows(shown.take(400), { it.id }) { x ->
                val z = java.time.Instant.ofEpochMilli(x.at).atZone(java.time.ZoneId.systemDefault())
                val s = scans[x.recordId]
                val r = s?.reading
                Line(
                    r?.let { it.value("vendor").ifEmpty { it.value("payee") }.ifEmpty { it.value("person") } }
                        ?.ifEmpty { null } ?: s?.kind?.label() ?: x.title,
                    dayMonth(z.toLocalDate()) +
                        " · " +
                        Format.time(z.toLocalTime(), lang) +
                        if (r?.found?.any { it.fixed } == true) " · " + t(R.string.corrected_by_you) else "",
                    value = r?.let(Links::amount)?.let { rs(it) },
                    tag = t(word(x.action)),
                    tagTone = if (x.action == "posted") Tone.GOOD else Tone.SOFT,
                    onClick = s?.let { { go(Scr.S322, it.id) } },
                )
            }
    }
}

/**
 * The period that is finished. Once locked, no entry in it can be changed, whatever screen tries it; opening it again
 * needs the phone's own lock.
 */
@Composable
private fun Lockup() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S334)
    val p = papers() ?: return Loading(Scr.S334)
    val shell = LocalShell.current
    val unlock = LocalUnlock.current
    val until = p.setting(LOCKED_UNTIL)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val f = rememberForm("lock$until") { mapOf("until" to b.today.withDayOfMonth(1).minusDays(1).toString()) }
    val day = f.date("until")
    val l = b.counted.filter { it.date <= (until ?: day ?: b.today) }
    val digital = l.filter { it.method != Method.CASH }
    val cash = l.filter { it.method == Method.CASH }
    val sure = digital.count { it.status == PaymentStatus.CLEARED }
    val signed = cash.count { it.ackBy.isNotBlank() || it.documentId != null }
    val paper = b.expenses.filter { it.date <= (until ?: day ?: b.today) }
    val withPaper = paper.count { it.documentId != null || p.of("expense", it.id).isNotEmpty() }
    val title = t(R.string.open_period_again)
    val locked = t(R.string.period_locked)
    val opened = t(R.string.period_open)
    fun set(v: String, say: String) =
        m.send(onDone = { shell.say(say) }) { w, op -> m.registry.save(w, op, Setting(w, LOCKED_UNTIL, v)) }
    Page(
        Scr.S334,
        bottom = {
            if (until == null)
                MainButton(
                    t(R.string.lock_this_period),
                    { set(day.toString(), locked) },
                    icon = Sym.Lock,
                    busy = m.busy,
                    enabled = day != null,
                )
            else
                MainButton(
                    title,
                    { if (unlock.hasScreenLock) unlock.screenLock(title) { set("", opened) } else set("", opened) },
                    icon = Sym.LockOpen,
                    kind = Kind.OUTLINE,
                    busy = m.busy,
                )
        },
    ) {
        block {
            Figure(
                t(R.string.period_sign_off),
                rs(l.sumMoney { it.amount }),
                if (until == null) t(R.string.lock_period_note) else t(R.string.locked_until, day(until)),
                tag = t(if (until == null) R.string.open_ else R.string.locked_),
                tagTone = if (until == null) Tone.SOFT else Tone.GOOD,
            )
        }
        block { ClosedNote() }
        if (until == null) block { Panel { f.Date("until", t(R.string.lock_up_to)) } }
        block {
            Rows(
                {
                    Line(
                        t(R.string.verified_bank_and_upi_entries),
                        value = "$sure / ${digital.size}",
                        valueTone = if (sure == digital.size) Tone.GOOD else Tone.WARN,
                        onClick = { go(Scr.S331) },
                    )
                },
                {
                    Line(
                        t(R.string.cash_with_proof),
                        value = "$signed / ${cash.size}",
                        valueTone = if (signed == cash.size) Tone.GOOD else Tone.WARN,
                        onClick = { go(Scr.S109) },
                    )
                },
                {
                    Line(
                        t(R.string.bills_with_paper),
                        value = "$withPaper / ${paper.size}",
                        valueTone = if (withPaper == paper.size) Tone.GOOD else Tone.WARN,
                        onClick = { go(Scr.S279) },
                    )
                },
                {
                    Line(
                        t(R.string.the_books_add_up),
                        tag = t(if (b.isSound) R.string.verified else R.string.doesnt_add),
                        tagTone = if (b.isSound) Tone.GOOD else Tone.BAD,
                    )
                },
            )
        }
        block { m.Refusal() }
        block { Rows({ Line(t(R.string.for_the_accountant), arrow = true, onClick = { go(Scr.S285) }) }) }
        block { Note(t(R.string.lock_still_allows), Sym.Info) }
    }
}
