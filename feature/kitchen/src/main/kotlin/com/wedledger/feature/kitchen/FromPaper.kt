package com.wedledger.feature.kitchen

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.reading.Item
import com.wedledger.core.reading.Reading
import com.wedledger.core.ui.*

/** The grocery item of a line that was read: the one the user chose, or the one whose name sounds alike. */
private fun Kitchen.itemOf(r: Reading, i: Int): Pair<GroceryItem, Int>? =
    r.chosen["g$i"]?.let { id -> item(id)?.let { it to 100 } } ?: guess(r.items[i].name)

@Composable
private fun written(x: Item): String =
    listOf(x.qty.ifBlank { "?" }, MeasureUnit.entries.find { it.name == x.unit }?.let { unit(it) } ?: "")
        .filter { it.isNotBlank() }
        .joinToString(" ")

@Composable
private fun Nothing(scr: Scr, purpose: String) {
    val go = LocalGo.current
    Page(scr, bottom = { MainButton(t(R.string.photograph), { go(Scr.S302, purpose) }, icon = Sym.PhotoCamera) }) {
        block {
            Empty(
                Sym.DocumentScanner,
                t(R.string.nothing_to_check),
                t(R.string.nothing_to_check_note),
                actionIcon = null,
            )
        }
    }
}

/** A cook's list that was photographed. It becomes what the kitchen needs, and never an expense. */
@Composable
internal fun ListReview(arg: String?) =
    WithKitchen(Scr.G07) { b, k ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val p = papers()
        val s =
            p?.scan(arg) ?: p?.scans?.lastOrNull { it.kind == ScanKind.GROCERY_LIST && it.status == ScanStatus.REVIEW }
        if (s == null) Nothing(Scr.G07, "list")
        else {
            val r = remember(s.fields) { s.reading }
            var fix by rememberSaveable { mutableStateOf<Int?>(null) }
            val done = s.status == ScanStatus.POSTED
            val l = r.items.withIndex().filter { !it.value.gone }.map { (i, x) -> Triple(i, x, k.itemOf(r, i)) }
            fun sure(x: Triple<Int, Item, Pair<GroceryItem, Int>?>) =
                x.second.fixed ||
                    x.third != null &&
                        x.third!!.second >= 82 &&
                        x.second.sure >= 60 &&
                        x.second.qty.isNotBlank() &&
                        x.second.unit.isNotBlank()
            val good = l.count(::sure)
            val f = rememberForm("list${s.id}") { mapOf("name" to "", "ceremony" to "") }
            val title = t(R.string.cooks_list)
            fun send() =
                m.send(
                    f,
                    {
                        shell.say(saved)
                        go.instead(Scr.G08)
                    },
                ) { w, op ->
                    m.pantry.addNeeds(
                        w,
                        op,
                        l.map { (_, x, hit) ->
                            val u = MeasureUnit.entries.find { it.name == x.unit }
                            val item = hit?.first
                            val n = x.qty.toBigDecimalOrNull()
                            val size =
                                u?.milli
                                    ?: item?.let { i ->
                                        u?.let { k.packs(i.id).filter { p -> p.unit == u }.singleOrNull()?.milli }
                                    }
                            Need(
                                newId(),
                                w,
                                b.wedding.mode.defaultSide,
                                item?.id,
                                x.name,
                                if (
                                    n != null &&
                                        u != null &&
                                        size != null &&
                                        (u.dimension == null || u.dimension == item?.dimension)
                                )
                                    Qty.of(n, u, size)
                                else null,
                                x.qty,
                                u,
                                f.or("ceremony"),
                                f["name"].ifBlank { title },
                                NeedSource.SCAN,
                                s.id,
                            )
                        },
                        s.id,
                    )
                }
            Page(
                Scr.G07,
                bottom = {
                    if (done)
                        MainButton(
                            t(R.string.what_the_kitchen_needs),
                            { go(Scr.G08) },
                            icon = Sym.FactCheck,
                            kind = Kind.OUTLINE,
                        )
                    else
                        MainButton(
                            t(R.string.take_over_the_list),
                            { send() },
                            icon = Sym.FactCheck,
                            busy = m.busy,
                            enabled = l.isNotEmpty(),
                        )
                },
            ) {
                block {
                    Figure(
                        t(R.string.manual_review_required),
                        t(R.string.lines_n, l.size),
                        t(R.string.list_review_note),
                    )
                }
                block { ClosedNote() }
                if (l.isEmpty())
                    block {
                        Empty(
                            Sym.Checklist,
                            t(R.string.no_lines),
                            t(R.string.no_list_lines_note),
                            t(R.string.type_the_list),
                            Sym.EditNote,
                        ) {
                            go(Scr.G08, "add")
                        }
                    }
                else {
                    block {
                        Rows(
                            {
                                Line(
                                    t(R.string.high_confidence_rows),
                                    value = "$good / ${l.size}",
                                    valueTone = Tone.GOOD,
                                )
                            },
                            {
                                Line(
                                    t(R.string.flagged_for_manual_check),
                                    value = (l.size - good).toString(),
                                    valueTone = if (good == l.size) Tone.GOOD else Tone.WARN,
                                )
                            },
                            {
                                Line(
                                    t(R.string.posting_rule_requirement_only),
                                    tag = t(R.string.no_expense_),
                                    tagTone = Tone.GOOD,
                                )
                            },
                        )
                    }
                    rows(l, { it.first }) { x ->
                        val (i, y, hit) = x
                        Line(
                            hit?.first?.label() ?: y.name,
                            listOfNotNull(
                                    if (hit != null) t(R.string.written_as, y.name)
                                    else t(R.string.not_in_the_catalogue)
                                )
                                .joinToString(" · "),
                            plainSub = true,
                            value = written(y),
                            valueTone = if (y.qty.isBlank()) Tone.BAD else Tone.PLAIN,
                            tag = if (sure(x)) null else t(R.string.please_check),
                            tagTone = Tone.WARN,
                            onClick = if (done) null else ({ fix = i }),
                        )
                    }
                }
                if (!done)
                    block {
                        Panel(gap = 12.dp) {
                            f.Text("name", t(R.string.name_of_the_list), hint = title)
                            f.Pick(
                                "ceremony",
                                t(R.string.ceremony),
                                b.ceremonies.map { Option(it.id, it.label()) },
                                none = t(R.string.whole_wedding),
                            )
                        }
                    }
                block { f.OtherIssues("name", "ceremony") }
                block { m.Refusal() }
                block {
                    Rows({
                        Line(
                            t(R.string.show_the_paper),
                            icon = Sym.Image,
                            iconTone = Tone.SOFT,
                            arrow = true,
                            onClick = { go(Scr.S315, s.id) },
                        )
                    })
                }
            }
            fix?.let { i -> ItemFix(k, s, r, i, m) { fix = null } }
        }
    }

/** Which item a written line means, how much of it, and in which unit. */
@Composable
private fun ItemFix(k: Kitchen, s: Scan, r: Reading, i: Int, m: ScreenModel, onClose: () -> Unit) {
    val go = LocalGo.current
    val x = r.items[i]
    val f =
        rememberForm("fix${s.id}$i") { mapOf("item" to (k.itemOf(r, i)?.first?.id ?: ""), "q" to x.qty, "u" to x.unit) }
    val item = k.item(f.or("item"))
    fun put(y: Item, id: String?) {
        m.send(onDone = { onClose() }) { w, op ->
            m.registry.save(
                w,
                op,
                s.copy(
                    fields =
                        r.copy(
                                items = r.items.mapIndexed { n, z -> if (n == i) y else z },
                                chosen = if (id != null) r.chosen + ("g$i" to id) else r.chosen - "g$i",
                            )
                            .text()
                ),
            )
        }
    }
    Sheet(x.name, onClose) {
        Txt(t(R.string.written_as, x.raw.ifBlank { x.name }), Wl.type.body, Wl.color.soft)
        f.Pick(
            "item",
            t(R.string.item),
            itemOptions(k),
            none = t(R.string.not_in_the_catalogue),
            addText = t(R.string.add_grocery_item),
            onAdd = { go(Scr.G04, "n:${x.name}") },
        )
        Beside(align = Alignment.Top) {
            f.NumberBox("q", t(R.string.quantity), Modifier.weight(1f), "?", decimal = true)
            f.Pick("u", t(R.string.unit), unitOptions(item?.dimension ?: Dimension.WEIGHT), Modifier.weight(1f))
        }
        f.OtherIssues("item", "q", "u")
        MainButton(
            t(R.string.take_over),
            {
                val q = f.number("q")
                if (q == null || q.signum() <= 0) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "q"))
                else if (f["u"].isBlank()) f.issues = listOf(Issue(Problem.REQUIRED, "u"))
                else
                    put(
                        x.copy(qty = q.stripTrailingZeros().toPlainString(), unit = f["u"], fixed = true, sure = 100),
                        f.or("item"),
                    )
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
        LinkText(t(R.string.not_on_the_list_), { put(x.copy(gone = true), null) }, Modifier.fillMaxWidth(), Tone.SOFT)
    }
}

private val SIZE = Regex("""(\d+(?:[.,]\d+)?)\s*(kg|kgs|g|gm|gms|l|ltr|litre|ml|pcs)\b""", RegexOption.IGNORE_CASE)

/**
 * A shop's bill that was photographed. The same form as for typing, filled in; it posts one expense and fills the store
 * in one step.
 */
@Composable
internal fun BillReview(arg: String?) {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.G17)
    val k = kitchen() ?: return Loading(Scr.G17)
    val p = papers() ?: return Loading(Scr.G17)
    val s =
        p.scan(arg)
            ?: p.scans.lastOrNull { it.kind == ScanKind.GROCERY_BILL && it.status == ScanStatus.REVIEW }
            ?: return Nothing(Scr.G17, "bill")
    val r = remember(s.fields) { s.reading }
    val links = remember(s.fields, b, p) { Links.of(s, r, b, p) }
    val items = r.items.filter { !it.gone }
    val hits = items.map { x -> k.itemOf(r, r.items.indexOf(x)) }
    fun v(n: String) = r.value(n)
    val twin = links.twins.firstOrNull { it.sure >= 78 }
    val start =
        remember(s.id) {
            buildMap {
                put("vendor", links.vendor?.id ?: links.vendors.firstOrNull()?.takeIf { it.sure >= 80 }?.id ?: "")
                put("invoice", v("invoice"))
                Links.date(r)?.let { put("date", it.toString()) }
                put("discount", v("less"))
                put("tax", v("tax"))
                put("freight", v("freight"))
                put("printed", v("total"))
                put("document", s.documentIds.firstOrNull().orEmpty())
                put("n", items.size.toString())
                items.forEachIndexed { i, x ->
                    val hit = hits[i]?.first
                    val u =
                        MeasureUnit.entries.find { it.name == x.unit }
                            ?: hit?.let { MeasureUnit.baseOf(it.dimension) }
                            ?: MeasureUnit.KILOGRAM
                    put("w$i", x.name)
                    put("i$i", hit?.id.orEmpty())
                    put("a$i", x.qty)
                    put("u$i", u.name)
                    put("r$i", x.rate)
                    put("t$i", x.amount)
                    if (u.isPackage && hit != null)
                        SIZE.find(x.name)?.let { z ->
                            val unit =
                                when (z.groupValues[2].lowercase().first()) {
                                    'k' -> MeasureUnit.KILOGRAM
                                    'g' -> MeasureUnit.GRAM
                                    'l' -> MeasureUnit.LITRE
                                    'm' -> MeasureUnit.MILLILITRE
                                    else -> MeasureUnit.PIECE
                                }
                            if (unit.dimension == hit.dimension) {
                                put("size$i", z.groupValues[1].replace(',', '.'))
                                put("in$i", unit.name)
                            }
                        }
                            ?: k.packs(hit.id)
                                .filter { it.unit == u }
                                .singleOrNull()
                                ?.let { z ->
                                    val base = MeasureUnit.baseOf(hit.dimension)
                                    put("size$i", Qty(z.milli).inUnitsOf(base.milli!!).toPlainString())
                                    put("in$i", base.name)
                                }
                }
            }
        }
    if (s.status == ScanStatus.POSTED) return LaunchedEffect(s.id) { go.instead(Scr.G15, "p:${s.resultId}") }
    InvoiceForm(
        Scr.G17,
        s.id,
        start,
        title = { total, open ->
            Figure(
                t(R.string.confidence_and_impact),
                rs(total),
                t(R.string.bill_review_note),
                tag = if (open > 0) t(R.string.still_open_n, open) else t(R.string.ready),
                tagTone = if (open > 0) Tone.WARN else Tone.GOOD,
            )
        },
        scanId = s.id,
        extra = {
            if (twin != null)
                block {
                    Note(
                        t(R.string.maybe_entered_already, twin.title, rs(twin.amount), dayMonth(twin.date)),
                        Sym.ContentCopy,
                        Tone.WARN,
                        action = {
                            SmallButton(t(R.string.compare), { go(Scr.S330, "${s.id}:${twin.kind}:${twin.id}") })
                        },
                    )
                }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.matched_catalogue_items),
                            value = "${hits.count { it != null }} / ${items.size}",
                            valueTone = if (hits.all { it != null }) Tone.GOOD else Tone.WARN,
                        )
                    },
                    {
                        Line(
                            t(R.string.duplicate_bill_check),
                            tag = t(if (twin == null) R.string.clear_ else R.string.please_check),
                            tagTone = if (twin == null) Tone.GOOD else Tone.WARN,
                        )
                    },
                    {
                        Line(
                            t(R.string.vendor_and_gst_number),
                            v("vendor").ifBlank { t(R.string.not_found_on_paper) },
                            plainSub = true,
                            arrow = true,
                            onClick = { go(Scr.S313, s.id) },
                        )
                    },
                    {
                        Line(
                            t(R.string.show_the_paper),
                            icon = Sym.Image,
                            iconTone = Tone.SOFT,
                            arrow = true,
                            onClick = { go(Scr.S315, s.id) },
                        )
                    },
                )
            }
        },
    )
}
