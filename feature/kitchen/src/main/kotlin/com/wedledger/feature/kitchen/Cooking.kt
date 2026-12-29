package com.wedledger.feature.kitchen

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.Problem
import com.wedledger.core.data.Catalogue
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.inventory.WorkerLine
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.math.BigDecimal
import java.time.LocalDate

internal fun Screens.cooking() {
    screen(Scr.C01) { LabourContracts() }
    screen(Scr.C02) { Helpers() }
    screen(Scr.C03) { Wages() }
    screen(Scr.C04) { if (it?.startsWith("d:") == true) DishForm(it.drop(2)) else Recipes(it) }
    screen(Scr.C05) { Equipment() }
    screen(Scr.C06) { CookingSchedule() }
    screen(Scr.C07) { FoodWaste() }
    screen(Scr.C08) { TrueCost() }
}

@Composable
private fun LabourContracts() =
    WithKitchen(Scr.C01) { b, k ->
        val go = LocalGo.current
        val m = model()
        val l = b.contracts.filter { it.kind == ContractKind.LABOUR && it.status != ContractStatus.CANCELLED }
        var add by rememberSaveable { mutableStateOf<String?>(null) }
        Page(Scr.C01, bottom = { MainButton(t(R.string.hire_a_cook), { add = newId() }, icon = Sym.SoupKitchen) }) {
            block {
                Figure(t(R.string.cooking_only_model), rs(l.sumMoney { it.agreed }), t(R.string.labour_contract_note))
            }
            if (l.isEmpty())
                block { Empty(Sym.SoupKitchen, t(R.string.no_cook_yet), t(R.string.no_cook_note), actionIcon = null) }
            else
                rows(l, { it.id }) { c ->
                    Line(
                        c.title,
                        listOfNotNull(
                                b.vendor(c.vendorId)?.name,
                                c.crewSize?.let { t(R.string.people_n, it) },
                                b.ceremony(c.ceremonyId)?.label(),
                            )
                            .joinToString(" · "),
                        value = rs(c.agreed),
                        valueTone = Tone.GOOD,
                        tag = t(if (c.includesHelpers) R.string.helpers_included else R.string.helpers_extra),
                        tagTone = if (c.includesHelpers) Tone.GOOD else Tone.WARN,
                        plainTag = true,
                        onClick = { add = c.id },
                    )
                }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.groceries_included_no),
                            tag = t(R.string.labour_only),
                            tagTone = Tone.GOOD,
                            onClick = { go(Scr.G01) },
                        )
                    },
                    {
                        Line(
                            t(R.string.helpers_wages_and_attendance),
                            value = t(R.string.people_n, k.workers.filter { !it.archived }.sumOf { it.headcount }),
                            arrow = true,
                            onClick = { go(Scr.C02) },
                        )
                    },
                    { Line(t(R.string.advances_and_open_wages), arrow = true, onClick = { go(Scr.C03) }) },
                )
            }
            block { Note(t(R.string.helpers_note), Sym.Verified) }
        }
        add?.let { id -> LabourSheet(b, l.find { it.id == id }, id, m) { add = null } }
    }

/**
 * A cook's contract: the name and the price in one form. The cook becomes a vendor, so payments and bills work the same
 * everywhere.
 */
@Composable
private fun LabourSheet(b: Books, old: Contract?, id: String, m: ScreenModel, onClose: () -> Unit) {
    val go = LocalGo.current
    val v = b.vendor(old?.vendorId)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm(id) {
            mapOf(
                "vid" to (v?.id ?: newId()),
                "name" to (v?.name ?: ""),
                "phone" to (v?.phone ?: ""),
                "title" to (old?.title ?: ""),
                "agreed" to Form.text(old?.agreed),
                "crew" to (old?.crewSize?.toString() ?: ""),
                "helpers" to if (old?.includesHelpers == true) "1" else "0",
                "ceremony" to (old?.ceremonyId ?: ""),
                "over" to (old?.overtimeTerms ?: ""),
                "signed" to if (old?.status?.binds == true) "1" else "0",
            )
        }
    val head = t(R.string.head_cook)
    Sheet(t(if (old == null) R.string.hire_a_cook else R.string.edit), onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            Beside(align = Alignment.Top) {
                f.Text("name", t(R.string.name_of_the_cook), Modifier.weight(1f), caps = KeyboardCapitalization.Words)
                f.Phone("phone", t(R.string.phone), Modifier.weight(1f))
            }
            f.Text("title", t(R.string.what_is_agreed), hint = head)
            Beside(align = Alignment.Top) {
                f.MoneyBox("agreed", t(R.string.price_for_the_whole_job), Modifier.weight(1f))
                f.NumberBox("crew", t(R.string.people), Modifier.weight(1f))
            }
            f.Toggle("helpers", t(R.string.price_includes_helpers), t(R.string.price_includes_helpers_note))
            f.Pick(
                "ceremony",
                t(R.string.ceremony),
                b.ceremonies.map { Option(it.id, it.label()) },
                none = t(R.string.whole_wedding),
            )
            f.Text("over", t(R.string.overtime_terms), hint = t(R.string.optional), last = true)
            f.Toggle("signed", t(R.string.is_agreed), t(R.string.is_agreed_note))
            f.OtherIssues("name", "agreed", "title")
        }
        MainButton(
            t(R.string.save),
            {
                val a = f.money("agreed")
                if (f["name"].isBlank()) f.issues = listOf(Issue(Problem.REQUIRED, "name"))
                else if (a == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "agreed"))
                else
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        val side = old?.side ?: b.wedding.mode.defaultSide
                        val r =
                            m.ledger.saveVendor(
                                w,
                                "$op:v",
                                (v ?: Vendor(f["vid"], w, side, VendorKind.VENDOR, "", trade = head)).copy(
                                    name = f["name"].trim(),
                                    phone = f["phone"].trim(),
                                ),
                            )
                        if (r is Outcome.Refused) r
                        else
                            m.ledger.saveContract(
                                w,
                                op,
                                (old ?: Contract(id, w, side, f["vid"], ContractKind.LABOUR, "", agreed = a)).copy(
                                    title = f["title"].trim().ifBlank { head },
                                    agreed = a,
                                    crewSize = f.int("crew"),
                                    includesHelpers = f.flag("helpers"),
                                    ceremonyId = f.or("ceremony"),
                                    overtimeTerms = f["over"].trim(),
                                    categoryId = Catalogue.categoryId(w, "cooking"),
                                    status =
                                        if (f.flag("signed"))
                                            (old?.status?.takeIf { it.binds } ?: ContractStatus.SIGNED)
                                        else ContractStatus.DRAFT,
                                    signedOn = if (f.flag("signed")) old?.signedOn ?: b.today else null,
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
                t(R.string.contract_terms),
                {
                    onClose()
                    go(Scr.S123, old.vendorId)
                },
                tone = Tone.SOFT,
            )
    }
}

@Composable
internal fun Worker.rateText() =
    rs(rate) +
        " " +
        t(
            when (basis) {
                PayBasis.FIXED -> R.string.for_the_job
                PayBasis.DAILY -> R.string.per_day
                PayBasis.HOURLY -> R.string.per_hour
            }
        )

@Composable
private fun WorkerLine.facts() =
    listOfNotNull(
            worker.rateText(),
            days.takeIf { it > 0 }?.let { t(R.string.days_n, it) },
            halfDays.takeIf { it > 0 }?.let { t(R.string.half_days_n, it) },
            overtimeMinutes
                .takeIf { it > 0 }
                ?.let {
                    t(
                        R.string.overtime_h,
                        BigDecimal(it)
                            .divide(BigDecimal(60), 1, java.math.RoundingMode.HALF_UP)
                            .stripTrailingZeros()
                            .toPlainString(),
                    )
                },
        )
        .joinToString(" · ")

/**
 * One day at a time: who came, for how long. Who works under a price that includes the helpers is counted but earns
 * nothing extra.
 */
@Composable
private fun Helpers() =
    WithKitchen(Scr.C02) { b, k ->
        val go = LocalGo.current
        val m = model()
        val l = k.byWorker.filter { !it.worker.archived }
        var add by rememberSaveable { mutableStateOf<String?>(null) }
        var mark by rememberSaveable { mutableStateOf<String?>(null) }
        var on by rememberSaveable { mutableStateOf(b.today.toString()) }
        val date = LocalDate.parse(on)
        val days =
            (listOf(b.today.minusDays(1), b.today) +
                    b.ceremonies.mapNotNull { it.date }.flatMap { listOf(it.minusDays(1), it) })
                .distinct()
                .sorted()
                .filter { it >= b.today.minusDays(7) }
                .take(10)
        Page(Scr.C02, bottom = { MainButton(t(R.string.add_helpers), { add = newId() }, icon = Sym.PersonAdd) }) {
            block {
                Figure(
                    t(R.string.daily_wage_and_overtime),
                    l.sumOf { it.worker.headcount }.toString(),
                    t(R.string.helpers_screen_note),
                    unit = t(R.string.staff),
                    tag = rs(k.wagesEarned),
                    tagTone = Tone.GOOD,
                    onClick = { go(Scr.C03) },
                )
            }
            if (l.isEmpty())
                block { Empty(Sym.Badge, t(R.string.no_helpers), t(R.string.no_helpers_note), actionIcon = null) }
            else {
                block(gap = 12) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                        days.forEach { d ->
                            Chip(if (d == b.today) t(R.string.today) else dayMonth(d), d == date, { on = d.toString() })
                        }
                    }
                }
                rows(l, { it.worker.id }) { x ->
                    val a = k.attendance(x.worker).find { it.date == date }
                    val w = x.worker
                    Line(
                        (if (w.headcount > 1) "${w.headcount} " else "") + w.name,
                        x.facts(),
                        value = if (x.included) null else rs(x.earned),
                        valueTone = Tone.GOOD,
                        tag = if (x.included) t(R.string.in_the_contract) else null,
                        tagTone = Tone.INFO,
                        onClick = { add = w.id },
                        below = {
                            Chips {
                                Mark.entries
                                    .filter { it != Mark.HOURS || w.basis == PayBasis.HOURLY }
                                    .filter { w.basis != PayBasis.HOURLY || it == Mark.HOURS || it == Mark.ABSENT }
                                    .forEach { c ->
                                        Chip(
                                            t(
                                                when (c) {
                                                    Mark.FULL -> R.string.full_day
                                                    Mark.HALF -> R.string.half_day
                                                    Mark.HOURS -> R.string.hours
                                                    Mark.ABSENT -> R.string.absent
                                                }
                                            ),
                                            a?.mark == c,
                                            {
                                                if (c == Mark.HOURS || w.headcount > 1) mark = "${w.id}|${c.name}"
                                                else
                                                    m.send { ww, op ->
                                                        m.pantry.mark(
                                                            ww,
                                                            op,
                                                            (a ?: Attendance(newId(), ww, w.id, date, c)).copy(
                                                                mark = c,
                                                                present = if (c == Mark.ABSENT) 0 else 1,
                                                            ),
                                                        )
                                                    }
                                            },
                                        )
                                    }
                                if (a != null && a.mark != Mark.ABSENT)
                                    SmallButton(
                                        if (a.overtimeMinutes > 0)
                                            t(
                                                R.string.overtime_h,
                                                (a.overtimeMinutes / 60.0)
                                                    .toBigDecimal()
                                                    .stripTrailingZeros()
                                                    .toPlainString(),
                                            )
                                        else t(R.string.overtime),
                                        { mark = "${w.id}|${a.mark.name}" },
                                        kind = Kind.OUTLINE,
                                    )
                            }
                        },
                    )
                }
                block { m.Refusal() }
            }
        }
        add?.let { id -> WorkerSheet(b, k, k.workers.find { it.id == id }, id, m) { add = null } }
        mark?.let { x ->
            val (id, c) = x.split('|')
            val w = k.workers.find { it.id == id }
            if (w != null) MarkSheet(k, w, date, Mark.valueOf(c), m) { mark = null }
        }
    }

@Composable
private fun MarkSheet(k: Kitchen, w: Worker, date: LocalDate, c: Mark, m: ScreenModel, onClose: () -> Unit) {
    val a = k.attendance(w).find { it.date == date }
    val f =
        rememberForm("${w.id}$date$c") {
            fun h(x: Int) =
                if (x == 0) ""
                else
                    BigDecimal(x)
                        .divide(BigDecimal(60), 2, java.math.RoundingMode.HALF_UP)
                        .stripTrailingZeros()
                        .toPlainString()
            mapOf(
                "present" to (a?.present?.takeIf { it > 0 } ?: w.headcount).toString(),
                "h" to h(a?.minutes ?: 0),
                "o" to h(a?.overtimeMinutes ?: 0),
            )
        }
    fun minutes(x: String) =
        if (f[x].isBlank()) 0
        else f.number(x)?.multiply(BigDecimal(60))?.setScale(0, java.math.RoundingMode.HALF_UP)?.toInt()
    Sheet(w.name + " · " + dayMonth(date), onClose) {
        if (w.headcount > 1) f.NumberBox("present", t(R.string.how_many_came, w.headcount))
        if (c == Mark.HOURS) f.NumberBox("h", t(R.string.hours), decimal = true)
        if (c != Mark.ABSENT)
            f.NumberBox(
                "o",
                t(R.string.overtime_hours),
                hint = "0",
                after = w.overtimeRate?.let { rs(it) + " " + t(R.string.per_hour) },
                decimal = true,
                last = true,
            )
        if (w.overtimeRate == null && c != Mark.ABSENT) Txt(t(R.string.no_overtime_rate), Wl.type.label, Wl.color.soft)
        f.OtherIssues("present", "h", "o", "minutes")
        f.issue("minutes")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
        MainButton(
            t(R.string.save),
            {
                val h = minutes("h")
                val o = minutes("o")
                val p = if (c == Mark.ABSENT) 0 else if (w.headcount > 1) f.int("present") else 1
                f.issues =
                    listOfNotNull(
                        if (h == null || (c == Mark.HOURS && h == 0)) Issue(Problem.NOT_A_NUMBER, "h") else null,
                        if (o == null) Issue(Problem.NOT_A_NUMBER, "o") else null,
                        if (p == null) Issue(Problem.NOT_A_NUMBER, "present") else null,
                    )
                if (f.issues.isEmpty())
                    m.send(f, { onClose() }) { ww, op ->
                        m.pantry.mark(
                            ww,
                            op,
                            (a ?: Attendance(newId(), ww, w.id, date, c)).copy(
                                mark = c,
                                present = p!!,
                                minutes = h!!,
                                overtimeMinutes = o!!,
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

@Composable
private fun WorkerSheet(b: Books, k: Kitchen, old: Worker?, id: String, m: ScreenModel, onClose: () -> Unit) {
    val deals = b.contracts.filter { it.kind == ContractKind.LABOUR && it.status.binds }
    val f =
        rememberForm(id) {
            mapOf(
                "name" to (old?.name ?: ""),
                "n" to (old?.headcount ?: 1).toString(),
                "basis" to (old?.basis ?: PayBasis.DAILY).name,
                "rate" to Form.text(old?.rate?.takeIf { it.isPositive }),
                "half" to Form.text(old?.halfRate),
                "over" to Form.text(old?.overtimeRate),
                "deal" to (old?.contractId ?: ""),
                "phone" to (old?.phone ?: ""),
                "ceremony" to (old?.ceremonyId ?: ""),
            )
        }
    val basis = f.enum("basis", PayBasis.DAILY)
    val inside = deals.find { it.id == f["deal"] }?.includesHelpers == true
    Sheet(t(if (old == null) R.string.add_helpers else R.string.edit), onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            Beside(align = Alignment.Top) {
                f.Text("name", t(R.string.name_or_role), Modifier.weight(2f), hint = t(R.string.kitchen_helpers))
                f.NumberBox("n", t(R.string.people), Modifier.weight(1f))
            }
            if (deals.isNotEmpty())
                f.Pick(
                    "deal",
                    t(R.string.works_under),
                    deals.map {
                        Option(
                            it.id,
                            b.vendor(it.vendorId)?.name + " · " + it.title,
                            t(if (it.includesHelpers) R.string.helpers_included else R.string.helpers_extra),
                        )
                    },
                    none = t(R.string.nobody_paid_directly),
                )
            if (inside) Note(t(R.string.included_no_wage), Sym.Info, Tone.INFO)
            else {
                Chips {
                    PayBasis.entries.forEach { x ->
                        Chip(
                            t(
                                when (x) {
                                    PayBasis.DAILY -> R.string.per_day
                                    PayBasis.HOURLY -> R.string.per_hour
                                    PayBasis.FIXED -> R.string.for_the_job
                                }
                            ),
                            basis == x,
                            { f["basis"] = x.name },
                        )
                    }
                }
                Beside(align = Alignment.Top) {
                    f.MoneyBox("rate", t(R.string.wage_per_person), Modifier.weight(1f))
                    if (basis == PayBasis.DAILY)
                        f.MoneyBox(
                            "half",
                            t(R.string.half_day),
                            Modifier.weight(1f),
                            hint = f.money("rate")?.let { Form.text(it.share(1, 2)) } ?: "0",
                        )
                }
                f.MoneyBox("over", t(R.string.overtime_per_hour), hint = t(R.string.none))
            }
            f.Phone("phone", t(R.string.phone))
            f.Pick(
                "ceremony",
                t(R.string.ceremony),
                b.ceremonies.map { Option(it.id, it.label()) },
                none = t(R.string.whole_wedding),
            )
            f.OtherIssues("name", "headcount", "rate", "n")
        }
        MainButton(
            t(R.string.save),
            {
                val rate = if (inside) Money.ZERO else f.money("rate")
                val n = f.int("n")
                f.issues =
                    listOfNotNull(
                        if (f["name"].isBlank()) Issue(Problem.REQUIRED, "name") else null,
                        if (rate == null) Issue(Problem.NOT_A_NUMBER, "rate") else null,
                        if (n == null) Issue(Problem.NOT_A_NUMBER, "n") else null,
                    )
                if (f.issues.isEmpty())
                    m.send(f, { onClose() }) { w, op ->
                        m.pantry.saveWorker(
                            w,
                            op,
                            (old ?: Worker(id, w, b.wedding.mode.defaultSide, "")).copy(
                                name = f["name"].trim(),
                                headcount = n!!,
                                basis = basis,
                                rate = rate!!,
                                halfRate = f.or("half")?.let { f.money("half") },
                                overtimeRate = f.or("over")?.let { f.money("over") },
                                contractId = f.or("deal"),
                                phone = f["phone"].trim(),
                                ceremonyId = f.or("ceremony"),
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
                t(R.string.no_longer_works_here),
                { m.send(f, { onClose() }) { w, op -> m.pantry.saveWorker(w, "$op:x", old.copy(archived = true)) } },
                tone = Tone.SOFT,
            )
    }
}

/** What is owed to one helper: days not billed yet, bills that are open, less what was paid ahead. */
private data class Owed(val line: WorkerLine, val billedDue: Money, val advance: Money) {
    val open
        get() = line.toPost + billedDue - advance
}

@Composable
private fun Wages() =
    WithKitchen(Scr.C03) { b, k ->
        val go = LocalGo.current
        val m = model()
        val deals = b.contracts.filter { it.kind == ContractKind.LABOUR && it.status.binds }
        val l =
            k.byWorker
                .filter { !it.included }
                .map { x ->
                    Owed(
                        x,
                        b.expenses.filter { it.workerId == x.worker.id }.sumMoney(b::due),
                        b.advances.filter { it.first.workerId == x.worker.id }.sumMoney { it.second },
                    )
                }
                .filter { it.line.earned.isPositive || it.advance.isPositive || !it.line.worker.archived }
        val lines = deals.mapNotNull { b.vendorLine(it.vendorId) }.distinctBy { it.vendor.id }
        val cost = lines.sumMoney { it.value } + k.wagesEarned
        val open = lines.sumMoney { it.due } + l.sumMoney { it.open }
        val paid = cost - open
        Page(
            Scr.C03,
            bottom = {
                ButtonPair(
                    {
                        MainButton(
                            t(R.string.give_an_advance),
                            {
                                l.firstOrNull()?.let { go(Scr.S092, "w:${it.line.worker.id}") }
                                    ?: lines.firstOrNull()?.let { go(Scr.S092, "v:${it.vendor.id}") }
                            },
                            it,
                            Sym.Payments,
                            Kind.OUTLINE,
                            l.isNotEmpty() || lines.isNotEmpty(),
                        )
                    },
                    {
                        val todo = l.filter { it.line.toPost.isPositive }
                        MainButton(
                            t(R.string.bill_all_wages),
                            {
                                m.send { w, op ->
                                    var r: Outcome<String> = Outcome.Done(w)
                                    todo.forEach {
                                        if (r is Outcome.Done)
                                            r =
                                                m.pantry.postWages(
                                                    w,
                                                    "$op:${it.line.worker.id}",
                                                    it.line.worker.id,
                                                    b.today,
                                                    Catalogue.categoryId(w, "cooking"),
                                                )
                                    }
                                    r
                                }
                            },
                            it,
                            Sym.ReceiptLong,
                            enabled = todo.isNotEmpty(),
                            busy = m.busy,
                        )
                    },
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.advance_vs_payable),
                    rs(if (open.isNegative) -open else open),
                    t(R.string.wages_note),
                    unit = t(if (open.isNegative) R.string.paid_ahead else R.string.due),
                )
            }
            block {
                Rows(
                    { Line(t(R.string.total_labour_and_helper_cost), value = rs(cost)) },
                    { Line(t(R.string.paid_so_far_), value = rs(-paid), valueTone = Tone.GOOD) },
                    {
                        Line(
                            t(R.string.net_wages_outstanding),
                            value = rs(open),
                            valueTone = if (open.isPositive) Tone.WARN else Tone.GOOD,
                        )
                    },
                )
            }
            block { m.Refusal() }
            if (lines.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.contracts)) }
                rows(lines, { it.vendor.id }) { x ->
                    Line(
                        x.vendor.name,
                        t(R.string.paid_amount, rs(x.paid)),
                        value = rs(x.due),
                        valueTone = if (x.due.isPositive) Tone.WARN else Tone.GOOD,
                        onClick = { go(Scr.S092, "v:${x.vendor.id}") },
                    )
                }
            }
            if (l.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.helpers)) }
                rows(l, { it.line.worker.id }) { x ->
                    Line(
                        x.line.worker.name,
                        listOfNotNull(
                                t(R.string.earned_amount, rs(x.line.earned)),
                                x.line.toPost.takeIf { it.isPositive }?.let { t(R.string.not_billed_amount, rs(it)) },
                                x.advance.takeIf { it.isPositive }?.let { t(R.string.advance_amount, rs(it)) },
                            )
                            .joinToString(" · "),
                        value = rs(x.open),
                        valueTone = if (x.open.isPositive) Tone.WARN else Tone.GOOD,
                        onClick = { go(Scr.S092, "w:${x.line.worker.id}") },
                    )
                }
            } else if (lines.isEmpty())
                block {
                    Empty(
                        Sym.Payments,
                        t(R.string.no_helpers),
                        t(R.string.no_helpers_note),
                        t(R.string.add_helpers),
                        Sym.PersonAdd,
                    ) {
                        go(Scr.C02)
                    }
                }
        }
    }

// ---- menu and recipes
/**
 * Starting points for common dishes, for 100 adults, in grams or millilitres. They are ordinary quantities, not a
 * promise: the cook's own figure always counts more.
 */
private class Start(
    val en: String,
    val hi: String,
    val meal: MealKind,
    val diet: Diet,
    vararg val of: Pair<String, Int>,
)

private val STARTS =
    listOf(
        Start(
            "Dal Makhani",
            "दाल मखनी",
            MealKind.DINNER,
            Diet.VEG,
            "uraddal" to 4_400,
            "rajma" to 700,
            "butter" to 900,
            "cream" to 1_200,
            "tomatoes" to 4_000,
            "onions" to 2_000,
        ),
        Start(
            "Paneer Tikka Masala",
            "पनीर टिक्का मसाला",
            MealKind.DINNER,
            Diet.VEG,
            "paneer" to 9_000,
            "onions" to 5_000,
            "tomatoes" to 6_000,
            "curd" to 1_500,
            "cream" to 1_000,
            "refinedoil" to 1_500,
        ),
        Start(
            "Veg Biryani",
            "वेज बिरयानी",
            MealKind.DINNER,
            Diet.VEG,
            "basmatirice" to 9_000,
            "carrots" to 1_500,
            "greenpeas" to 1_500,
            "potatoes" to 2_500,
            "onions" to 3_000,
            "curd" to 2_000,
            "desighee" to 1_200,
            "biryanimasala" to 250,
        ),
        Start(
            "Chicken Biryani",
            "चिकन बिरयानी",
            MealKind.DINNER,
            Diet.NON_VEG,
            "basmatirice" to 10_000,
            "chicken" to 14_000,
            "onions" to 4_000,
            "curd" to 3_000,
            "desighee" to 1_500,
            "biryanimasala" to 300,
        ),
        Start(
            "Mutton Korma",
            "मटन क़ोरमा",
            MealKind.DINNER,
            Diet.NON_VEG,
            "mutton" to 15_000,
            "onions" to 5_000,
            "curd" to 3_000,
            "refinedoil" to 2_000,
            "cashewnuts" to 700,
        ),
        Start(
            "Poori & Aloo Sabzi",
            "पूरी व आलू सब्ज़ी",
            MealKind.BREAKFAST,
            Diet.VEG,
            "wheatflour" to 9_000,
            "potatoes" to 12_000,
            "tomatoes" to 2_500,
            "refinedoil" to 3_500,
        ),
        Start(
            "Roti & Naan",
            "रोटी व नान",
            MealKind.DINNER,
            Diet.VEG,
            "wheatflour" to 6_000,
            "maida" to 5_000,
            "curd" to 800,
            "butter" to 700,
        ),
        Start(
            "Jeera Rice",
            "जीरा चावल",
            MealKind.DINNER,
            Diet.VEG,
            "basmatirice" to 8_000,
            "desighee" to 700,
            "cuminseeds" to 150,
        ),
        Start("Raita", "रायता", MealKind.DINNER, Diet.VEG, "curd" to 10_000, "boondi" to 800),
        Start(
            "Gulab Jamun",
            "गुलाब जामुन",
            MealKind.DINNER,
            Diet.VEG,
            "khoya" to 3_600,
            "maida" to 700,
            "sugar" to 6_000,
            "desighee" to 1_500,
        ),
        Start(
            "Gajar Halwa",
            "गाजर का हलवा",
            MealKind.DINNER,
            Diet.VEG,
            "carrots" to 12_000,
            "milk" to 8_000,
            "sugar" to 3_500,
            "desighee" to 1_200,
            "khoya" to 1_500,
            "cashewnuts" to 400,
        ),
        Start(
            "Masala Chai",
            "मसाला चाय",
            MealKind.BEVERAGES,
            Diet.VEG,
            "milk" to 8_000,
            "sugar" to 1_500,
            "tealeaves" to 400,
            "ginger" to 200,
        ),
        Start(
            "Pakora",
            "पकौड़े",
            MealKind.SNACKS,
            Diet.VEG,
            "besan" to 4_000,
            "onions" to 3_000,
            "potatoes" to 3_000,
            "refinedoil" to 2_500,
        ),
    )

@Composable
internal fun MealKind.label() =
    t(
        when (this) {
            MealKind.BREAKFAST -> R.string.breakfast
            MealKind.LUNCH -> R.string.lunch
            MealKind.SNACKS -> R.string.snacks
            MealKind.DINNER -> R.string.dinner
            MealKind.BEVERAGES -> R.string.beverages
        }
    )

@Composable
internal fun Diet.label() =
    t(
        when (this) {
            Diet.VEG -> R.string.vegetarian
            Diet.NON_VEG -> R.string.non_veg
            Diet.HALAL -> R.string.halal
            Diet.JAIN -> R.string.jain
            Diet.VEGAN -> R.string.vegan
            Diet.EGG -> R.string.egg
            Diet.OTHER -> R.string.other
        }
    )

/** [arg]: y: one ceremony. */
@Composable
private fun Recipes(arg: String?) =
    WithKitchen(Scr.C04) { b, k ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val f = rememberForm("menu") { mapOf("y" to (arg?.takeIf { it.startsWith("y:") }?.drop(2) ?: "")) }
        val y = f.or("y")
        val l = k.dishes.filter { y == null || it.ceremonyId == y }
        var people by rememberSaveable { mutableStateOf(false) }
        var start by rememberSaveable { mutableStateOf(false) }
        val written = t(R.string.written_to_list)
        val name = y?.let { b.ceremony(it).label() } ?: t(R.string.whole_menu)
        val here = b.ceremonies.filter { c -> k.dishes.any { it.ceremonyId == c.id } }
        Page(
            Scr.C04,
            bottom = {
                ButtonPair(
                    { MainButton(t(R.string.add_dish), { start = true }, it, Sym.Add, Kind.OUTLINE) },
                    {
                        MainButton(
                            t(R.string.write_to_kitchen_list),
                            {
                                m.send(
                                    null,
                                    {
                                        shell.say(written)
                                        go(Scr.G08)
                                    },
                                ) { w, op ->
                                    m.pantry.needsFromMenu(w, op, y, name)
                                }
                            },
                            it,
                            Sym.FactCheck,
                            enabled = l.any { d -> k.needsOf(d).isNotEmpty() },
                            busy = m.busy,
                        )
                    },
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.guest_scaled_recipes),
                    l.size.toString(),
                    t(R.string.recipes_note),
                    unit = t(R.string.dishes),
                )
            }
            if (here.isNotEmpty())
                block {
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                        Chip(t(R.string.all), y == null, { f["y"] = "" })
                        here.forEach { c -> Chip(c.label(), y == c.id, { f["y"] = c.id }) }
                        if (y != null) Chip(t(R.string.change_guests), false, { people = true }, icon = Sym.Groups)
                    }
                }
            block { m.Refusal() }
            if (l.isEmpty())
                block {
                    Empty(Sym.RestaurantMenu, t(R.string.no_dishes), t(R.string.no_dishes_note), actionIcon = null)
                }
            else
                rows(l, { it.id }) { d ->
                    val n = k.needsOf(d)
                    val most = n.maxByOrNull { x -> if (x.item?.dimension == Dimension.COUNT) 0L else x.quantity.milli }
                    Line(
                        d.label(),
                        listOfNotNull(
                                t(R.string.plates_n, k.plates(d)),
                                d.meal.label(),
                                if (y == null) d.ceremonyId?.let { b.ceremony(it).label() } else null,
                            )
                            .joinToString(" · "),
                        value = most?.item?.let { q(most.quantity, it) },
                        valueTone = Tone.GOOD,
                        tag = most?.item?.label() ?: t(R.string.no_recipe),
                        tagTone = if (most == null) Tone.WARN else Tone.SOFT,
                        plainTag = true,
                        onClick = { go(Scr.C04, "d:${d.id}") },
                    )
                }
            val all = k.consolidated(l)
            if (all.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.all_ingredients)) }
                rows(all.toList().sortedBy { it.first.name }, { "i" + it.first.id }) { (i, n) ->
                    val have = k.line(i.id)
                    Line(
                        i.label(),
                        have?.takeIf { it.onHand.isPositive }?.let { t(R.string.in_store_n, q(it.onHand, i)) },
                        value = q(n, i),
                    )
                }
            }
        }
        if (people && y != null) {
            val d = l.firstOrNull()
            val g =
                rememberForm("people$y") {
                    mapOf(
                        "a" to (d?.adults ?: b.ceremony(y)?.guestsExpected ?: 0).toString(),
                        "c" to (d?.children ?: 0).toString(),
                    )
                }
            Sheet(t(R.string.change_guests), { people = false }) {
                Txt(t(R.string.change_guests_note, name), Wl.type.body, Wl.color.soft)
                Beside(align = Alignment.Top) {
                    g.NumberBox("a", t(R.string.adults), Modifier.weight(1f))
                    g.NumberBox("c", t(R.string.children), Modifier.weight(1f), last = true)
                }
                g.OtherIssues("a", "c")
                MainButton(
                    t(R.string.save),
                    {
                        val x = g.int("a")
                        val z = if (g["c"].isBlank()) 0 else g.int("c")
                        if (x == null) g.issues = listOf(Issue(Problem.NOT_A_NUMBER, "a"))
                        else if (z == null) g.issues = listOf(Issue(Problem.NOT_A_NUMBER, "c"))
                        else m.send(g, { people = false }) { w, op -> m.pantry.setServings(w, op, y, x, z) }
                    },
                    icon = Sym.Check,
                    kind = Kind.DARK,
                    busy = m.busy,
                )
            }
        }
        if (start) StartSheet(b, k, y, m) { start = false }
    }

/** A new dish from a common recipe or from nothing. */
@Composable
private fun StartSheet(b: Books, k: Kitchen, y: String?, m: ScreenModel, onClose: () -> Unit) {
    val go = LocalGo.current
    val lang = LocalLang.current
    val adults =
        y?.let { c -> k.dishes.firstOrNull { it.ceremonyId == c }?.adults ?: b.ceremony(c)?.guestsExpected }
            ?: b.wedding.guestsExpected
            ?: 100
    Sheet(t(R.string.add_dish), onClose, scroll = false) {
        MainButton(
            t(R.string.own_dish),
            {
                onClose()
                go(Scr.C04, "d:new:" + (y ?: ""))
            },
            icon = Sym.EditNote,
            kind = Kind.DARK,
        )
        Txt(t(R.string.common_recipes_note), Wl.type.label, Wl.color.soft)
        SheetForm {
            Rows(
                *STARTS.map { s ->
                        @Composable {
                            Line(
                                if (lang == Lang.HI) s.hi else s.en,
                                listOf(s.meal.label(), s.diet.label()).joinToString(" · "),
                                icon = Sym.Add,
                                iconTone = Tone.SOFT,
                                onClick = {
                                    val id = newId()
                                    m.send(
                                        null,
                                        {
                                            onClose()
                                            go(Scr.C04, "d:$id")
                                        },
                                    ) { w, op ->
                                        m.pantry.saveDish(
                                            w,
                                            op,
                                            Dish(
                                                id,
                                                w,
                                                y,
                                                s.en,
                                                s.hi,
                                                s.meal,
                                                diet = s.diet,
                                                adults = adults,
                                                position = k.dishes.size,
                                            ),
                                            s.of.mapNotNull { (key, n) ->
                                                k.item("$w:i:$key")?.let { i ->
                                                    RecipeLine(newId(), w, id, i.id, Qty(n * 1_000L), 100)
                                                }
                                            },
                                        )
                                    }
                                },
                            )
                        }
                    }
                    .toTypedArray()
            )
        }
        m.Refusal()
    }
}

/** One dish: how many eat it and what goes into it. [arg]: its id, or new: and the ceremony. */
@Composable
private fun DishForm(arg: String) =
    WithKitchen(Scr.C04) { b, k ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val old = k.dishes.find { it.id == arg }
        val recipe = k.records.recipes.filter { it.dishId == old?.id }
        val y = if (arg.startsWith("new:")) arg.drop(4).ifBlank { null } else old?.ceremonyId
        fun text(q: Qty, i: GroceryItem?) =
            q.inUnitsOf(MeasureUnit.baseOf(i?.dimension ?: Dimension.WEIGHT).milli!!).toPlainString()
        val f =
            rememberForm("dish$arg") {
                mapOf(
                    "id" to (old?.id ?: newId()),
                    "name" to (old?.name ?: ""),
                    "hi" to (old?.nameHi ?: ""),
                    "y" to (y ?: ""),
                    "meal" to (old?.meal ?: MealKind.DINNER).name,
                    "course" to (old?.course ?: ""),
                    "counter" to (old?.counter ?: ""),
                    "diet" to (old?.diet ?: Diet.VEG).name,
                    "a" to (old?.adults ?: b.ceremony(y)?.guestsExpected ?: b.wedding.guestsExpected ?: 100).toString(),
                    "c" to (old?.children ?: 0).toString(),
                    "share" to ((old?.childBp ?: 5_000) / 100).toString(),
                    "more" to ((old?.bufferBp ?: 500) / 100).toString(),
                    "n" to recipe.size.toString(),
                ) +
                    recipe.flatMapIndexed { n, r ->
                        val i = k.item(r.itemId)
                        listOf(
                            "i$n" to r.itemId,
                            "q$n" to text(r.quantity, i),
                            "p$n" to r.perServings.toString(),
                            "s$n" to (r.cookSays?.let { text(it, i) } ?: ""),
                        )
                    }
            }
        var edit by rememberSaveable { mutableStateOf<Int?>(null) }
        val rows = (0 until (f.int("n") ?: 0)).filter { f["x$it"] != "1" && f["i$it"].isNotBlank() }
        fun line(n: Int, w: String): RecipeLine? {
            val i = k.item(f["i$n"]) ?: return null
            val u = MeasureUnit.baseOf(i.dimension)
            return RecipeLine(
                newId(),
                w,
                f["id"],
                i.id,
                f.number("q$n")?.let { Qty.of(it, u) } ?: return null,
                f.int("p$n") ?: 100,
                f.number("s$n")?.let { Qty.of(it, u) },
            )
        }
        val now =
            Dish(
                f["id"],
                "",
                name = "",
                adults = f.int("a") ?: 0,
                children = f.int("c") ?: 0,
                childBp = f.bp("share") ?: 5_000,
                bufferBp = f.bp("more") ?: 0,
            )
        Page(
            Scr.C04,
            bottom = {
                ButtonPair(
                    {
                        MainButton(
                            t(R.string.ingredient),
                            {
                                val n = f.int("n") ?: 0
                                f["n"] = (n + 1).toString()
                                edit = n
                            },
                            it,
                            Sym.Add,
                            Kind.OUTLINE,
                        )
                    },
                    {
                        MainButton(
                            t(R.string.save),
                            {
                                m.send(
                                    f,
                                    {
                                        shell.say(saved)
                                        go.back()
                                    },
                                ) { w, op ->
                                    m.pantry.saveDish(
                                        w,
                                        op,
                                        now.copy(
                                            weddingId = w,
                                            ceremonyId = f.or("y"),
                                            name = f["name"].trim(),
                                            nameHi = f["hi"].trim(),
                                            meal = f.enum("meal", MealKind.DINNER),
                                            course = f["course"].trim(),
                                            counter = f["counter"].trim(),
                                            diet = f.enum("diet", Diet.VEG),
                                            perPlate = old?.perPlate,
                                            note = old?.note ?: "",
                                            position = old?.position ?: k.dishes.size,
                                            at = old?.at ?: 0,
                                        ),
                                        rows.mapNotNull { line(it, w) },
                                    )
                                }
                            },
                            it,
                            Sym.Check,
                            busy = m.busy,
                        )
                    },
                )
            },
        ) {
            block { ClosedNote() }
            block {
                Panel(gap = 12.dp) {
                    Caps(t(R.string.dish))
                    f.Text("name", t(R.string.name_in_english))
                    f.Text("hi", t(R.string.name_in_hindi), hint = t(R.string.optional))
                    f.Pick(
                        "y",
                        t(R.string.ceremony),
                        b.ceremonies.map { Option(it.id, it.label(), dayMonth(it.date)) },
                        none = t(R.string.whole_wedding),
                    )
                    Beside(align = Alignment.Top) {
                        f.Pick(
                            "meal",
                            t(R.string.meal),
                            MealKind.entries.map { Option(it.name, it.label()) },
                            Modifier.weight(1f),
                        )
                        f.Pick(
                            "diet",
                            t(R.string.diet),
                            Diet.entries.map { Option(it.name, it.label()) },
                            Modifier.weight(1f),
                        )
                    }
                    Beside(align = Alignment.Top) {
                        f.Text("course", t(R.string.course), Modifier.weight(1f), hint = t(R.string.optional))
                        f.Text("counter", t(R.string.counter), Modifier.weight(1f), hint = t(R.string.optional))
                    }
                }
            }
            block {
                Panel(gap = 12.dp) {
                    Caps(t(R.string.for_how_many))
                    BigValue(k.plates(now).toString(), t(R.string.plates))
                    Beside(align = Alignment.Top) {
                        f.NumberBox("a", t(R.string.adults), Modifier.weight(1f))
                        f.NumberBox("c", t(R.string.children), Modifier.weight(1f))
                    }
                    Beside(align = Alignment.Top) {
                        f.NumberBox("share", t(R.string.a_child_eats), Modifier.weight(1f), after = "%", decimal = true)
                        f.NumberBox(
                            "more",
                            t(R.string.extra),
                            Modifier.weight(1f),
                            after = "%",
                            decimal = true,
                            last = true,
                        )
                    }
                }
            }
            block(gap = 8) { SectionTitle(t(R.string.ingredients)) }
            if (rows.isEmpty())
                block {
                    Empty(
                        Sym.Inventory2,
                        t(R.string.no_ingredients),
                        t(R.string.no_ingredients_note),
                        actionIcon = null,
                    )
                }
            else
                rows(rows, { "r$it" }) { n ->
                    val i = k.item(f["i$n"])!!
                    val r = line(n, "")
                    Line(
                        i.label(),
                        r?.let { x ->
                            if (x.cookSays != null) t(R.string.cook_says)
                            else t(R.string.for_servings, q(x.quantity, i), x.perServings)
                        },
                        value = r?.let { q(k.quantity(now, it), i) } ?: "—",
                        valueTone = Tone.GOOD,
                        onClick = { edit = n },
                    )
                }
            block { f.OtherIssues("name") }
            if (old != null)
                block {
                    LinkText(
                        t(R.string.remove_dish),
                        { m.send(null, { go.back() }) { w, op -> m.pantry.removeDish(w, op, old.id) } },
                        tone = Tone.SOFT,
                    )
                }
        }
        edit?.let { n ->
            val x =
                rememberForm("ing$n") {
                    mapOf("i" to f["i$n"], "q" to f["q$n"], "p" to f["p$n"].ifBlank { "100" }, "s" to f["s$n"])
                }
            val i = k.item(x.or("i"))
            val base = i?.let { unit(MeasureUnit.baseOf(it.dimension)) }
            Sheet(t(R.string.ingredient), { edit = null }) {
                x.Pick(
                    "i",
                    t(R.string.item),
                    itemOptions(k),
                    addText = t(R.string.add_grocery_item),
                    onAdd = { go(Scr.G04) },
                )
                Beside(align = Alignment.Top) {
                    x.NumberBox("q", t(R.string.quantity), Modifier.weight(1f), after = base, decimal = true)
                    x.NumberBox("p", t(R.string.enough_for), Modifier.weight(1f), after = t(R.string.plates))
                }
                x.NumberBox(
                    "s",
                    t(R.string.cooks_own_figure),
                    hint = t(R.string.optional),
                    after = base,
                    decimal = true,
                    last = true,
                )
                Txt(t(R.string.cooks_figure_note), Wl.type.label, Wl.color.soft)
                x.OtherIssues("i", "q", "p", "s")
                MainButton(
                    t(R.string.take_over),
                    {
                        x.issues =
                            listOfNotNull(
                                if (i == null) Issue(Problem.REQUIRED, "i") else null,
                                if (x.number("q") == null) Issue(Problem.NOT_A_NUMBER, "q") else null,
                                if ((x.int("p") ?: 0) < 1) Issue(Problem.NOT_POSITIVE, "p") else null,
                            )
                        if (x.issues.isEmpty()) {
                            f["i$n"] = x["i"]
                            f["q$n"] = x["q"]
                            f["p$n"] = x["p"]
                            f["s$n"] = x["s"]
                            edit = null
                        }
                    },
                    icon = Sym.Check,
                    kind = Kind.DARK,
                )
                if (f["i$n"].isNotBlank())
                    LinkText(
                        t(R.string.remove_line),
                        {
                            f["x$n"] = "1"
                            edit = null
                        },
                        tone = Tone.SOFT,
                    )
            }
        }
    }

// ---- fuel, vessels, schedule, waste, true cost
private val RENTAL_KINDS =
    listOf(
        Triple("fuel", R.string.gas_and_fuel, "fuel"),
        Triple("equipment", R.string.vessels_and_equipment, "equipment"),
        Triple("water", R.string.water_and_ice, "water"),
        Triple("other", R.string.other, "kitchen_other"),
    )

@Composable
private fun Equipment() =
    WithKitchen(Scr.C05) { b, k ->
        val m = model()
        val l = k.rentals
        var add by rememberSaveable { mutableStateOf<String?>(null) }
        val out = l.filter { it.dueBack != null && it.returned + it.damaged < it.quantity }
        Page(Scr.C05, bottom = { MainButton(t(R.string.add_equipment), { add = newId() }, icon = Sym.PropaneTank) }) {
            block {
                Figure(
                    t(R.string.bhatti_vessels_and_fuel),
                    rs(l.sumMoney { it.total }),
                    t(R.string.equipment_note),
                    tag =
                        l.filter { it.expenseId == null && it.total.isPositive }
                            .sumMoney { it.total }
                            .takeIf { it.isPositive }
                            ?.let { t(R.string.not_billed_amount, rs(it)) },
                    tagTone = Tone.WARN,
                )
            }
            if (out.isNotEmpty())
                block {
                    Note(
                        t(R.string.to_give_back_n, out.size),
                        Sym.AssignmentReturn,
                        if (out.any { it.dueBack!! < b.today }) Tone.BAD else Tone.WARN,
                    )
                }
            if (l.isEmpty())
                block {
                    Empty(Sym.PropaneTank, t(R.string.no_equipment), t(R.string.no_equipment_note), actionIcon = null)
                }
            else
                for ((key, name, _) in RENTAL_KINDS) {
                    val x = l.filter { it.kind.ifBlank { "other" } == key }
                    if (x.isNotEmpty()) {
                        block(key = "k$key", gap = 8) { SectionTitle(t(name) + " · " + rs(x.sumMoney { it.total })) }
                        rows(x, { it.id }) { r ->
                            val back = r.returned + r.damaged
                            Line(
                                (if (r.quantity > 1) "${r.quantity} × " else "") + r.name,
                                listOfNotNull(
                                        rs(r.rate) + if (r.days > 1) " × " + t(R.string.days_n, r.days) else "",
                                        b.vendor(r.vendorId)?.name,
                                        r.dueBack?.let { t(R.string.back_by, dayMonth(it)) },
                                    )
                                    .joinToString(" · "),
                                value = rs(r.total),
                                valueTone = Tone.GOOD,
                                tag =
                                    if (r.dueBack != null && back < r.quantity) t(R.string.back_n_of, back, r.quantity)
                                    else t(if (r.expenseId != null) R.string.billed else R.string.not_billed),
                                tagTone =
                                    if (r.dueBack != null && back < r.quantity)
                                        (if (r.dueBack!! < b.today) Tone.BAD else Tone.WARN)
                                    else if (r.expenseId != null) Tone.GOOD else Tone.SOFT,
                                plainTag = true,
                                onClick = { add = r.id },
                            )
                        }
                    }
                }
        }
        add?.let { id -> RentalSheet(b, l.find { it.id == id }, id, m) { add = null } }
    }

@Composable
private fun RentalSheet(b: Books, old: Rental?, id: String, m: ScreenModel, onClose: () -> Unit) {
    val go = LocalGo.current
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm(id) {
            mapOf(
                "kind" to (old?.kind?.ifBlank { null } ?: "fuel"),
                "name" to (old?.name ?: ""),
                "n" to (old?.quantity ?: 1).toString(),
                "rate" to Form.text(old?.rate?.takeIf { it.isPositive }),
                "days" to (old?.days ?: 1).toString(),
                "vendor" to (old?.vendorId ?: ""),
                "ceremony" to (old?.ceremonyId ?: ""),
                "from" to (old?.takenOn?.toString() ?: ""),
                "until" to (old?.dueBack?.toString() ?: ""),
                "back" to (old?.returned ?: 0).toString(),
                "broken" to (old?.damaged ?: 0).toString(),
            ) + b.payStart(false)
        }
    val rate = f.moneyOrZero("rate")
    val n = f.int("n")
    val days = f.int("days")
    val total =
        if (rate != null && n != null && days != null && n > 0 && days > 0) rate * n.toLong() * days.toLong() else null
    val billed = old?.expenseId != null
    fun make(w: String) =
        (old ?: Rental(id, w, b.wedding.mode.defaultSide, "")).copy(
            name = f["name"].trim(),
            kind = f["kind"],
            quantity = n ?: 0,
            rate = rate ?: Money(-1),
            days = days ?: 0,
            vendorId = f.or("vendor"),
            ceremonyId = f.or("ceremony"),
            takenOn = f.date("from"),
            dueBack = f.date("until"),
            returned = f.int("back") ?: 0,
            damaged = f.int("broken") ?: 0,
        )
    Sheet(t(if (old == null) R.string.add_equipment else R.string.edit), onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            Chips { RENTAL_KINDS.forEach { (key, name, _) -> Chip(t(name), f["kind"] == key, { f["kind"] = key }) } }
            f.Text("name", t(R.string.what_is_it), hint = t(R.string.equipment_hint))
            Beside(align = Alignment.Top) {
                f.NumberBox("n", t(R.string.how_many), Modifier.weight(1f))
                f.MoneyBox("rate", t(R.string.price_each), Modifier.weight(1.3f), enabled = !billed)
                f.NumberBox("days", t(R.string.days), Modifier.weight(1f))
            }
            if (total != null) Txt(t(R.string.together_amount, rs(total)), Wl.type.mono)
            f.Pick(
                "vendor",
                t(R.string.supplier),
                b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                none = t(R.string.none),
                addText = t(R.string.add_vendor),
                onAdd = { go(Scr.S118) },
            )
            f.Pick(
                "ceremony",
                t(R.string.ceremony),
                b.ceremonies.map { Option(it.id, it.label()) },
                none = t(R.string.whole_wedding),
            )
            Beside(align = Alignment.Top) {
                f.Date("from", t(R.string.taken_on), Modifier.weight(1f), optional = true)
                f.Date("until", t(R.string.give_back_by), Modifier.weight(1f), optional = true)
            }
            if (f["until"].isNotBlank() && old != null)
                Beside(align = Alignment.Top) {
                    f.NumberBox("back", t(R.string.given_back), Modifier.weight(1f))
                    f.NumberBox("broken", t(R.string.lost_or_broken), Modifier.weight(1f), last = true)
                }
            if (billed)
                Note(
                    t(R.string.posted_as_expense),
                    Sym.CheckCircle,
                    Tone.GOOD,
                    action = { SmallButton(t(R.string.open), { go(Scr.S082, old!!.expenseId) }) },
                )
            f.OtherIssues("name", "n", "rate", "days", "quantity")
        }
        f.issue("quantity")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
        MainButton(
            t(R.string.save),
            {
                m.send(
                    f,
                    {
                        shell.say(saved)
                        onClose()
                    },
                ) { w, op ->
                    m.pantry.saveRental(w, op, make(w))
                }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
        if (!billed && total?.isPositive == true)
            MainButton(
                t(R.string.save_and_post_as_expense),
                {
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        val r = m.pantry.saveRental(w, "$op:s", make(w))
                        if (r is Outcome.Refused) r
                        else
                            m.pantry.postRental(
                                w,
                                op,
                                id,
                                Catalogue.categoryId(w, RENTAL_KINDS.first { it.first == f["kind"] }.third),
                                b.today,
                            )
                    }
                },
                icon = Sym.ReceiptLong,
                kind = Kind.OUTLINE,
                busy = m.busy,
            )
    }
}

private val COOKING =
    ListSpec(
        "cooking",
        R.string.kitchen_step,
        listOf(
            field(Field.What.TITLE, R.string.what_is_cooked, true),
            field(Field.What.DATE, R.string.date),
            field(Field.What.TIME, R.string.time, true),
            field(Field.What.CEREMONY, R.string.ceremony),
            field(Field.What.PERSON, R.string.who_sees_to_it),
            field(Field.What.DETAIL, R.string.note),
        ),
        listOf(
            ListState("planned", R.string.scheduled, Tone.SOFT),
            ListState("active", R.string.now_cooking, Tone.WARN),
            ListState("done", R.string.done, Tone.GOOD, true),
        ),
    )

@Composable
private fun CookingSchedule() {
    val b = books() ?: return Loading(Scr.C06)
    val now = java.time.LocalTime.now()
    fun late(x: RegisterLine) =
        !COOKING.isDone(x) &&
            x.state != "active" &&
            x.date != null &&
            (x.date!! < b.today || (x.date == b.today && x.time != null && x.time!! < now))
    RegisterPage(
        Scr.C06,
        COOKING,
        t(R.string.kitchen_cue_sheet),
        t(R.string.cooking_empty),
        Sym.Schedule,
        head = { l ->
            val n = l.count(::late)
            Head(
                if (l.isEmpty()) "—" else if (n == 0) t(R.string.on_time) else t(R.string.late_n, n),
                null,
                t(R.string.coordinate_bhatti_lighting_sweet_prep_starter_service_and),
                tone = if (n > 0) Tone.BAD else Tone.PLAIN,
            )
        },
        value = { x -> x.time?.let { clock(it) } },
        without = setOf(Field.What.TIME),
        sort = compareBy({ it.date ?: LocalDate.MAX }, { it.time }),
        preset = {
            it.copy(date = b.ceremonies.firstOrNull { c -> c.date != null && c.date!! >= b.today }?.date ?: b.today)
        },
    )
}

private val EXCESS =
    ListSpec(
        "excess",
        R.string.cooked_food_left,
        listOf(
            field(Field.What.TITLE, R.string.what_was_left, true),
            field(Field.What.COUNT, R.string.plates, true),
            field(Field.What.CEREMONY, R.string.ceremony),
            field(Field.What.DETAIL, R.string.given_to),
        ),
        listOf(
            ListState("shared", R.string.shared, Tone.GOOD, true),
            ListState("wasted", R.string.thrown_away, Tone.BAD, true),
        ),
    )

@Composable
private fun FoodWaste() =
    WithKitchen(Scr.C07) { b, k ->
        val go = LocalGo.current
        val served = b.ceremonies.sumOf { it.guestsServed ?: 0 }
        val back = k.moves.filter { it.kind == MoveKind.RETURNED_TO_STORE }.sumMoney { it.value }
        fun wasted(l: List<RegisterLine>) = l.filter { it.state == "wasted" }.sumOf { it.count ?: 0 }
        RegisterPage(
            Scr.C07,
            EXCESS,
            t(R.string.zero_waste_tracking),
            t(R.string.food_waste_empty),
            Sym.Recycling,
            head = { l ->
                val x = wasted(l)
                if (served > 0)
                    Head(pct((x * 10_000L / served).toInt()), t(R.string.waste), t(R.string.food_waste_note, served))
                else Head(x.toString(), t(R.string.plates_wasted), t(R.string.food_waste_note_unknown))
            },
            value = { it.count?.toString() },
            without = setOf(Field.What.COUNT),
            before = { l ->
                block {
                    Rows(
                        {
                            Line(
                                t(R.string.excess_food_shared),
                                value = t(R.string.plates_n, l.filter { it.state == "shared" }.sumOf { it.count ?: 0 }),
                                valueTone = Tone.GOOD,
                            )
                        },
                        {
                            Line(
                                t(R.string.unopened_raw_returned),
                                value = rs(back),
                                valueTone = Tone.GOOD,
                                onClick = { go(Scr.G22) },
                            )
                        },
                        {
                            Line(
                                t(R.string.raw_goods_spoiled),
                                value = rs(k.wastedValue),
                                valueTone = if (k.wastedValue.isPositive) Tone.WARN else Tone.GOOD,
                                onClick = { go(Scr.G25) },
                            )
                        },
                    )
                }
            },
        )
    }

/**
 * Everything the food cost, over the people who ate. A full-service price can stand next to it, to see what cooking
 * oneself saved.
 */
@Composable
private fun TrueCost() =
    WithKitchen(Scr.C08) { b, k ->
        val go = LocalGo.current
        val m = model()
        val p = papers()
        val root = Catalogue.categoryId(b.wedding.id, "catering")
        val line = b.categoryLine(root)
        val total = line?.sum?.actual ?: Money.ZERO
        val parts = b.byChild(root).filterValues { it.actual.isPositive }
        fun part(vararg keys: String) =
            keys.toList().sumMoney { x ->
                parts.entries.find { it.key?.id == Catalogue.categoryId(b.wedding.id, x) }?.value?.actual ?: Money.ZERO
            }
        val served = b.ceremonies.sumOf { it.guestsServed ?: 0 }
        val f =
            rememberForm("cost") {
                mapOf(
                    "n" to (b.wedding.guestsExpected ?: served.takeIf { it > 0 })?.toString().orEmpty(),
                    "quote" to (p?.setting("catering.quote") ?: ""),
                )
            }
        val n = f.int("n")?.takeIf { it > 0 }
        val per = n?.let { total.share(1, it.toLong()) }
        val quote = f.money("quote")
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val toPost = k.byWorker.filter { !it.included }.sumMoney { it.toPost }
        Page(Scr.C08, bottom = { MainButton(t(R.string.catering_balance), { go(Scr.S201) }, icon = Sym.Payments) }) {
            block {
                Figure(
                    t(R.string.true_self_managed_total),
                    if (per != null) rs(per) else "—",
                    t(R.string.true_cost_note),
                    unit = t(R.string.per_guest),
                    tag = line?.cap?.let { t(R.string.left_amount, rs(it - total)) },
                    tagTone = if (line?.isOver == true) Tone.BAD else Tone.GOOD,
                )
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.net_groceries),
                            value = rs(part("groceries")),
                            valueTone = Tone.GOOD,
                            onClick = { go(Scr.G29) },
                        )
                    },
                    {
                        Line(
                            t(R.string.cooks_helpers_and_rent),
                            value = rs(part("cooking", "serving", "equipment", "fuel", "water")),
                            valueTone = Tone.GOOD,
                            onClick = { go(Scr.C03) },
                        )
                    },
                    if (part("caterer").isPositive)
                        ({ Line(t(R.string.full_service_part), value = rs(part("caterer")), valueTone = Tone.GOOD) })
                    else null,
                    {
                        val rest =
                            total - part("groceries", "cooking", "serving", "equipment", "fuel", "water", "caterer")
                        Line(t(R.string.transport_and_other), value = rs(rest), valueTone = Tone.GOOD)
                    },
                    { Line(t(R.string.together), value = rs(total)) },
                    line
                        ?.committed
                        ?.takeIf { it.isPositive }
                        ?.let { x -> { Line(t(R.string.agreed_not_billed), value = rs(x), valueTone = Tone.WARN) } },
                )
            }
            if (toPost.isPositive)
                block {
                    Note(
                        t(R.string.wages_not_billed, rs(toPost)),
                        Sym.Warning,
                        Tone.WARN,
                        action = { SmallButton(t(R.string.open), { go(Scr.C03) }) },
                    )
                }
            block {
                Panel(gap = 12.dp) {
                    Beside(align = Alignment.Top) {
                        f.NumberBox("n", t(R.string.guests), Modifier.weight(1f))
                        f.MoneyBox(
                            "quote",
                            t(R.string.full_service_price_per_guest),
                            Modifier.weight(1f),
                            hint = t(R.string.optional),
                            last = true,
                        )
                    }
                    if (quote != null && per != null) {
                        val d = quote - per
                        Note(
                            t(
                                if (d.isNegative) R.string.costs_more_than_quote else R.string.saves_against_quote,
                                rs(if (d.isNegative) -d else d),
                                rs((if (d.isNegative) -d else d) * n.toLong()),
                            ),
                            Sym.Calculate,
                            if (d.isNegative) Tone.WARN else Tone.GOOD,
                        )
                    }
                    if (f.isTouched)
                        SmallButton(
                            t(R.string.remember_this),
                            {
                                m.send(f, { shell.say(saved) }) { w, op ->
                                    val x = f.int("n")
                                    val r = m.registry.save(w, "$op:q", Setting(w, "catering.quote", f["quote"]))
                                    if (r is Outcome.Refused || x == null || x == b.wedding.guestsExpected) r
                                    else m.ledger.changeWedding(w, op, b.wedding.copy(guestsExpected = x))
                                }
                            },
                        )
                }
            }
            if (served > 0)
                block {
                    Rows(
                        { Line(t(R.string.plates_served), value = served.toString()) },
                        { Line(t(R.string.per_plate_served), value = rs(total.share(1, served.toLong()))) },
                    )
                }
            if (parts.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.by_kind)) }
                rows(parts.toList().sortedByDescending { it.second.actual.paise }, { it.first?.id ?: "-" }) { (c, s) ->
                    Line(
                        c.label(),
                        if (s.due.isPositive) t(R.string.due_amount, rs(s.due)) else null,
                        value = rs(s.actual),
                        onClick = { go(Scr.S062, c?.id) },
                        below = { Meter((s.actual.basisPointsOf(total) ?: 0) / 10_000f to Tone.DARK) },
                    )
                }
            }
        }
    }
