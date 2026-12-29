package com.wedledger.feature.documents

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wedledger.core.data.Catalogue
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.reporting.Choice
import com.wedledger.core.reporting.ReportKind
import com.wedledger.core.ui.*
import java.time.YearMonth

fun Screens.documents() {
    vault()
    screen(Scr.S271) { Hub() }
    screen(Scr.S272) { Variance() }
    screen(Scr.S273) { ByCategory() }
    screen(Scr.S274) { ByCeremony() }
    screen(Scr.S275) { TaxReport() }
    screen(Scr.S276) { CashOrDigital() }
    screen(Scr.S277) { Inflows() }
    screen(Scr.S278) { Compliance() }
    screen(Scr.S284) { Generator(it) }
    screen(Scr.S285) { AuditorPack() }
}

@Composable private fun month(m: YearMonth) = Format.date(m.atDay(1), LocalLang.current).substringAfter(' ')

@Composable
private fun Hub() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S271)
    val p = papers()
    val over =
        b.byCategory
            .filter { it.cap != null }
            .let { l -> l.sumMoney { it.sum.actual + it.committed } - l.sumMoney { it.cap!! } }
    val spent = b.expenses.groupBy { YearMonth.from(it.date) }.mapValues { (_, l) -> l.sumMoney(b::net) }
    val months =
        if (spent.isEmpty()) emptyList()
        else
            generateSequence(spent.keys.min()) { it.plusMonths(1) }
                .takeWhile { it <= spent.keys.max() }
                .toList()
                .takeLast(12)
    Page(Scr.S271, bottom = { MainButton(t(R.string.make_a_file), { go(Scr.S284, "all") }, icon = Sym.PictureAsPdf) }) {
        block {
            Figure(
                t(R.string.financial_and_compliance_reports),
                (ReportKind.entries.size - 1).toString(),
                t(R.string.reports_note),
                unit = t(R.string.reports),
            )
        }
        if (months.size > 1)
            block {
                Panel {
                    Caps(t(R.string.spent_by_month))
                    Columns(
                        months.map { (spent[it] ?: Money.ZERO).paise.coerceAtLeast(0) },
                        months.map { month(it) },
                        months.map { rs(spent[it] ?: Money.ZERO) },
                    )
                }
            }
        block {
            Rows(
                {
                    Line(
                        t(R.string.budget_vs_actual_variance),
                        value = if (b.caps.isZero) null else rs(over, true),
                        valueTone = if (over.isPositive) Tone.BAD else Tone.GOOD,
                        arrow = true,
                        onClick = { go(Scr.S272) },
                    )
                },
                {
                    Line(
                        t(R.string.category_spend_breakdown),
                        value = rs(b.total.actual),
                        arrow = true,
                        onClick = { go(Scr.S273) },
                    )
                },
                { Line(t(R.string.report_ceremonies), arrow = true, onClick = { go(Scr.S274) }) },
                {
                    Line(
                        t(R.string.vendors_and_gst),
                        value = rs(b.taxRecorded),
                        arrow = true,
                        onClick = { go(Scr.S275) },
                    )
                },
                { Line(t(R.string.cash_and_digital), arrow = true, onClick = { go(Scr.S276) }) },
                {
                    Line(
                        t(R.string.gifts_and_contributions),
                        value = rs(b.giftMoney + b.contributed),
                        arrow = true,
                        onClick = { go(Scr.S277) },
                    )
                },
                { Line(t(R.string.large_cash_amounts), arrow = true, onClick = { go(Scr.S278) }) },
            )
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.encrypted_document_vault),
                        value = t(R.string.files_n, p?.documents?.size ?: 0),
                        icon = Sym.FolderShared,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S279) },
                    )
                },
                {
                    Line(
                        t(R.string.for_the_accountant),
                        icon = Sym.WorkHistory,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S285) },
                    )
                },
            )
        }
    }
}

@Composable
private fun Variance() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S272)
    val l =
        b.byCategory
            .filter { it.cap != null || it.sum.actual.isPositive || it.committed.isPositive }
            .map { x -> x to (x.sum.actual + x.committed) }
            .sortedByDescending { (x, v) -> x.cap?.let { (v - it).paise } ?: Long.MIN_VALUE }
    val capped = l.filter { it.first.cap != null }
    val plan = capped.sumMoney { it.first.cap!! }
    val used = capped.sumMoney { it.second }
    val diff = used - plan
    val most = l.maxOfOrNull { (x, v) -> maxOf(v.paise, x.cap?.paise ?: 0) } ?: 1
    Page(
        Scr.S272,
        bottom = { MainButton(t(R.string.make_a_file), { go(Scr.S284, "k:VARIANCE") }, icon = Sym.PictureAsPdf) },
    ) {
        block {
            Figure(
                t(R.string.net_budget_variance),
                if (capped.isEmpty()) "—" else rs(diff, true),
                if (capped.isEmpty()) t(R.string.no_caps_yet)
                else t(R.string.planned_and_committed, rs(plan), rs(used)),
                tag = if (capped.isEmpty()) null else t(if (diff.isPositive) R.string.over_cap else R.string.under_cap),
                tagTone = if (diff.isPositive) Tone.BAD else Tone.GOOD,
                tone = if (diff.isPositive) Tone.BAD else Tone.PLAIN,
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.BarChart,
                    t(R.string.nothing_here_yet),
                    t(R.string.no_caps_yet),
                    t(R.string.set_caps),
                    Sym.Savings,
                ) {
                    go(Scr.S063)
                }
            }
        else
            rows(l, { it.first.category.id }) { (x, v) ->
                val d = x.cap?.let { v - it }
                Line(
                    x.category.label(),
                    x.cap?.let { t(R.string.used_of_cap, rs(v), rs(it)) } ?: t(R.string.spent_no_cap, rs(v)),
                    plainSub = true,
                    value = d?.let { rs(it, true) } ?: "—",
                    valueTone = if (d == null) Tone.SOFT else if (d.isPositive) Tone.BAD else Tone.GOOD,
                    onClick = { go(Scr.S062, x.category.id) },
                    below = {
                        LimitBar(
                            v.paise,
                            x.cap?.paise,
                            most,
                            x.category.label() + ": " + rs(v) + (x.cap?.let { " / " + rs(it) } ?: ""),
                        )
                    },
                )
            }
        if (l.isNotEmpty()) block { Txt(t(R.string.the_line_is_the_cap), Wl.type.label, Wl.color.soft) }
    }
}

@Composable
private fun ByCategory() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S273)
    val l =
        b.byCategory
            .filter { it.sum.actual.isPositive && it.category.nature == Nature.OPERATIONAL }
            .sortedByDescending { it.sum.actual.paise }
    val sum = b.total.actual
    val most = l.firstOrNull()?.sum?.actual?.paise ?: 1
    Page(
        Scr.S273,
        bottom = { MainButton(t(R.string.make_a_file), { go(Scr.S284, "k:CATEGORIES") }, icon = Sym.PictureAsPdf) },
    ) {
        block { Figure(t(R.string.total_operational_spend), rs(sum), t(R.string.without_gifts_and_mahr)) }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.PieChart,
                    t(R.string.no_expenses_yet),
                    t(R.string.no_expenses_note),
                    t(R.string.add_expense),
                ) {
                    go(Scr.S081)
                }
            }
        else
            rows(l, { it.category.id }) { x ->
                Line(
                    x.category.label(),
                    t(R.string.share_of_all, share(x.sum.actual.basisPointsOf(sum))),
                    plainSub = true,
                    value = rs(x.sum.actual),
                    onClick = { go(Scr.S062, x.category.id) },
                    below = { LimitBar(x.sum.actual.paise, null, most, x.category.label() + ": " + rs(x.sum.actual)) },
                )
            }
        if (b.donations.actual.isPositive)
            block {
                Rows({
                    Line(
                        t(R.string.donations),
                        t(R.string.shown_apart),
                        plainSub = true,
                        value = rs(b.donations.actual),
                    )
                })
            }
    }
}

@Composable
private fun ByCeremony() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S274)
    val l = b.byCeremony.filter { it.ceremony != null || it.sum.actual.isPositive }
    val most = l.maxOfOrNull { maxOf(it.sum.actual.paise, it.ceremony?.budget?.paise ?: 0) } ?: 1
    Page(
        Scr.S274,
        bottom = { MainButton(t(R.string.make_a_file), { go(Scr.S284, "k:CEREMONIES") }, icon = Sym.PictureAsPdf) },
    ) {
        block {
            Figure(
                t(R.string.spend_across_custom_ceremonies),
                rs(l.sumMoney { it.sum.actual }),
                t(R.string.ceremony_report_note, l.count { it.ceremony != null }),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Event,
                    t(R.string.no_ceremonies_yet),
                    t(R.string.no_ceremonies_note),
                    t(R.string.choose_wedding_traditions),
                    Sym.Tune,
                ) {
                    go(Scr.S341)
                }
            }
        else
            rows(l, { it.ceremony?.id ?: "-" }) { x ->
                val c = x.ceremony
                Line(
                    c.label(),
                    listOfNotNull(c?.date?.let { day(it) }, c?.budget?.let { t(R.string.budget_of, rs(it)) })
                        .joinToString(" · ")
                        .ifBlank { t(R.string.not_for_one_ceremony) },
                    plainSub = true,
                    value = rs(x.sum.actual),
                    valueTone = if (x.left?.isNegative == true) Tone.BAD else Tone.PLAIN,
                    onClick = c?.let { { go(Scr.S047, it.id) } },
                    below = {
                        LimitBar(x.sum.actual.paise, c?.budget?.paise, most, c.label() + ": " + rs(x.sum.actual))
                    },
                )
            }
    }
}

@Composable
private fun TaxReport() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S275)
    val by = b.byTaxRate
    val v = b.byVendor.filter { it.billed.isPositive }.sortedByDescending { it.billed.paise }
    val tax =
        b.expenses.filter { it.tax != null }.groupBy { it.vendorId }.mapValues { (_, l) -> l.sumMoney { it.tax!! } }
    val missing = v.count { tax[it.vendor.id]?.isPositive == true && it.vendor.gstin.isBlank() }
    Page(
        Scr.S275,
        bottom = { MainButton(t(R.string.make_a_file), { go(Scr.S284, "vendors") }, icon = Sym.PictureAsPdf) },
    ) {
        block { Figure(t(R.string.gst_on_vendor_invoices), rs(b.taxRecorded), t(R.string.gst_report_note)) }
        if (by.isNotEmpty())
            block {
                Rows(
                    *by.map { (r, x) ->
                            @Composable {
                                Line(t(R.string.gst_at, pct(r)), t(R.string.bills_n, x.second), value = rs(x.first))
                            }
                        }
                        .toTypedArray()
                )
            }
        if (missing > 0) block { Note(t(R.string.gstin_missing_n, missing), Sym.Warning, Tone.WARN) }
        if (v.isEmpty())
            block { Empty(Sym.Receipt, t(R.string.no_bills_yet), t(R.string.no_expenses_note), actionIcon = null) }
        else {
            block(gap = 8) { SectionTitle(t(R.string.vendors)) }
            rows(v, { it.vendor.id }) { x ->
                Line(
                    x.vendor.name,
                    listOfNotNull(
                            x.vendor.gstin.ifBlank { null }?.let { "GSTIN $it" },
                            tax[x.vendor.id]?.takeIf { it.isPositive }?.let { "GST " + rs(it) },
                        )
                        .joinToString(" · ")
                        .ifBlank { t(R.string.without_gst) },
                    value = rs(x.billed),
                    tag = if (x.due.isPositive) t(R.string.due_amount, rs(x.due)) else null,
                    tagTone = Tone.WARN,
                    plainTag = true,
                    onClick = { go(Scr.S119, x.vendor.id) },
                )
            }
        }
    }
}

/** Three shades of one grey, darkest for what leaves the best trail. Names and amounts stand in the rows. */
@Composable
private fun CashOrDigital() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S276)
    val l = b.counted
    fun of(vararg m: Method) = l.filter { it.method in m }.sumMoney { it.amount }
    val parts =
        listOf(
            R.string.bank_and_cheque to of(Method.BANK, Method.CHEQUE, Method.DRAFT),
            R.string.upi_and_card to of(Method.UPI, Method.CARD),
            R.string.cash_and_other to of(Method.CASH, Method.OTHER),
        )
    val sum = parts.sumMoney { it.second }
    val digital = parts[0].second + parts[1].second
    val noProof = l.filter { it.method == Method.CASH && it.documentId == null && it.ackBy.isBlank() }
    Page(
        Scr.S276,
        bottom = { MainButton(t(R.string.make_a_file), { go(Scr.S284, "k:PAYMENTS") }, icon = Sym.PictureAsPdf) },
    ) {
        block {
            Figure(
                t(R.string.digital_traceability_ratio),
                if (sum.isZero) "—" else share(digital.basisPointsOf(sum)),
                t(R.string.digital_and_cash, rs(digital), rs(parts[2].second)),
            ) {
                Parts(parts.map { it.second.paise }, parts.map { t(it.first) + " " + rs(it.second) }.joinToString(", "))
            }
        }
        block {
            Rows(
                *parts
                    .mapIndexed { i, (n, v) ->
                        @Composable {
                            Line(
                                t(n),
                                if (sum.isZero) null else share(v.basisPointsOf(sum)),
                                value = rs(v),
                                leading = { Swatch(i) },
                            )
                        }
                    }
                    .toTypedArray()
            )
        }
        if (noProof.isNotEmpty())
            block {
                Note(
                    t(R.string.cash_without_proof, noProof.size, rs(noProof.sumMoney { it.amount })),
                    Sym.Info,
                    Tone.WARN,
                    action = { SmallButton(t(R.string.open), { go(Scr.S109) }) },
                )
            }
        val accounts = b.byAccount.filter { !it.moneyOut.isZero || !it.moneyIn.isZero }
        if (accounts.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.by_account)) }
            rows(accounts, { it.account.id }) { a ->
                Line(
                    a.account.name,
                    t(R.string.in_and_out, rs(a.moneyIn), rs(a.moneyOut)),
                    plainSub = true,
                    value = rs(a.balance),
                    valueTone = if (a.balance.isNegative) Tone.BAD else Tone.PLAIN,
                )
            }
        }
    }
}

@Composable
private fun Inflows() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S277)
    val things = b.giftObjects.size
    val given = b.gifts.filter { it.direction == Direction.GIVEN }
    Page(
        Scr.S277,
        bottom = { MainButton(t(R.string.make_a_file), { go(Scr.S284, "k:GIFTS") }, icon = Sym.PictureAsPdf) },
    ) {
        block { Figure(t(R.string.segregated_inflows), rs(b.contributed + b.giftMoney), t(R.string.inflows_note)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.family_funding_contributions),
                        if (b.pledgedOpen.isPositive) t(R.string.still_promised_amount, rs(b.pledgedOpen)) else null,
                        value = rs(b.contributed),
                        valueTone = Tone.GOOD,
                        onClick = { go(Scr.S230) },
                    )
                },
                {
                    Line(
                        t(R.string.cash_and_upi_gifts_received),
                        value = rs(b.giftMoney),
                        valueTone = Tone.GOOD,
                        onClick = { go(Scr.S222) },
                    )
                },
                {
                    Line(
                        t(R.string.physical_gifts_catalogued),
                        value = t(R.string.items_n, things),
                        onClick = { go(Scr.S228) },
                    )
                },
                {
                    Line(
                        t(R.string.gifts_you_gave),
                        value = rs(given.sumMoney { it.value ?: Money.ZERO }),
                        onClick = { go(Scr.S223) },
                    )
                },
            )
        }
        block { Note(t(R.string.kept_apart_note)) }
    }
}

/**
 * Indian law limits cash: nobody may take two lakh or more in cash for one occasion, and jewellers ask for a PAN from
 * two lakh on. The app only counts; it isn't legal advice.
 */
@Composable
private fun Compliance() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S278)
    val p = papers() ?: return Loading(Scr.S278)
    val limit = 200_000.rupees
    val cash = b.counted.filter { it.method == Method.CASH }
    val to =
        cash
            .groupBy { it.vendorId ?: it.payee.trim().lowercase() }
            .values
            .map { l -> (b.vendor(l.first().vendorId)?.name ?: l.first().payee) to l.sumMoney { it.amount } }
            .sortedByDescending { it.second.paise }
    val from =
        b.gifts
            .filter { it.direction == Direction.RECEIVED && it.kind == GiftKind.CASH && it.value != null }
            .groupBy { it.householdId ?: it.person.trim().lowercase() }
            .values
            .filter { l -> l.first().person.isNotBlank() }
            .map { l -> l.first().person to l.sumMoney { it.value!! } }
            .sortedByDescending { it.second.paise }
    val big = to.filter { it.second >= limit } + from.filter { it.second >= limit }
    val gifts = b.gifts.filter { it.direction == Direction.RECEIVED && (it.value ?: Money.ZERO) >= 50_000.rupees }
    val gold =
        b.expenses.filter {
            b.rootOf(it.categoryId)?.id == Catalogue.categoryId(b.wedding.id, "jewellery") && b.net(it) >= limit
        }
    fun pan(e: Expense) = p.flag("pan.${e.id}", false)
    val fine = big.isEmpty() && gold.all(::pan)
    Page(Scr.S278, bottom = { MainButton(t(R.string.for_the_accountant), { go(Scr.S285) }, icon = Sym.WorkHistory) }) {
        block {
            Figure(
                t(R.string.cash_limits),
                t(if (fine) R.string.nothing_stands_out else R.string.look_at_this),
                t(R.string.compliance_note),
                tone = if (fine) Tone.GOOD else Tone.WARN,
            )
        }
        if (big.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.two_lakh_in_cash)) }
            rows(big, { "b" + it.first }) { (n, v) ->
                Line(n, t(R.string.in_cash_altogether), plainSub = true, value = rs(v), valueTone = Tone.BAD)
            }
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.most_cash_to_one_payee),
                        to.firstOrNull()?.first,
                        value = to.firstOrNull()?.second?.let { rs(it) } ?: "—",
                    )
                },
                {
                    Line(
                        t(R.string.most_cash_from_one_guest),
                        from.firstOrNull()?.first,
                        value = from.firstOrNull()?.second?.let { rs(it) } ?: "—",
                    )
                },
                {
                    Line(
                        t(R.string.gifts_from_fifty_thousand),
                        value = gifts.size.toString(),
                        onClick = { go(Scr.S222) },
                    )
                },
            )
        }
        if (gold.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.pan_given_to_jeweller)) }
            rows(gold, { it.id }) { e ->
                CheckLine(
                    e.title,
                    pan(e),
                    { on ->
                        m.send { w, op -> m.registry.save(w, op, Setting(w, "pan.${e.id}", if (on) "1" else "0")) }
                    },
                    rs(b.net(e)),
                    strike = false,
                )
            }
        }
        block { m.Refusal() }
        block { Note(t(R.string.not_legal_advice), Sym.Info) }
    }
}

/** What goes into the file, in which language and form. [arg] names a bundle, or one report as k:NAME. */
@Composable
private fun Generator(arg: String?) {
    val go = LocalGo.current
    val x = exports()
    val b = books() ?: return Loading(Scr.S284)
    val p = papers() ?: return Loading(Scr.S284)
    val lang = LocalLang.current
    val flags = arg?.takeIf { it.startsWith("statement:") }?.drop(10)
    val first =
        when {
            arg == null -> listOf(ReportKind.SUMMARY)
            arg.startsWith("k:") -> ReportKind.entries.filter { it.name == arg.drop(2) }
            flags != null -> ReportKind.BUNDLES.getValue("statement")
            else -> ReportKind.BUNDLES[arg] ?: listOf(ReportKind.SUMMARY)
        }
    val f =
        rememberForm("gen$arg") {
            mapOf(
                "kinds" to first.joinToString(",") { it.name },
                "file" to if (arg == "csv") "CSV" else "PDF",
                "lang" to lang.name,
                "refs" to if (flags == null || flags.getOrNull(1) == '1') "1" else "0",
                "totals" to if (flags == null || flags.getOrNull(0) == '1') "1" else "0",
                "mahr" to "0",
            )
        }
    val kinds = f["kinds"].split(',').mapNotNull { n -> ReportKind.entries.find { it.name == n } }
    val file = f.enum("file", FileKind.PDF)
    var made by rememberSaveable { mutableStateOf<String?>(null) }
    val doc = p.document(made)
    val hasMahr = p.mahr != null
    fun toggle(k: ReportKind) {
        f["kinds"] =
            (if (k in kinds) kinds - k else ReportKind.entries.filter { it in kinds || it == k }).joinToString(",") {
                it.name
            }
        made = null
    }
    Page(
        Scr.S284,
        bottom = {
            MainButton(
                t(R.string.create),
                {
                    x.make(
                        kinds + if (f.flag("mahr") && hasMahr) listOf(ReportKind.MAHR) else emptyList(),
                        file,
                        when (f["lang"]) {
                            "EN" -> listOf(Lang.EN)
                            "HI" -> listOf(Lang.HI)
                            else -> Lang.entries
                        },
                        Choice(f.flag("refs"), f.flag("totals"), f.flag("mahr")),
                    ) {
                        made = it
                    }
                },
                icon = Sym.PictureAsPdf,
                busy = x.busy,
                enabled = kinds.isNotEmpty() || f.flag("mahr"),
            )
        },
    ) {
        block {
            Figure(
                t(R.string.offline_report_compiler),
                file.name,
                t(R.string.generator_note),
                unit =
                    when (f["lang"]) {
                        "EN" -> "English"
                        "HI" -> "हिन्दी"
                        else -> "English + हिन्दी"
                    },
            )
        }
        if (x.wrong.isNotEmpty())
            block { Note(t(R.string.sums_differ, x.wrong.joinToString(", ")), Sym.Error, Tone.BAD) }
        x.failed?.let { e ->
            block { Note(t(R.string.file_failed) + if (e.isBlank()) "" else " ($e)", Sym.Error, Tone.BAD) }
        }
        if (doc != null) block { Made(doc) }
        block {
            Panel(gap = 12.dp) {
                Caps(t(R.string.format))
                Chips {
                    listOf(FileKind.PDF, FileKind.XLSX, FileKind.CSV).forEach { k ->
                        Chip(
                            k.name,
                            file == k,
                            {
                                f["file"] = k.name
                                made = null
                            },
                        )
                    }
                }
                Caps(t(R.string.language))
                Chips {
                    Chip(
                        "English",
                        f["lang"] == "EN",
                        {
                            f["lang"] = "EN"
                            made = null
                        },
                    )
                    Chip(
                        "हिन्दी",
                        f["lang"] == "HI",
                        {
                            f["lang"] = "HI"
                            made = null
                        },
                    )
                    Chip(
                        t(R.string.both_),
                        f["lang"] == "BOTH",
                        {
                            f["lang"] = "BOTH"
                            made = null
                        },
                    )
                }
            }
        }
        block(gap = 8) {
            SectionTitle(
                t(R.string.what_goes_in),
                t(if (kinds.size > 5) R.string.none else R.string.all),
                {
                    f["kinds"] =
                        if (kinds.size > 5) "" else ReportKind.BUNDLES.getValue("all").joinToString(",") { it.name }
                    made = null
                },
            )
        }
        rows(ReportKind.entries.filter { it != ReportKind.MAHR }, { it.name }) { k ->
            CheckLine(t(k.title), k in kinds, { toggle(k) }, strike = false)
        }
        block {
            Rows(
                {
                    SwitchLine(
                        t(R.string.with_references),
                        f.flag("refs"),
                        {
                            f["refs"] = it
                            made = null
                        },
                        t(R.string.with_references_note),
                    )
                },
                {
                    SwitchLine(
                        t(R.string.with_totals),
                        f.flag("totals"),
                        {
                            f["totals"] = it
                            made = null
                        },
                    )
                },
                if (hasMahr)
                    ({
                        SwitchLine(
                            t(R.string.private_mahr_page),
                            f.flag("mahr"),
                            {
                                f["mahr"] = it
                                made = null
                            },
                            t(R.string.mahr_is_private),
                        )
                    })
                else null,
            )
        }
        block { Note(t(R.string.files_stay_encrypted), Sym.ShieldLock) }
    }
}

/** A finished file and what can be done with it. */
@Composable
internal fun Made(d: Document) {
    val go = LocalGo.current
    val a = LocalActions.current
    val x = exports()
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val failed = t(R.string.file_failed)
    val context = LocalContext.current
    val save =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(d.mime)) { u ->
            if (u != null) x.save(d, u) { ok -> shell.say(if (ok) saved else failed) }
        }
    Panel(tone = Tone.GOOD, gap = 12.dp) {
        Beside {
            Icon(Sym.CheckCircle, 20.dp, Wl.color.onGoodBox)
            Column(Modifier.weight(1f)) {
                Txt(d.title, Wl.type.labelL, Wl.color.onGoodBox)
                Txt(Actions.size(d.bytes), Wl.type.label, Wl.color.onGoodBox)
            }
        }
        Chips {
            SmallButton(t(R.string.look), { go(Scr.S279, d.id) }, kind = Kind.DARK)
            SmallButton(
                t(R.string.save_as),
                {
                    a.leavingForPicker()
                    save.launch(d.title)
                },
                kind = Kind.OUTLINE,
            )
            SmallButton(t(R.string.share_), { a.share(d) }, kind = Kind.OUTLINE)
            if (d.mime == FileKind.PDF.mime)
                SmallButton(
                    t(R.string.print_),
                    {
                        a.leavingForPicker()
                        x.print(context, d)
                    },
                    kind = Kind.OUTLINE,
                )
        }
    }
}

@Composable
private fun AuditorPack() {
    val go = LocalGo.current
    val x = exports()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S285)
    val p = papers() ?: return Loading(Scr.S285)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val failed = t(R.string.file_failed)
    val all = b.counted.size
    val sure = b.counted.count { it.status == PaymentStatus.CLEARED }
    val bills = b.expenses.count { it.documentId != null || p.of("expense", it.id).isNotEmpty() }
    val f = rememberForm("audit") { mapOf("lang" to "EN", "refs" to "1") }
    val langs =
        when (f["lang"]) {
            "EN" -> listOf(Lang.EN)
            "HI" -> listOf(Lang.HI)
            else -> Lang.entries
        }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FileKind.ZIP.mime)) { u ->
            if (u != null) x.bundle(u, langs, Choice(f.flag("refs"))) { ok -> shell.say(if (ok) saved else failed) }
        }
    val name = t(R.string.for_the_accountant)
    Page(
        Scr.S285,
        bottom = {
            MainButton(
                t(R.string.save_bundle),
                {
                    a.leavingForPicker()
                    pick.launch("$name ${b.today}.zip")
                },
                icon = Sym.WorkHistory,
                busy = x.busy,
            )
        },
    ) {
        block {
            Figure(
                t(R.string.chartered_accountant_bundle),
                if (all == 0) "—" else share(sure * 10_000 / all),
                t(R.string.bundle_note),
                unit = t(R.string.checked_),
            )
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.payments_checked),
                        value = "$sure / $all",
                        valueTone = if (sure == all) Tone.GOOD else Tone.WARN,
                        onClick = { go(Scr.S099) },
                    )
                },
                {
                    Line(
                        t(R.string.bills_with_a_paper),
                        value = "$bills / ${b.expenses.size}",
                        valueTone = if (bills == b.expenses.size) Tone.GOOD else Tone.WARN,
                        onClick = { go(Scr.S181) },
                    )
                },
                {
                    Line(
                        t(R.string.the_books_add_up),
                        tag = t(if (b.isSound) R.string.verified else R.string.doesnt_add),
                        tagTone = if (b.isSound) Tone.GOOD else Tone.BAD,
                        onClick = { go(Scr.S099) },
                    )
                },
            )
        }
        block {
            Panel(gap = 12.dp) {
                Caps(t(R.string.language))
                Chips {
                    Chip("English", f["lang"] == "EN", { f["lang"] = "EN" })
                    Chip("हिन्दी", f["lang"] == "HI", { f["lang"] = "HI" })
                    Chip(t(R.string.both_), f["lang"] == "BOTH", { f["lang"] = "BOTH" })
                }
            }
        }
        block {
            Rows({
                SwitchLine(
                    t(R.string.with_references),
                    f.flag("refs"),
                    { f["refs"] = it },
                    t(R.string.with_references_note),
                )
            })
        }
        block { Note(t(R.string.bundle_is_readable), Sym.Warning, Tone.WARN) }
        if (x.failed != null) block { Note(t(R.string.file_failed), Sym.Error, Tone.BAD) }
    }
}
