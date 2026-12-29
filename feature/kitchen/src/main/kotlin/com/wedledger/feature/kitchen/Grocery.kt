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
import com.wedledger.core.common.Problem
import com.wedledger.core.data.Catalogue
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

fun Screens.kitchen() {
    screen(Scr.G01) { Dashboard() }
    screen(Scr.G02) { Items(it) }
    screen(Scr.G03) { Groups() }
    screen(Scr.G04) { ItemForm(it) }
    screen(Scr.G05) { ItemDetail(it) }
    screen(Scr.G06) { ListCamera() }
    screen(Scr.G08) { Needs() }
    screen(Scr.G09) { Shopping() }
    screen(Scr.G10) { Quantities() }
    screen(Scr.G11) { Budget() }
    purchases()
    stock()
    cooking()
    catering()
}

/** Everything a grocery screen needs, or the frame while it loads. */
@Composable
internal fun WithKitchen(scr: Scr, content: @Composable (Books, Kitchen) -> Unit) {
    val b = books() ?: return Loading(scr)
    val k = kitchen() ?: return Loading(scr)
    content(b, k)
}

internal fun Books.groceryBills() = expenses.filter { it.source == Source.GROCERY }

internal fun Books.groceryNet() = groceryBills().sumMoney(::net)

internal fun Books.groceryGross() = groceryBills().sumMoney { it.amount }

@Composable internal fun q(x: Qty?, i: GroceryItem) = qty(x, i.dimension)

/** The units an item can be bought in: those of its kind, and the packages, for which a size is needed. */
internal fun unitsOf(d: Dimension) =
    MeasureUnit.entries.filter { it.dimension == d } + MeasureUnit.entries.filter { it.isPackage }

@Composable
internal fun unitOptions(d: Dimension, packages: Boolean = true) =
    unitsOf(d).filter { packages || !it.isPackage }.map { Option(it.name, unit(it)) }

@Composable
private fun Dashboard() =
    WithKitchen(Scr.G01) { b, k ->
        val go = LocalGo.current
        val gross = b.groceryGross()
        val due = b.byVendor.filter { it.vendor.kind == VendorKind.SUPPLIER }.sumMoney { it.billDue }
        Page(
            Scr.G01,
            bottom = { MainButton(t(R.string.add_grocery_purchase), { go(Scr.G14) }, icon = Sym.AddShoppingCart) },
        ) {
            block {
                Figure(
                    t(R.string.ration_and_kirana_overview),
                    rs(gross),
                    t(R.string.estimated_requirement_vs_actual_purchases_vs_stock_consumption),
                )
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.estimated_requirement_not_expense),
                            if (k.withoutEstimate > 0) t(R.string.without_price_n, k.withoutEstimate) else null,
                            value = rs(k.estimated),
                            valueTone = Tone.SOFT,
                            plainSub = true,
                            onClick = { go(Scr.G08) },
                        )
                    },
                    {
                        Line(
                            t(R.string.actual_purchases_posted),
                            value = rs(gross),
                            valueTone = Tone.GOOD,
                            onClick = { go(Scr.G18) },
                        )
                    },
                    {
                        Line(
                            t(R.string.current_stock_value_in_store),
                            value = rs(k.stockValue),
                            valueTone = Tone.GOOD,
                            onClick = { go(Scr.G21) },
                        )
                    },
                    {
                        Line(
                            t(R.string.open_udhaar),
                            value = rs(due),
                            valueTone = if (due.isPositive) Tone.WARN else Tone.GOOD,
                            onClick = { go(Scr.G12) },
                        )
                    },
                )
            }
            if (k.low.isNotEmpty() || k.pendingLines.isNotEmpty())
                block {
                    Note(
                        listOfNotNull(
                                k.low.size.takeIf { it > 0 }?.let { t(R.string.low_items_n, it) },
                                k.pendingLines.size.takeIf { it > 0 }?.let { t(R.string.deliveries_open_n, it) },
                            )
                            .joinToString(" · "),
                        Sym.Warning,
                        Tone.WARN,
                        action = { SmallButton(t(R.string.open), { go(Scr.X06) }) },
                    )
                }
            val menu =
                listOf(
                    R.string.plan to
                        listOf(
                            Triple(Sym.Inventory2, R.string.grocery_catalogue, Scr.G02),
                            Triple(Sym.Folder, R.string.grocery_groups, Scr.G03),
                            Triple(Sym.PhotoCamera, R.string.cooks_list_by_photo, Scr.G06),
                            Triple(Sym.FactCheck, R.string.what_the_kitchen_needs, Scr.G08),
                            Triple(Sym.Checklist, R.string.shopping_checklist, Scr.G09),
                            Triple(Sym.Calculate, R.string.quantity_calculator, Scr.G10),
                            Triple(Sym.Savings, R.string.grocery_budget, Scr.G11),
                        ),
                    R.string.buy to
                        listOf(
                            Triple(Sym.Storefront, R.string.suppliers, Scr.G12),
                            Triple(Sym.CompareArrows, R.string.compare_rates, Scr.G13),
                            Triple(Sym.Receipt, R.string.invoice_item_by_item, Scr.G15),
                            Triple(Sym.DocumentScanner, R.string.scan_a_bill, Scr.G16),
                            Triple(Sym.History, R.string.all_bills, Scr.G18),
                            Triple(Sym.LocalShipping, R.string.deliveries, Scr.G19),
                            Triple(Sym.AssignmentReturn, R.string.returns_to_supplier, Scr.G24),
                            Triple(Sym.Payments, R.string.pay_a_supplier, Scr.G28),
                        ),
                    R.string.store to
                        listOf(
                            Triple(Sym.Warehouse, R.string.stock, Scr.G21),
                            Triple(Sym.Verified, R.string.receive_goods, Scr.G20),
                            Triple(Sym.Outbox, R.string.issue_to_the_kitchen, Scr.G22),
                            Triple(Sym.SwapHoriz, R.string.move_between_stores, Scr.G23),
                            Triple(Sym.ReportProblem, R.string.waste_and_damage, Scr.G25),
                            Triple(Sym.Inventory, R.string.leftovers, Scr.G26),
                            Triple(Sym.Analytics, R.string.grocery_report, Scr.G29),
                            Triple(Sym.TaskAlt, R.string.close_grocery_books, Scr.G30),
                        ),
                )
            for ((title, l) in menu) {
                block(key = "m$title", gap = 8) { SectionTitle(t(title)) }
                rows(l, { it.third }) { (i, n, to) ->
                    Line(t(n), icon = i, iconTone = Tone.SOFT, arrow = true, onClick = { go(to) })
                }
            }
        }
    }

/** [arg]: g: one group. */
@Composable
private fun Items(arg: String?) =
    WithKitchen(Scr.G02) { _, k ->
        val go = LocalGo.current
        val f = rememberForm("items") { mapOf("g" to (arg?.takeIf { it.startsWith("g:") }?.drop(2) ?: "")) }
        val q = f["q"].trim().lowercase()
        val groups = k.records.groups.filter { !it.archived }.sortedBy { it.position }
        val l =
            remember(k, q, f["g"]) {
                k.byItem
                    .filter { x ->
                        (f["g"].isBlank() || x.item.groupKey == f["g"]) &&
                            (q.isEmpty() ||
                                x.item.name.lowercase().contains(q) ||
                                x.item.nameHi.contains(q) ||
                                x.item.aliases.lowercase().contains(q))
                    }
                    .sortedWith(compareBy({ it.onHand.isZero }, { it.item.name }))
            }
        Page(Scr.G02, bottom = { MainButton(t(R.string.add_grocery_item), { go(Scr.G04) }, icon = Sym.Add) }) {
            block {
                Figure(
                    t(R.string.standard_indian_units),
                    k.items.size.toString(),
                    t(R.string.catalogue_note),
                    unit = t(R.string.items),
                )
            }
            block(gap = 12) {
                f.Text(
                    "q",
                    null,
                    hint = t(R.string.search_item_any_language),
                    caps = KeyboardCapitalization.None,
                    last = true,
                )
            }
            block {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                    Chip(t(R.string.all), f["g"].isBlank(), { f["g"] = "" })
                    groups.forEach { g ->
                        Chip(g.label(), f["g"] == g.key, { f["g"] = if (f["g"] == g.key) "" else g.key })
                    }
                }
            }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.SearchOff,
                        t(R.string.no_matches),
                        t(R.string.no_item_note),
                        t(R.string.add_grocery_item),
                    ) {
                        go(Scr.G04, "n:${f["q"]}")
                    }
                }
            else
                rows(l, { it.item.id }) { x ->
                    val i = x.item
                    Line(
                        i.label(),
                        if (LocalLang.current == Lang.HI) i.name else i.nameHi,
                        plainSub = true,
                        value = if (x.onHand.isPositive) q(x.onHand, i) else null,
                        valueTone = Tone.GOOD,
                        tag = if (x.isLow) t(R.string.low) else null,
                        tagTone = Tone.WARN,
                        onClick = { go(Scr.G05, i.id) },
                    )
                }
        }
    }

@Composable
private fun Groups() =
    WithKitchen(Scr.G03) { _, k ->
        val go = LocalGo.current
        val m = model()
        val l = k.records.groups.filter { !it.archived }.sortedBy { it.position }
        var edit by rememberSaveable { mutableStateOf<String?>(null) }
        val n = k.items.groupBy { it.groupKey }
        Page(Scr.G03, bottom = { MainButton(t(R.string.add_group), { edit = newId() }, icon = Sym.Add) }) {
            block {
                Figure(
                    t(R.string.ration_groups),
                    l.size.toString(),
                    t(R.string.organize_staples_masala_dry_fruits_dairy_vegetables),
                    unit = t(R.string.groups),
                )
            }
            rows(l, { it.id }) { g ->
                Line(
                    g.label(),
                    g.cap?.let { t(R.string.cap_of, rs(it)) },
                    value = t(R.string.items_n, n[g.key]?.size ?: 0),
                    valueTone = Tone.GOOD,
                    onClick = { go(Scr.G02, "g:${g.key}") },
                    trailing = { RoundButton(Sym.Edit, t(R.string.edit), { edit = g.id }, edge = false) },
                )
            }
        }
        edit?.let { id ->
            val old = l.find { it.id == id }
            val f =
                rememberForm(id) {
                    mapOf("name" to (old?.name ?: ""), "hi" to (old?.nameHi ?: ""), "cap" to Form.text(old?.cap))
                }
            Sheet(t(if (old == null) R.string.add_group else R.string.edit_group), { edit = null }) {
                ClosedNote()
                f.Text("name", t(R.string.name))
                f.Text("hi", t(R.string.name_in_hindi), hint = t(R.string.optional))
                f.MoneyBox("cap", t(R.string.budget), hint = t(R.string.not_set), last = true)
                f.OtherIssues("name", "cap")
                MainButton(
                    t(R.string.save),
                    {
                        m.send(f, { edit = null }) { w, op ->
                            m.pantry.saveGroup(
                                w,
                                op,
                                (old ?: GroceryGroup(id, w, id, "", position = l.size)).copy(
                                    name = f["name"].trim(),
                                    nameHi = f["hi"].trim(),
                                    cap = f.or("cap")?.let { f.money("cap") },
                                ),
                            )
                        }
                    },
                    kind = Kind.DARK,
                    busy = m.busy,
                )
                if (old != null && (n[old.key]?.size ?: 0) == 0)
                    LinkText(
                        t(R.string.delete),
                        {
                            m.send(null, { edit = null }) { w, op ->
                                m.pantry.saveGroup(w, op, old.copy(archived = true))
                            }
                        },
                        tone = Tone.SOFT,
                    )
            }
        }
    }

/** [arg]: the item to change, or n: a name to begin with. */
@Composable
private fun ItemForm(arg: String?) =
    WithKitchen(Scr.G04) { b, k ->
        val go = LocalGo.current
        val m = model()
        val old = k.item(arg)
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val packs = old?.let { k.packs(it.id) }.orEmpty()
        val f =
            rememberForm(arg) {
                mapOf(
                    "id" to (old?.id ?: newId()),
                    "name" to (old?.name ?: arg?.takeIf { it.startsWith("n:") }?.drop(2) ?: ""),
                    "hi" to (old?.nameHi ?: ""),
                    "also" to (old?.aliases ?: ""),
                    "g" to (old?.groupKey ?: "grain"),
                    "d" to (old?.dimension ?: Dimension.WEIGHT).name,
                    "rate" to Form.text(old?.refRate),
                    "unit" to (old?.refUnit ?: MeasureUnit.KILOGRAM).name,
                    "low" to
                        (old?.lowStock?.let { q ->
                            q.inUnitsOf(MeasureUnit.baseOf(old.dimension).milli!!).toPlainString()
                        } ?: ""),
                )
            }
        val d = f.enum("d", Dimension.WEIGHT)
        var pack by rememberSaveable { mutableStateOf(false) }
        Page(
            Scr.G04,
            bottom = {
                MainButton(
                    t(R.string.save_item),
                    {
                        val low = f.or("low")?.let { f.number("low") }
                        if (f["low"].isNotBlank() && low == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "low"))
                        else
                            m.send(
                                f,
                                {
                                    shell.say(saved)
                                    if (old == null) go.instead(Scr.G05, it) else go.back()
                                },
                            ) { w, op ->
                                m.pantry.saveItem(
                                    w,
                                    op,
                                    (old ?: GroceryItem(f["id"], w, "", groupKey = "", dimension = d)).copy(
                                        name = f["name"],
                                        nameHi = f["hi"].trim(),
                                        aliases = f["also"].trim(),
                                        groupKey = f["g"],
                                        dimension = d,
                                        refRate = f.or("rate")?.let { f.money("rate") },
                                        refUnit =
                                            f.enum("unit", MeasureUnit.baseOf(d)).takeIf { u ->
                                                u.dimension == d || u.isPackage
                                            } ?: MeasureUnit.baseOf(d),
                                        lowStock = low?.let { Qty.of(it, MeasureUnit.baseOf(d)) },
                                    ),
                                )
                            }
                    },
                    icon = Sym.Check,
                    busy = m.busy,
                )
            },
        ) {
            block { ClosedNote() }
            block {
                Panel(gap = 12.dp) {
                    Caps(t(R.string.custom_item_and_unit))
                    f.Text("name", t(R.string.name_in_english))
                    f.Text("hi", t(R.string.name_in_hindi), hint = t(R.string.optional))
                    f.Text(
                        "also",
                        t(R.string.other_names),
                        hint = t(R.string.other_names_hint),
                        caps = KeyboardCapitalization.None,
                    )
                    f.Pick(
                        "g",
                        t(R.string.group),
                        k.records.groups
                            .filter { !it.archived }
                            .sortedBy { it.position }
                            .map { Option(it.key, it.label()) },
                    )
                }
            }
            block {
                Panel(gap = 12.dp) {
                    f.Pick(
                        "d",
                        t(R.string.measured_by),
                        Dimension.entries.map {
                            Option(
                                it.name,
                                t(
                                    when (it) {
                                        Dimension.WEIGHT -> R.string.by_weight
                                        Dimension.VOLUME -> R.string.by_volume
                                        Dimension.COUNT -> R.string.by_count
                                    }
                                ),
                            )
                        },
                    ) { x ->
                        f["unit"] = MeasureUnit.baseOf(Dimension.valueOf(x)).name
                    }
                    Beside(align = Alignment.Top) {
                        f.MoneyBox("rate", t(R.string.usual_rate), Modifier.weight(1f), hint = t(R.string.not_known))
                        f.Pick("unit", t(R.string.per), unitOptions(d), Modifier.weight(1f))
                    }
                    f.NumberBox(
                        "low",
                        t(R.string.warn_below),
                        hint = "—",
                        after = unit(MeasureUnit.baseOf(d)),
                        decimal = true,
                        last = true,
                    )
                    Txt(t(R.string.rate_is_estimate), Wl.type.label, Wl.color.soft)
                }
            }
            if (old != null) {
                block(gap = 8) { SectionTitle(t(R.string.package_sizes), t(R.string.add), { pack = true }) }
                if (packs.isEmpty()) block { Note(t(R.string.no_package_size)) }
                else
                    rows(packs, { it.id }) { x ->
                        Line(
                            "1 " + unit(x.unit) + x.label.ifBlank { "" }.let { if (it.isBlank()) "" else " ($it)" },
                            value = q(Qty(x.milli), old),
                        )
                    }
            }
            block { f.OtherIssues("name", "rate", "low", "unit") }
            if (old?.custom == true)
                block {
                    LinkText(
                        t(R.string.remove_item),
                        {
                            m.send(null, { go.back() }) { w, op -> m.pantry.saveItem(w, op, old.copy(archived = true)) }
                        },
                        tone = Tone.SOFT,
                    )
                }
        }
        if (pack && old != null) PackSheet(old, MeasureUnit.TIN, m, { pack = false }) {}
    }

/** "One tin of this holds…". Nothing about packages is ever assumed, so the app asks the first time. */
@Composable
internal fun PackSheet(
    i: GroceryItem,
    u: MeasureUnit,
    m: ScreenModel,
    onClose: () -> Unit,
    onDone: (PackSize) -> Unit,
) {
    val f = rememberForm("${i.id}:$u") { mapOf("unit" to u.name, "in" to MeasureUnit.baseOf(i.dimension).name) }
    val chosen = f.enum("unit", u)
    Sheet(t(R.string.package_of, i.label()), onClose) {
        f.Pick(
            "unit",
            t(R.string.package_),
            MeasureUnit.entries.filter { it.isPackage }.map { Option(it.name, unit(it)) },
        )
        Beside(align = Alignment.Top) {
            f.NumberBox("size", t(R.string.holds), Modifier.weight(1f), "15", decimal = true)
            f.Pick("in", t(R.string.unit), unitOptions(i.dimension, false), Modifier.weight(1f))
        }
        f.Text("label", t(R.string.note), hint = t(R.string.optional), last = true)
        f.OtherIssues("size", "unit")
        MainButton(
            t(R.string.save),
            {
                val q = f.number("size")?.let { Qty.of(it, f.enum("in", MeasureUnit.baseOf(i.dimension))) }
                if (q == null || !q.isPositive) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "size"))
                else {
                    val p = PackSize(newId(), i.weddingId, i.id, chosen, q.milli, f["label"].trim())
                    m.send(
                        f,
                        {
                            onDone(p)
                            onClose()
                        },
                    ) { w, op ->
                        m.pantry.savePack(w, op, p)
                    }
                }
            },
            kind = Kind.DARK,
            busy = m.busy,
        )
    }
}

@Composable
private fun ItemDetail(id: String?) =
    WithKitchen(Scr.G05) { b, k ->
        val go = LocalGo.current
        val x = k.line(id) ?: k.inStock.firstOrNull() ?: k.byItem.first()
        val i = x.item
        val moves = k.moves.filter { it.itemId == i.id }
        val rates = k.records.rates.filter { it.itemId == i.id }.sortedBy { it.rate.share(1_000_000, it.unitMilli) }
        val batches = k.batches(i.id).filter { it.batch.isNotBlank() || it.expiry != null }
        Page(
            Scr.G05,
            bottom = {
                ButtonPair(
                    { MainButton(t(R.string.edit), { go(Scr.G04, i.id) }, it, Sym.Edit, Kind.OUTLINE) },
                    {
                        MainButton(
                            t(R.string.issue_to_the_kitchen),
                            { go(Scr.G22, i.id) },
                            it,
                            Sym.Outbox,
                            Kind.DARK,
                            x.onHand.isPositive,
                        )
                    },
                )
            },
        ) {
            block {
                Figure(
                    i.label(),
                    q(x.onHand, i),
                    t(R.string.in_store_worth, rs(x.value)),
                    tag = if (x.isLow) t(R.string.low) else null,
                    tagTone = Tone.WARN,
                )
            }
            block {
                Rows(
                    { Line(t(R.string.required), value = q(x.needed, i), valueTone = Tone.SOFT) },
                    { Line(t(R.string.bought), value = q(x.bought, i)) },
                    { Line(t(R.string.purchased_and_received), value = q(x.received, i), valueTone = Tone.GOOD) },
                    if (x.pending.isPositive)
                        ({
                            Line(
                                t(R.string.still_to_come),
                                value = q(x.pending, i),
                                valueTone = Tone.WARN,
                                onClick = { go(Scr.G19) },
                            )
                        })
                    else null,
                    { Line(t(R.string.consumed_in_kitchen), value = q(x.consumed, i), valueTone = Tone.GOOD) },
                    if (x.lost.isPositive)
                        ({ Line(t(R.string.wasted_or_damaged), value = q(x.lost, i), valueTone = Tone.WARN) })
                    else null,
                    if (x.returned.isPositive) ({ Line(t(R.string.sent_back), value = q(x.returned, i)) }) else null,
                    if (x.given.isPositive) ({ Line(t(R.string.given_away), value = q(x.given, i)) }) else null,
                    if (x.reserved.isPositive)
                        ({ Line(t(R.string.reserved), value = q(x.reserved, i), valueTone = Tone.INFO) })
                    else null,
                    {
                        Line(
                            t(R.string.still_to_buy),
                            value = q(x.toBuy, i),
                            valueTone = if (x.toBuy.isPositive) Tone.WARN else Tone.GOOD,
                            onClick = { go(Scr.G14, "i:${i.id}") },
                        )
                    },
                )
            }
            val per = k.stores.map { it to k.stock(i.id, it.id) }.filter { it.second.quantity.isPositive }
            if (per.size > 1) {
                block(gap = 8) { SectionTitle(t(R.string.by_store)) }
                rows(per, { it.first.id }) { (s, a) -> Line(s.label(), rs(a.value), value = q(a.quantity, i)) }
            }
            if (batches.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.batches)) }
                rows(batches, { it.batch + it.expiry }) { y ->
                    val soon = y.expiry?.let { it <= b.today.plusDays(3) } == true
                    Line(
                        y.batch.ifBlank { t(R.string.no_batch) },
                        y.expiry?.let { t(R.string.best_before, day(it)) },
                        value = q(y.quantity, i),
                        valueTone = if (soon) Tone.BAD else Tone.PLAIN,
                    )
                }
            }
            if (rates.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.supplier_rates)) }
                rows(rates, { it.id }) { r ->
                    Line(
                        b.vendor(r.vendorId)?.name.orEmpty(),
                        dayMonth(r.date),
                        value = rs(r.rate) + " / " + unit(r.unit),
                        valueTone = if (r == rates.first()) Tone.GOOD else Tone.PLAIN,
                        onClick = { go(Scr.G13) },
                    )
                }
            }
            if (moves.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.movements)) }
                rows(moves.take(100), { it.id }) { MoveLine(b, k, it) }
            }
        }
    }

@Composable
internal fun MoveKind.label() =
    t(
        when (this) {
            MoveKind.OPENING -> R.string.opening_stock
            MoveKind.RECEIVED -> R.string.received
            MoveKind.RETURNED_TO_STORE -> R.string.brought_back
            MoveKind.TRANSFER_IN -> R.string.moved_in
            MoveKind.CONSUMED -> R.string.to_the_kitchen
            MoveKind.RETURNED_TO_SUPPLIER -> R.string.sent_back
            MoveKind.WASTED -> R.string.wasted
            MoveKind.DAMAGED -> R.string.damaged
            MoveKind.GIVEN_AWAY -> R.string.given_away
            MoveKind.TRANSFER_OUT -> R.string.moved_out
            MoveKind.ADJUSTED -> R.string.counted_again
        }
    )

@Composable
internal fun MoveLine(b: Books, k: Kitchen, x: StockMove, named: Boolean = false) {
    val i = k.item(x.itemId)!!
    Line(
        if (named) i.label() else x.kind.label(),
        listOfNotNull(
                if (named) x.kind.label() else null,
                dayMonth(x.date),
                k.store(x.storeId).label(),
                b.ceremony(x.ceremonyId)?.let { it.label() },
                x.person.ifBlank { null },
                x.reason.ifBlank { null },
            )
            .joinToString(" · "),
        value =
            (if (x.quantity.isPositive) "+" else "-") + q(if (x.quantity.isNegative) -x.quantity else x.quantity, i),
        valueTone = if (x.quantity.isPositive) Tone.GOOD else Tone.PLAIN,
        tag = rs(if (x.value.isNegative) -x.value else x.value),
        plainTag = true,
    )
}

@Composable
private fun ListCamera() {
    val go = LocalGo.current
    val k = kitchen()
    val lists = k?.needs.orEmpty().filter { it.source == NeedSource.SCAN }.groupBy { it.sourceId }.toList()
    Page(
        Scr.G06,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.choose_photos), { go(Scr.S306, "list") }, it, Sym.PhotoLibrary, Kind.OUTLINE) },
                { MainButton(t(R.string.photograph), { go(Scr.S302, "list") }, it, Sym.PhotoCamera) },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.offline_document_capture),
                t(R.string.cooks_list),
                t(R.string.capture_handwritten_or_printed_halwai_ration_lists_with),
            )
        }
        block {
            Rows(
                { Line(t(R.string.auto_perspective_and_contrast), tag = t(R.string.ready), tagTone = Tone.GOOD) },
                { Line(t(R.string.hindi_english_mixed_list), tag = t(R.string.printed_text), tagTone = Tone.GOOD) },
                {
                    Line(
                        t(R.string.handwriting),
                        t(R.string.handwriting_note),
                        plainSub = true,
                        tag = t(R.string.please_check),
                        tagTone = Tone.WARN,
                    )
                },
                { Line(t(R.string.original_image_preserved), tag = t(R.string.on_this_phone), tagTone = Tone.GOOD) },
            )
        }
        block { MainButton(t(R.string.type_the_list), { go(Scr.G08, "add") }, icon = Sym.EditNote, kind = Kind.QUIET) }
        if (lists.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.lists_taken_over)) }
            rows(lists, { it.first ?: "-" }) { (id, l) ->
                Line(
                    l.first().listName.ifBlank { t(R.string.cooks_list) },
                    t(R.string.items_n, l.size),
                    arrow = true,
                    onClick = { go(Scr.G08) },
                )
            }
        }
    }
}

@Composable
private fun Needs() =
    WithKitchen(Scr.G08) { b, k ->
        val go = LocalGo.current
        val m = model()
        var add by rememberSaveable { mutableStateOf<String?>(null) }
        val l = k.needs
        val by = l.groupBy { it.listName.ifBlank { "" } }.toList()
        val bought = l.count { n -> n.itemId != null && k.line(n.itemId)?.toBuy?.isZero == true }
        Page(
            Scr.G08,
            bottom = {
                ButtonPair(
                    { MainButton(t(R.string.from_the_menu), { go(Scr.C04) }, it, Sym.RestaurantMenu, Kind.OUTLINE) },
                    { MainButton(t(R.string.add_item), { add = newId() }, it, Sym.Add) },
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.pre_purchase_plan),
                    rs(k.estimated),
                    t(R.string.needs_note),
                    tag = if (k.withoutEstimate > 0) t(R.string.without_price_n, k.withoutEstimate) else null,
                    tagTone = Tone.WARN,
                )
            }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.FactCheck,
                        t(R.string.no_needs),
                        t(R.string.no_needs_note),
                        t(R.string.photograph_the_list),
                        Sym.PhotoCamera,
                    ) {
                        go(Scr.G06)
                    }
                }
            else
                block {
                    Rows({
                        Line(
                            t(R.string.converted_to_purchases),
                            value = share(bought * 10_000 / l.size.coerceAtLeast(1)),
                            valueTone = Tone.GOOD,
                            onClick = { go(Scr.G09) },
                        )
                    })
                }
            for ((name, x) in by) {
                block(key = "l$name", gap = 8) {
                    SectionTitle(name.ifBlank { t(R.string.kitchen_list) } + " · " + t(R.string.items_n, x.size))
                }
                rows(x.sortedBy { it.name }, { it.id }) { n ->
                    val i = k.item(n.itemId)
                    val e = k.estimate(n)
                    Line(
                        i?.label() ?: n.name,
                        listOfNotNull(
                                if (i == null) t(R.string.not_in_catalogue) else null,
                                n.ceremonyId?.let { b.ceremony(it).label() },
                                e?.let { rs(it) },
                            )
                            .joinToString(" · "),
                        value = if (i != null && n.quantity != null) q(n.quantity, i) else n.entered.ifBlank { "—" },
                        valueTone = if (i == null || n.quantity == null) Tone.WARN else Tone.PLAIN,
                        onClick = { add = n.id },
                    )
                }
            }
        }
        add?.let { NeedSheet(b, k, it, m) { add = null } }
    }

@Composable
private fun NeedSheet(b: Books, k: Kitchen, id: String, m: ScreenModel, onClose: () -> Unit) {
    val old = k.needs.find { it.id == id }
    val go = LocalGo.current
    val i0 = k.item(old?.itemId)
    val f =
        rememberForm(id) {
            mapOf(
                "item" to (old?.itemId ?: ""),
                "amount" to
                    (old?.quantity?.let { q ->
                        i0?.let {
                            q.inUnitsOf((old.unit?.milli) ?: MeasureUnit.baseOf(it.dimension).milli!!).toPlainString()
                        }
                    } ?: ""),
                "unit" to (old?.unit ?: MeasureUnit.KILOGRAM).name,
                "ceremony" to (old?.ceremonyId ?: ""),
                "rate" to Form.text(old?.refRate),
                "list" to (old?.listName ?: ""),
            )
        }
    val i = k.item(f.or("item"))
    var pack by rememberSaveable { mutableStateOf(false) }
    val u = f.enum("unit", MeasureUnit.KILOGRAM)
    val size = u.milli ?: i?.let { x -> k.packs(x.id).firstOrNull { it.unit == u }?.milli }
    val q = f.number("amount")?.let { Qty.of(it, u, size) }
    Sheet(t(if (old == null) R.string.add_item else R.string.edit), onClose) {
        ClosedNote()
        if (old != null && old.itemId == null)
            Txt(t(R.string.written_as, old.name + " " + old.entered), Wl.type.body, Wl.color.soft)
        f.Pick(
            "item",
            t(R.string.item),
            k.items.map { Option(it.id, it.label(), if (LocalLang.current == Lang.HI) it.name else it.nameHi) },
            addText = t(R.string.add_grocery_item),
            onAdd = { go(Scr.G04) },
        ) { x ->
            k.item(x)?.let { f["unit"] = MeasureUnit.baseOf(it.dimension).name }
        }
        Beside(align = Alignment.Top) {
            f.NumberBox("amount", t(R.string.quantity), Modifier.weight(1f), decimal = true)
            f.Pick("unit", t(R.string.unit), unitOptions(i?.dimension ?: Dimension.WEIGHT), Modifier.weight(1f))
        }
        if (i != null && size == null)
            Note(
                t(R.string.package_unknown, unit(u)),
                Sym.Info,
                Tone.WARN,
                action = { SmallButton(t(R.string.enter), { pack = true }) },
            )
        else if (u.isPackage && q != null && i != null) Txt("= " + q(q, i), Wl.type.mono)
        f.Pick(
            "ceremony",
            t(R.string.ceremony),
            b.ceremonies.map { Option(it.id, it.label()) },
            none = t(R.string.whole_wedding),
        )
        f.Text("list", t(R.string.which_list), hint = t(R.string.kitchen_list), last = true)
        f.OtherIssues("item", "amount", "unit")
        MainButton(
            t(R.string.save),
            {
                if (i == null) f.issues = listOf(Issue(Problem.REQUIRED, "item"))
                else if (q == null)
                    f.issues =
                        listOf(Issue(if (size == null) Problem.PACK_SIZE_UNKNOWN else Problem.NOT_A_NUMBER, "amount"))
                else
                    m.send(f, { onClose() }) { w, op ->
                        val n =
                            (old ?: Need(id, w, b.wedding.mode.defaultSide, name = i.name)).copy(
                                itemId = i.id,
                                name = i.name,
                                quantity = q,
                                entered = f["amount"],
                                unit = u,
                                ceremonyId = f.or("ceremony"),
                                listName = f["list"].trim(),
                            )
                        if (old == null) m.pantry.addNeeds(w, op, listOf(n)) else m.pantry.changeNeed(w, op, n)
                    }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
        if (old != null)
            LinkText(
                t(R.string.not_needed_any_more),
                { m.send(null, { onClose() }) { w, op -> m.pantry.changeNeed(w, op, old.copy(dropped = true)) } },
                tone = Tone.SOFT,
            )
    }
    if (pack && i != null) PackSheet(i, u, m, { pack = false }) {}
}

@Composable
private fun Shopping() =
    WithKitchen(Scr.G09) { b, k ->
        val go = LocalGo.current
        val m = model()
        val l = k.needs.sortedWith(compareBy({ it.picked }, { k.item(it.itemId)?.groupKey }, { it.name }))
        val done = l.count { it.picked }
        val a = LocalActions.current
        val buyers = l.map { it.buyer }.filter { it.isNotBlank() }.distinct()
        val f = rememberForm("buyer") { emptyMap() }
        var who by rememberSaveable { mutableStateOf(false) }
        val lang = LocalLang.current
        Page(
            Scr.G09,
            bottom = {
                ButtonPair(
                    {
                        MainButton(
                            t(R.string.share_),
                            {
                                a.share(
                                    l.filter { !it.picked }
                                        .joinToString("\n") { n ->
                                            val i = k.item(n.itemId)
                                            "☐ " +
                                                (i?.let {
                                                    if (lang == Lang.HI && it.nameHi.isNotBlank()) it.nameHi
                                                    else it.name
                                                } ?: n.name) +
                                                "  " +
                                                (if (i != null && n.quantity != null)
                                                    Format.qty(n.quantity, i.dimension, lang)
                                                else n.entered)
                                        }
                                )
                            },
                            it,
                            Sym.Share,
                            Kind.OUTLINE,
                            l.any { !it.picked },
                        )
                    },
                    { MainButton(t(R.string.enter_the_bill), { go(Scr.G14) }, it, Sym.Receipt, Kind.DARK) },
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.market_run_tracker),
                    "$done / ${l.size}",
                    t(R.string.track_pending_partially_bought_and_collected_items_during),
                    onClick = { who = true },
                ) {
                    if (buyers.isNotEmpty()) Tag(buyers.joinToString(", "))
                }
            }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.Checklist,
                        t(R.string.no_needs),
                        t(R.string.no_needs_note),
                        t(R.string.what_the_kitchen_needs),
                        null,
                    ) {
                        go(Scr.G08)
                    }
                }
            else
                rows(l, { it.id }) { n ->
                    val i = k.item(n.itemId)
                    val x = k.line(n.itemId)
                    CheckLine(
                        i?.label() ?: n.name,
                        n.picked,
                        { on -> m.send { w, op -> m.pantry.changeNeed(w, op, n.copy(picked = on)) } },
                        listOfNotNull(
                                if (i != null && n.quantity != null) q(n.quantity, i) else n.entered.ifBlank { null },
                                n.buyer.ifBlank { null },
                            )
                            .joinToString(" · "),
                        tag =
                            if (x != null && x.bought.isPositive && x.toBuy.isPositive) t(R.string.partly)
                            else if (x != null && x.bought.isPositive) t(R.string.bought) else null,
                        tagTone = if (x?.toBuy?.isPositive == true) Tone.WARN else Tone.GOOD,
                    )
                }
            block { Note(t(R.string.ticking_is_no_purchase)) }
        }
        if (who)
            Sheet(t(R.string.who_goes_shopping), { who = false }) {
                f.Text("name", t(R.string.name), caps = KeyboardCapitalization.Words, last = true)
                Chips {
                    b.members
                        .filter { !it.archived }
                        .forEach { Chip(it.name, f["name"] == it.name, { f["name"] = it.name }) }
                }
                MainButton(
                    t(R.string.save),
                    {
                        val open = l.filter { !it.picked }
                        if (open.isEmpty()) who = false
                        else
                            m.send(f, { who = false }) { w, op ->
                                var r = m.pantry.changeNeed(w, op, open.first().copy(buyer = f["name"].trim()))
                                open.drop(1).forEachIndexed { i, n ->
                                    r = m.pantry.changeNeed(w, "$op:$i", n.copy(buyer = f["name"].trim()))
                                }
                                r
                            }
                    },
                    kind = Kind.DARK,
                    busy = m.busy,
                )
            }
    }

/**
 * Amounts per plate the user can change. The figures to begin with are common ones; the cook's own list always counts
 * more.
 */
private val PER_PLATE =
    listOf(
        Triple("basmatirice", 120, Dimension.WEIGHT),
        Triple("wheatflour", 80, Dimension.WEIGHT),
        Triple("toordal", 40, Dimension.WEIGHT),
        Triple("paneer", 90, Dimension.WEIGHT),
        Triple("potatoes", 100, Dimension.WEIGHT),
        Triple("onions", 80, Dimension.WEIGHT),
        Triple("refinedoil", 45, Dimension.VOLUME),
        Triple("desighee", 20, Dimension.WEIGHT),
        Triple("milk", 150, Dimension.VOLUME),
        Triple("sugar", 50, Dimension.WEIGHT),
        Triple("drinkingwater", 1500, Dimension.VOLUME),
    )

@Composable
private fun Quantities() =
    WithKitchen(Scr.G10) { b, k ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val f =
            rememberForm("plates") {
                mapOf("n" to (b.wedding.guestsExpected ?: 100).toString(), "meals" to "1", "more" to "5") +
                    PER_PLATE.associate { it.first to it.second.toString() }
            }
        val n = (f.int("n") ?: 0).coerceIn(0, 100_000)
        val meals = (f.int("meals") ?: 1).coerceIn(1, 60)
        val more = f.bp("more") ?: 0
        val list = t(R.string.from_calculator)
        val items = PER_PLATE.mapNotNull { (key, _, _) -> k.item("${b.wedding.id}:i:$key")?.let { key to it } }
        fun total(key: String): Qty? =
            f.number(key)?.let { g ->
                Qty.of(
                        g,
                        if (items.first { it.first == key }.second.dimension == Dimension.VOLUME) MeasureUnit.MILLILITRE
                        else MeasureUnit.GRAM,
                    )
                    ?.let {
                        Qty(Math.multiplyExact(Math.multiplyExact(it.milli, n.toLong()), meals.toLong()))
                            .scale(10_000L + more, 10_000)
                    }
            }
        Page(
            Scr.G10,
            bottom = {
                MainButton(
                    t(R.string.add_to_kitchen_list),
                    {
                        m.send(
                            f,
                            {
                                shell.say(saved)
                                go(Scr.G08)
                            },
                        ) { w, op ->
                            m.pantry.addNeeds(
                                w,
                                op,
                                items.mapNotNull { (key, i) ->
                                    total(key)
                                        ?.takeIf { it.isPositive }
                                        ?.let {
                                            Need(
                                                newId(),
                                                w,
                                                b.wedding.mode.defaultSide,
                                                i.id,
                                                i.name,
                                                it,
                                                unit = MeasureUnit.baseOf(i.dimension),
                                                listName = list,
                                                source = NeedSource.CALCULATOR,
                                            )
                                        }
                                },
                            )
                        }
                    },
                    icon = Sym.Add,
                    busy = m.busy,
                )
            },
        ) {
            block {
                Panel(gap = 12.dp) {
                    Caps(t(R.string.guest_scaled_ration))
                    BigValue(Format.group(n.toLong() * meals), t(R.string.plates))
                    Beside(align = Alignment.Top) {
                        f.NumberBox("n", t(R.string.guests), Modifier.weight(1f))
                        f.NumberBox("meals", t(R.string.meals), Modifier.weight(1f))
                        f.NumberBox("more", t(R.string.extra), Modifier.weight(1f), after = "%", decimal = true)
                    }
                }
            }
            rows(items, { it.first }) { (key, i) ->
                Row(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(i.label(), Wl.type.labelL)
                        Txt(total(key)?.let { q(it, i) } ?: "—", Wl.type.mono, Wl.color.good)
                    }
                    Box(Modifier.width(124.dp)) {
                        f.NumberBox(
                            key,
                            null,
                            after =
                                (if (i.dimension == Dimension.VOLUME) unit(MeasureUnit.MILLILITRE)
                                else unit(MeasureUnit.GRAM)) + "/" + t(R.string.plate),
                            decimal = true,
                        )
                    }
                }
            }
            block { f.OtherIssues() }
            block { Note(t(R.string.per_plate_note)) }
        }
    }

@Composable
private fun Budget() =
    WithKitchen(Scr.G11) { b, k ->
        val m = model()
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val cat = b.category(Catalogue.categoryId(b.wedding.id, "groceries"))
        val g = k.records.groups.filter { !it.archived }.sortedBy { it.position }
        val f = rememberForm("gb") { mapOf("cap" to Form.text(cat?.cap)) + g.associate { it.id to Form.text(it.cap) } }
        val sum = g.sumMoney { f.moneyOrZero(it.id) ?: Money.ZERO }
        val cap = f.money("cap")
        val net = b.groceryNet()
        val spent =
            k.records.lines
                .filter { l -> k.purchases.any { it.id == l.purchaseId } }
                .groupBy { k.item(it.itemId)?.groupKey }
                .mapValues { (_, l) -> l.sumMoney { it.cost } }
        Page(
            Scr.G11,
            bottom = {
                MainButton(
                    t(R.string.save),
                    {
                        m.send(f, { shell.say(saved) }) { w, op ->
                            var r = m.ledger.setCaps(w, op, mapOf(cat!!.id to f.or("cap")?.let { f.money("cap") }))
                            g.forEach { x ->
                                if (r is com.wedledger.core.common.Outcome.Done)
                                    r =
                                        m.pantry.saveGroup(
                                            w,
                                            "$op:${x.key}",
                                            x.copy(cap = f.or(x.id)?.let { _ -> f.money(x.id) }),
                                        )
                            }
                            r
                        }
                    },
                    icon = Sym.Savings,
                    busy = m.busy,
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.allocation_vs_committed),
                    rs(cap),
                    t(R.string.bought_and_left, rs(net), rs(cap?.minus(net))),
                    tone = if (cap != null && net > cap) Tone.BAD else Tone.PLAIN,
                ) {
                    Meter((cap?.let(net::basisPointsOf) ?: 0) / 10_000f to Tone.DARK)
                }
            }
            block { f.MoneyBox("cap", t(R.string.grocery_budget), hint = t(R.string.not_set)) }
            block(gap = 8) { SectionTitle(t(R.string.by_group)) }
            rows(g, { it.id }) { x ->
                Row(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(x.label(), Wl.type.labelL)
                        Txt(
                            t(R.string.bought_amount, rs(spent[x.key] ?: Money.ZERO)),
                            Wl.type.label,
                            if ((spent[x.key] ?: Money.ZERO) > (f.money(x.id) ?: Money.MAX_ENTRY)) Wl.color.bad
                            else Wl.color.soft,
                        )
                    }
                    Box(Modifier.width(140.dp)) {
                        f.Text(
                            x.id,
                            null,
                            hint = "0",
                            type = androidx.compose.ui.text.input.KeyboardType.Decimal,
                            look = IndianGrouping,
                            before = "₹",
                        )
                    }
                }
            }
            if (cap != null && sum > cap)
                block { Note(t(R.string.groups_above_budget, rs(sum - cap)), Sym.Warning, Tone.WARN) }
            block { f.OtherIssues() }
        }
    }
