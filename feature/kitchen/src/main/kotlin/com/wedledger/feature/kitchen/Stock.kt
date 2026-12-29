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
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

internal fun Screens.stock() {
    screen(Scr.G21) { StockBoard() }
    screen(Scr.G22) { IssueToKitchen(it) }
    screen(Scr.G23) { MoveStock() }
    screen(Scr.G25) { Waste() }
    screen(Scr.G26) { Leftovers() }
    screen(Scr.G29) { Report() }
    screen(Scr.G30) { CloseBooks() }
}

/** Items that are really there, for choosing what leaves the store. */
@Composable
private fun inStockOptions(k: Kitchen, storeId: String?) =
    k.byItem
        .filter { (if (storeId.isNullOrBlank()) it.onHand else k.stock(it.item.id, storeId).quantity).isPositive }
        .map {
            Option(
                it.item.id,
                it.item.label(),
                q(if (storeId.isNullOrBlank()) it.onHand else k.stock(it.item.id, storeId).quantity, it.item),
            )
        }

@Composable
private fun StockBoard() =
    WithKitchen(Scr.G21) { b, k ->
        val go = LocalGo.current
        val m = model()
        val f = rememberForm("stock") { mapOf("s" to "", "low" to "0") }
        val store = f.or("s")
        var count by rememberSaveable { mutableStateOf<String?>(null) }
        var add by rememberSaveable { mutableStateOf(false) }
        var edit by rememberSaveable { mutableStateOf<String?>(null) }
        val stores = k.stores.filter { !it.archived || k.valueIn(it.id).isPositive }
        val l =
            k.byItem
                .filter { x ->
                    (if (store == null) x.onHand else k.stock(x.item.id, store).quantity).isPositive ||
                        (f.flag("low") && x.isLow)
                }
                .filter { !f.flag("low") || it.isLow }
        val today = k.moves.filter { it.kind == MoveKind.CONSUMED && it.date == b.today }.sumMoney { -it.value }
        Page(
            Scr.G21,
            bottom = {
                ButtonPair(
                    { MainButton(t(R.string.opening_stock), { add = true }, it, Sym.Add, Kind.OUTLINE) },
                    { MainButton(t(R.string.issue_to_the_kitchen), { go(Scr.G22) }, it, Sym.Outbox, Kind.DARK) },
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.live_store_inventory),
                    rs(if (store == null) k.stockValue else k.valueIn(store)),
                    t(R.string.stock_note),
                )
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.in_stock_items),
                            value = t(R.string.items_n, k.inStock.size),
                            valueTone = Tone.GOOD,
                        )
                    },
                    {
                        Line(
                            t(R.string.low_stock_alerts),
                            value = t(R.string.items_n, k.low.size),
                            valueTone = if (k.low.isEmpty()) Tone.GOOD else Tone.WARN,
                            onClick = { f["low"] = !f.flag("low") },
                        )
                    },
                    {
                        Line(
                            t(R.string.issued_to_kitchen_today),
                            value = rs(today),
                            valueTone = Tone.GOOD,
                            onClick = { go(Scr.G22) },
                        )
                    },
                    k.expiring(3)
                        .size
                        .takeIf { it > 0 }
                        ?.let { n ->
                            {
                                Line(
                                    t(R.string.expires_soon),
                                    value = t(R.string.items_n, n),
                                    valueTone = Tone.BAD,
                                    onClick = { go(Scr.X06) },
                                )
                            }
                        },
                )
            }
            block {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                    Chip(t(R.string.all_stores), store == null, { f["s"] = "" })
                    stores.forEach { s -> Chip(s.label(), store == s.id, { f["s"] = s.id }) }
                    Chip(t(R.string.stores), false, { edit = "" }, icon = Sym.Edit)
                }
            }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.Warehouse,
                        t(R.string.store_is_empty),
                        t(R.string.store_is_empty_note),
                        t(R.string.add_grocery_purchase),
                        Sym.AddShoppingCart,
                    ) {
                        go(Scr.G14)
                    }
                }
            else
                rows(l, { it.item.id }) { x ->
                    val a =
                        if (store == null) com.wedledger.core.inventory.StockAt(x.onHand, x.value)
                        else k.stock(x.item.id, store)
                    Line(
                        x.item.label(),
                        rs(a.value),
                        value = q(a.quantity, x.item),
                        valueTone = Tone.GOOD,
                        tag =
                            if (x.isLow) t(R.string.low)
                            else if (x.reserved.isPositive) t(R.string.reserved_n, q(x.reserved, x.item)) else null,
                        tagTone = if (x.isLow) Tone.WARN else Tone.INFO,
                        onClick = { go(Scr.G05, x.item.id) },
                        trailing = { SmallButton(t(R.string.count), { count = x.item.id }, kind = Kind.OUTLINE) },
                    )
                }
        }
        count?.let { id -> k.item(id)?.let { CountSheet(b, k, it, store, m) { count = null } } }
        if (add) OpeningSheet(b, k, m) { add = false }
        edit?.let { StoresSheet(b, k, m) { edit = null } }
    }

/** What was really counted. The difference stays visible as an adjustment; it isn't quietly written over. */
@Composable
private fun CountSheet(b: Books, k: Kitchen, i: GroceryItem, at: String?, m: ScreenModel, onClose: () -> Unit) {
    val base = MeasureUnit.baseOf(i.dimension)
    val stores = k.stores.filter { k.stock(i.id, it.id).quantity.isPositive || it.id == at }
    val f = rememberForm("count${i.id}") { mapOf("store" to (at ?: stores.firstOrNull()?.id ?: k.stores.first().id)) }
    val here = k.stock(i.id, f["store"])
    val n = f.number("n")?.let { Qty.of(it, base) }
    val diff = n?.minus(here.quantity)
    Sheet(t(R.string.count_item, i.label()), onClose) {
        ClosedNote()
        f.Pick(
            "store",
            t(R.string.store),
            k.stores.filter { !it.archived }.map { s -> Option(s.id, s.label(), q(k.stock(i.id, s.id).quantity, i)) },
        )
        Txt(t(R.string.books_say, q(here.quantity, i)), Wl.type.mono)
        f.NumberBox(
            "n",
            t(R.string.counted),
            hint = here.quantity.inUnitsOf(base.milli!!).toPlainString(),
            after = unit(base),
            decimal = true,
        )
        if (diff != null && !diff.isZero) {
            Note(
                t(
                    if (diff.isNegative) R.string.missing_n else R.string.more_n,
                    q(if (diff.isNegative) -diff else diff, i),
                ),
                Sym.Info,
                Tone.WARN,
            )
            f.Text("reason", t(R.string.reason), last = true)
        }
        f.OtherIssues("n", "store", "reason")
        MainButton(
            t(R.string.save),
            {
                if (n == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "n"))
                else
                    m.send(f, { onClose() }) { w, op ->
                        m.pantry.count(w, op, i.id, f["store"], n, b.today, f["reason"].trim())
                    }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
    }
}

/** What was there before the first purchase. It has a value but is no expense. */
@Composable
private fun OpeningSheet(b: Books, k: Kitchen, m: ScreenModel, onClose: () -> Unit) {
    val f =
        rememberForm("open") {
            mapOf("store" to (k.stores.firstOrNull { !it.archived }?.id ?: ""), "unit" to MeasureUnit.KILOGRAM.name)
        }
    val i = k.item(f.or("item"))
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    Sheet(t(R.string.opening_stock), onClose) {
        ClosedNote()
        Txt(t(R.string.opening_note), Wl.type.body, Wl.color.soft)
        f.Pick("item", t(R.string.item), itemOptions(k)) { x ->
            k.item(x)?.let { f["unit"] = MeasureUnit.baseOf(it.dimension).name }
        }
        Beside(align = Alignment.Top) {
            f.NumberBox("n", t(R.string.quantity), Modifier.weight(1f), decimal = true)
            f.Pick("unit", t(R.string.unit), unitOptions(i?.dimension ?: Dimension.WEIGHT), Modifier.weight(1f))
        }
        if (i != null) f.PackFields(k, i, "unit", "")
        Beside(align = Alignment.Top) {
            f.Pick("store", t(R.string.store), storeOptions(k), Modifier.weight(1f))
            f.MoneyBox("value", t(R.string.worth), Modifier.weight(1f), last = true)
        }
        f.OtherIssues("item", "n", "size", "unit", "store", "value")
        MainButton(
            t(R.string.save),
            {
                val u = f.enum("unit", MeasureUnit.KILOGRAM)
                val n = i?.let { x -> f.number("n")?.let { Qty.of(it, u, f.pack(x, "")) } }
                val v = f.moneyOrZero("value")
                f.issues =
                    listOfNotNull(
                        if (i == null) Issue(Problem.REQUIRED, "item") else null,
                        if (i != null && n == null)
                            Issue(
                                if (u.isPackage && f.pack(i, "") == null) Problem.PACK_SIZE_UNKNOWN
                                else Problem.NOT_A_NUMBER,
                                if (u.isPackage && f.pack(i, "") == null) "size" else "n",
                            )
                        else null,
                        if (v == null) Issue(Problem.NOT_A_NUMBER, "value") else null,
                    )
                if (f.issues.isEmpty())
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.pantry.open(w, op, i!!.id, f["store"], n!!, v!!, b.today)
                    }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
    }
}

@Composable
private fun StoresSheet(b: Books, k: Kitchen, m: ScreenModel, onClose: () -> Unit) {
    var edit by rememberSaveable { mutableStateOf<String?>(null) }
    val old = k.stores.find { it.id == edit }
    val f =
        rememberForm("store$edit") {
            mapOf("name" to (old?.name ?: ""), "hi" to (old?.nameHi ?: ""), "keeper" to (old?.keeper ?: ""))
        }
    Sheet(t(R.string.stores), onClose) {
        if (edit == null) {
            Rows(
                *k.stores
                    .filter { !it.archived }
                    .map { s ->
                        @Composable {
                            Line(
                                s.label(),
                                s.keeper.ifBlank { t(R.string.no_keeper) },
                                value = rs(k.valueIn(s.id)),
                                onClick = { edit = s.id },
                            )
                        }
                    }
                    .toTypedArray()
            )
            MainButton(t(R.string.add_store), { edit = newId() }, icon = Sym.Add, kind = Kind.OUTLINE)
        } else {
            ClosedNote()
            f.Text("name", t(R.string.name))
            f.Text("hi", t(R.string.name_in_hindi), hint = t(R.string.optional))
            f.Text(
                "keeper",
                t(R.string.storekeeper),
                hint = t(R.string.optional),
                caps = KeyboardCapitalization.Words,
                last = true,
            )
            f.OtherIssues("name")
            MainButton(
                t(R.string.save),
                {
                    m.send(f, { edit = null }) { w, op ->
                        m.pantry.saveStore(
                            w,
                            op,
                            (old ?: Store(edit!!, w, "", position = k.stores.size)).copy(
                                name = f["name"].trim(),
                                nameHi = f["hi"].trim(),
                                keeper = f["keeper"].trim(),
                            ),
                        )
                    }
                },
                icon = Sym.Check,
                kind = Kind.DARK,
                busy = m.busy,
            )
            if (old != null && k.stores.count { !it.archived } > 1)
                LinkText(
                    t(R.string.remove_store),
                    {
                        m.send(f, { edit = null }) { w, op ->
                            m.pantry.saveStore(w, "$op:x", old.copy(archived = true))
                        }
                    },
                    tone = Tone.SOFT,
                )
        }
    }
}

/**
 * Goods go from the store to the cook. They were paid for when they were bought, so nothing is added to the expenses.
 * [arg]: the item.
 */
@Composable
private fun IssueToKitchen(arg: String?) =
    WithKitchen(Scr.G22) { b, k ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val saved = t(R.string.issued)
        val near = b.ceremonies.firstOrNull { it.date != null && it.date!! >= b.today } ?: b.ceremonies.lastOrNull()
        var round by rememberSaveable { mutableIntStateOf(0) }
        val f =
            rememberForm("issue$arg:$round") {
                val at =
                    k.stores.firstOrNull { s -> arg != null && k.stock(arg, s.id).quantity.isPositive }
                        ?: k.stores.firstOrNull { k.valueIn(it.id).isPositive }
                        ?: k.stores.firstOrNull()
                mapOf(
                    "item" to if (round == 0) arg ?: "" else "",
                    "store" to (at?.id ?: ""),
                    "ceremony" to (near?.id ?: ""),
                    "way" to "out",
                )
            }
        val i = k.item(f.or("item"))
        val base = i?.let { MeasureUnit.baseOf(it.dimension) }
        val back = f["way"] == "back"
        val here = i?.let { k.stock(it.id, f["store"]) }
        val n = f.number("n")?.let { x -> base?.let { Qty.of(x, it) } }
        val used = k.moves.filter { it.kind == MoveKind.CONSUMED || it.kind == MoveKind.RETURNED_TO_STORE }
        val kg = -used.filter { k.item(it.itemId)?.dimension == Dimension.WEIGHT }.sumQty { it.quantity }
        val held =
            i?.let { x ->
                k.records.reservations
                    .filter {
                        it.itemId == x.id && it.status == ReservationStatus.ACTIVE && it.ceremonyId != f.or("ceremony")
                    }
                    .sumQty { it.quantity }
            } ?: Qty.ZERO
        Page(
            Scr.G22,
            bottom = {
                MainButton(
                    t(if (back) R.string.bring_back else R.string.issue_to_the_kitchen),
                    {
                        if (i == null) f.issues = listOf(Issue(Problem.REQUIRED, "item"))
                        else if (n == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "n"))
                        else
                            m.send(
                                f,
                                {
                                    shell.say(saved)
                                    round++
                                },
                            ) { w, op ->
                                if (back) m.pantry.bringBack(w, op, i.id, f["store"], n, b.today, null, f["who"].trim())
                                else
                                    m.pantry.take(
                                        w,
                                        op,
                                        MoveKind.CONSUMED,
                                        i.id,
                                        f["store"],
                                        n,
                                        b.today,
                                        f.or("ceremony"),
                                        person = f["who"].trim(),
                                        evenIfReserved = f.flag("held"),
                                    )
                            }
                    },
                    icon = Sym.Outbox,
                    busy = m.busy,
                )
            },
        ) {
            block { ClosedNote() }
            block {
                Figure(
                    t(R.string.kitchen_issue_log),
                    Format.qty(kg, Dimension.WEIGHT, LocalLang.current),
                    t(R.string.issue_note),
                    tag = rs(k.consumedValue),
                )
            }
            block {
                Panel(gap = 12.dp) {
                    Chips {
                        Chip(t(R.string.to_the_kitchen), !back, { f["way"] = "out" })
                        Chip(t(R.string.unopened_back), back, { f["way"] = "back" })
                    }
                    f.Pick("store", t(if (back) R.string.to_store else R.string.from_store), storeOptions(k))
                    f.Pick("item", t(R.string.item), if (back) itemOptions(k) else inStockOptions(k, f.or("store")))
                    Beside(align = Alignment.Top) {
                        f.NumberBox(
                            "n",
                            t(R.string.quantity),
                            Modifier.weight(1f),
                            after = base?.let { unit(it) },
                            decimal = true,
                        )
                        f.Text(
                            "who",
                            t(R.string.given_to),
                            Modifier.weight(1f),
                            hint = t(R.string.optional),
                            caps = KeyboardCapitalization.Words,
                            last = true,
                        )
                    }
                    if (!back)
                        f.Pick(
                            "ceremony",
                            t(R.string.ceremony),
                            b.ceremonies.map { Option(it.id, it.label(), dayMonth(it.date)) },
                            none = t(R.string.whole_wedding),
                        )
                    if (i != null && here != null && !back)
                        Txt(t(R.string.there_is, q(here.quantity, i)), Wl.type.mono, Wl.color.good)
                    if (!back && i != null && held.isPositive)
                        f.Toggle("held", t(R.string.take_reserved_too), t(R.string.reserved_elsewhere, q(held, i)))
                    f.issue("quantity")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
                }
            }
            block { f.OtherIssues("item", "n", "quantity", "store", "ceremony") }
            block { Note(t(R.string.no_second_expense), Sym.Verified, Tone.GOOD) }
            val l = used.take(200)
            if (l.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.issued_so_far)) }
                rows(l, { it.id }) { x -> MoveLine(b, k, x, true) }
            }
        }
    }

@Composable
private fun MoveStock() =
    WithKitchen(Scr.G23) { b, k ->
        val m = model()
        val l = k.moves.filter { it.kind == MoveKind.TRANSFER_OUT }
        val stores = k.stores.filter { !it.archived }
        var open by rememberSaveable { mutableStateOf(false) }
        var add by rememberSaveable { mutableStateOf(false) }
        val routes = l.groupBy { it.storeId to k.records.moves.find { p -> p.id == it.pairId }?.storeId }.toList()
        Page(
            Scr.G23,
            bottom = {
                MainButton(
                    t(R.string.move_goods),
                    { open = true },
                    icon = Sym.SwapHoriz,
                    enabled = stores.size > 1 && k.stockValue.isPositive,
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.store_to_venue_shift),
                    stores.size.toString(),
                    t(R.string.move_note),
                    unit = t(R.string.places),
                )
            }
            block {
                Rows(
                    *stores
                        .map { s ->
                            @Composable {
                                Line(
                                    s.label(),
                                    s.keeper.ifBlank { t(R.string.no_keeper) },
                                    value = rs(k.valueIn(s.id)),
                                    onClick = { add = true },
                                )
                            }
                        }
                        .toTypedArray()
                )
            }
            if (routes.isNotEmpty())
                block {
                    Rows(
                        *routes
                            .map { (r, x) ->
                                @Composable {
                                    Line(
                                        k.store(r.first).label() + " → " + k.store(r.second).label(),
                                        listOfNotNull(
                                                x.mapNotNull { it.person.ifBlank { null } }
                                                    .distinct()
                                                    .joinToString(", ")
                                                    .ifBlank { null },
                                                rs(-x.sumMoney { it.value }),
                                            )
                                            .joinToString(" · "),
                                        value = t(R.string.items_n, x.map { it.itemId }.distinct().size),
                                        valueTone = Tone.GOOD,
                                    )
                                }
                            }
                            .toTypedArray()
                    )
                }
            if (l.isEmpty())
                block {
                    Empty(Sym.SwapHoriz, t(R.string.nothing_moved), t(R.string.nothing_moved_note), actionIcon = null)
                }
            else {
                block(gap = 8) { SectionTitle(t(R.string.movements)) }
                rows(l, { it.id }) { x ->
                    val i = k.item(x.itemId)!!
                    Line(
                        i.label(),
                        listOfNotNull(
                                dayMonth(x.date),
                                k.store(x.storeId).label() +
                                    " → " +
                                    k.store(k.records.moves.find { it.id == x.pairId }?.storeId).label(),
                                x.person.ifBlank { null },
                            )
                            .joinToString(" · "),
                        value = q(-x.quantity, i),
                    )
                }
            }
        }
        if (open) {
            val f =
                rememberForm("move${l.size}") {
                    mapOf("from" to (stores.firstOrNull { k.valueIn(it.id).isPositive }?.id ?: ""), "to" to "")
                }
            val i = k.item(f.or("item"))
            val base = i?.let { MeasureUnit.baseOf(it.dimension) }
            val shell = LocalShell.current
            val saved = t(R.string.saved)
            Sheet(t(R.string.move_goods), { open = false }) {
                ClosedNote()
                Beside(align = Alignment.Top) {
                    f.Pick("from", t(R.string.from_store), storeOptions(k), Modifier.weight(1f))
                    f.Pick(
                        "to",
                        t(R.string.to_store),
                        storeOptions(k).filter { it.id != f["from"] },
                        Modifier.weight(1f),
                    )
                }
                f.Pick("item", t(R.string.item), inStockOptions(k, f.or("from")))
                Beside(align = Alignment.Top) {
                    f.NumberBox(
                        "n",
                        t(R.string.quantity),
                        Modifier.weight(1f),
                        after = base?.let { unit(it) },
                        decimal = true,
                    )
                    f.Text(
                        "who",
                        t(R.string.carried_by),
                        Modifier.weight(1f),
                        hint = t(R.string.optional),
                        caps = KeyboardCapitalization.Words,
                        last = true,
                    )
                }
                f.issue("quantity")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
                f.OtherIssues("from", "to", "item", "n", "quantity")
                MainButton(
                    t(R.string.move_goods),
                    {
                        val n = f.number("n")?.let { x -> base?.let { Qty.of(x, it) } }
                        f.issues =
                            listOfNotNull(
                                if (f["to"].isBlank()) Issue(Problem.REQUIRED, "to") else null,
                                if (i == null) Issue(Problem.REQUIRED, "item") else null,
                                if (i != null && n == null) Issue(Problem.NOT_A_NUMBER, "n") else null,
                            )
                        if (f.issues.isEmpty())
                            m.send(
                                f,
                                {
                                    shell.say(saved)
                                    open = false
                                },
                            ) { w, op ->
                                m.pantry.moveStock(w, op, i!!.id, f["from"], f["to"], n!!, b.today, f["who"].trim())
                            }
                    },
                    icon = Sym.SwapHoriz,
                    kind = Kind.DARK,
                    busy = m.busy,
                )
            }
        }
        if (add) StoresSheet(b, k, m) { add = false }
    }

/** Goods leave the store for a reason other than cooking. The reason is always asked. */
@Composable
private fun TakeSheet(b: Books, k: Kitchen, kinds: List<MoveKind>, title: String, m: ScreenModel, onClose: () -> Unit) {
    val f =
        rememberForm("take$title${k.moves.size}") {
            mapOf(
                "store" to (k.stores.firstOrNull { k.valueIn(it.id).isPositive }?.id ?: ""),
                "kind" to kinds.first().name,
            )
        }
    val i = k.item(f.or("item"))
    val base = i?.let { MeasureUnit.baseOf(it.dimension) }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    Sheet(title, onClose) {
        ClosedNote()
        if (kinds.size > 1)
            Chips { kinds.forEach { x -> Chip(x.label(), f["kind"] == x.name, { f["kind"] = x.name }) } }
        f.Pick("store", t(R.string.from_store), storeOptions(k))
        f.Pick("item", t(R.string.item), inStockOptions(k, f.or("store")))
        f.NumberBox("n", t(R.string.quantity), after = base?.let { unit(it) }, decimal = true)
        f.issue("quantity")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
        f.Text("reason", t(if (MoveKind.GIVEN_AWAY in kinds) R.string.given_to else R.string.reason))
        f.Text(
            "who",
            t(R.string.recorded_by),
            hint = t(R.string.optional),
            caps = KeyboardCapitalization.Words,
            last = true,
        )
        f.OtherIssues("store", "item", "n", "quantity", "reason")
        MainButton(
            t(R.string.save),
            {
                val n = f.number("n")?.let { x -> base?.let { Qty.of(x, it) } }
                f.issues =
                    listOfNotNull(
                        if (i == null) Issue(Problem.REQUIRED, "item") else null,
                        if (i != null && n == null) Issue(Problem.NOT_A_NUMBER, "n") else null,
                    )
                if (f.issues.isEmpty())
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.pantry.take(
                            w,
                            op,
                            MoveKind.valueOf(f["kind"]),
                            i!!.id,
                            f["store"],
                            n!!,
                            b.today,
                            reason = f["reason"].trim(),
                            person = f["who"].trim(),
                            evenIfReserved = true,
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
private fun Waste() =
    WithKitchen(Scr.G25) { b, k ->
        val m = model()
        val l = k.moves.filter { it.kind == MoveKind.WASTED || it.kind == MoveKind.DAMAGED }
        var add by rememberSaveable { mutableStateOf(false) }
        val title = t(R.string.record_waste)
        Page(
            Scr.G25,
            bottom = { MainButton(title, { add = true }, icon = Sym.ReportProblem, enabled = k.stockValue.isPositive) },
        ) {
            block { Figure(t(R.string.spoilage_and_spillage), rs(k.wastedValue), t(R.string.waste_note)) }
            if (l.isEmpty())
                block { Empty(Sym.ReportProblem, t(R.string.no_waste), t(R.string.no_waste_note), actionIcon = null) }
            else rows(l, { it.id }) { MoveLine(b, k, it, true) }
            block {
                Rows({
                    Line(
                        t(R.string.impact_on_cash_outflow),
                        t(R.string.already_in_the_bill),
                        plainSub = true,
                        value = rs(Money.ZERO),
                        valueTone = Tone.GOOD,
                    )
                })
            }
        }
        if (add) TakeSheet(b, k, listOf(MoveKind.WASTED, MoveKind.DAMAGED), title, m) { add = false }
    }

@Composable
private fun Leftovers() =
    WithKitchen(Scr.G26) { b, k ->
        val go = LocalGo.current
        val m = model()
        var give by rememberSaveable { mutableStateOf(false) }
        val title = t(R.string.give_away)
        val given = k.moves.filter { it.kind == MoveKind.GIVEN_AWAY }
        Page(
            Scr.G26,
            bottom = {
                ButtonPair(
                    {
                        MainButton(
                            t(R.string.return_to_supplier),
                            { go(Scr.G24) },
                            it,
                            Sym.AssignmentReturn,
                            Kind.OUTLINE,
                        )
                    },
                    {
                        MainButton(title, { give = true }, it, Sym.VolunteerActivism, enabled = k.stockValue.isPositive)
                    },
                )
            },
        ) {
            block {
                Figure(t(R.string.post_wedding_stock), rs(k.stockValue + k.givenValue), t(R.string.leftovers_note))
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.retained_for_home_use),
                            value = rs(k.stockValue),
                            valueTone = Tone.GOOD,
                            onClick = { go(Scr.G21) },
                        )
                    },
                    { Line(t(R.string.donated), value = rs(k.givenValue), valueTone = Tone.GOOD) },
                    { Line(t(R.string.sent_back), value = rs(k.sentBackValue)) },
                    {
                        Line(
                            t(R.string.unaccounted_variance),
                            t(R.string.variance_note),
                            plainSub = true,
                            value = rs(k.adjustedValue, true),
                            valueTone = if (k.adjustedValue.isZero) Tone.GOOD else Tone.WARN,
                        )
                    },
                )
            }
            if (k.inStock.isEmpty())
                block {
                    Empty(Sym.Inventory, t(R.string.store_is_empty), t(R.string.nothing_left_over), actionIcon = null)
                }
            else {
                block(gap = 8) { SectionTitle(t(R.string.still_there)) }
                rows(k.inStock.sortedByDescending { it.value.paise }, { it.item.id }) { x ->
                    Line(x.item.label(), rs(x.value), value = q(x.onHand, x.item), onClick = { go(Scr.G05, x.item.id) })
                }
            }
            if (given.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.donated)) }
                rows(given, { it.id }) { MoveLine(b, k, it, true) }
            }
        }
        if (give) TakeSheet(b, k, listOf(MoveKind.GIVEN_AWAY), title, m) { give = false }
    }

@Composable
private fun Report() =
    WithKitchen(Scr.G29) { b, k ->
        val go = LocalGo.current
        val gross = b.groceryGross()
        val net = b.groceryNet()
        val lines = k.records.lines.filter { l -> k.purchases.any { it.id == l.purchaseId } }
        val by =
            lines
                .groupBy { k.item(it.itemId)?.groupKey }
                .mapValues { (_, l) -> l.sumMoney { it.cost } }
                .toList()
                .sortedByDescending { it.second.paise }
        val cap = b.category(com.wedledger.core.data.Catalogue.categoryId(b.wedding.id, "groceries"))?.cap
        Page(
            Scr.G29,
            bottom = {
                ButtonPair(
                    { MainButton(t(R.string.export), { go(Scr.S284, "kitchen") }, it, Sym.Download, Kind.OUTLINE) },
                    { MainButton(t(R.string.close_grocery_books), { go(Scr.G30) }, it, Sym.TaskAlt) },
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.net_ration_cost),
                    rs(net),
                    t(R.string.grocery_report_note),
                    tag = cap?.let { t(R.string.of_budget, share(net.basisPointsOf(it))) },
                    tagTone = if (cap != null && net > cap) Tone.BAD else Tone.GOOD,
                )
            }
            block {
                Rows(
                    { Line(t(R.string.gross_purchases), value = rs(gross)) },
                    { Line(t(R.string.less_purchase_returns), value = rs(net - gross), valueTone = Tone.GOOD) },
                    { Line(t(R.string.net_grocery_spend), value = rs(net), valueTone = Tone.GOOD) },
                )
            }
            block(gap = 8) { SectionTitle(t(R.string.where_the_goods_went)) }
            block {
                Rows(
                    { Line(t(R.string.consumed_in_kitchen), value = rs(k.consumedValue)) },
                    { Line(t(R.string.left_in_store), value = rs(k.stockValue)) },
                    {
                        Line(
                            t(R.string.still_to_come),
                            value =
                                rs(
                                    k.pendingLines.sumMoney { s ->
                                        s.line.cost -
                                            k.records.moves
                                                .filter { it.lineId == s.line.id && it.kind == MoveKind.RECEIVED }
                                                .sumMoney { it.value }
                                    }
                                ),
                        )
                    },
                    { Line(t(R.string.donated), value = rs(k.givenValue)) },
                    {
                        Line(
                            t(R.string.wasted_or_damaged),
                            value = rs(k.wastedValue),
                            valueTone = if (k.wastedValue.isPositive) Tone.WARN else Tone.PLAIN,
                        )
                    },
                )
            }
            block { Note(t(R.string.stock_is_no_expense)) }
            if (by.isNotEmpty()) {
                val sum = by.sumMoney { it.second }
                block(gap = 8) { SectionTitle(t(R.string.by_group)) }
                rows(by, { it.first ?: "-" }) { (g, x) ->
                    Line(
                        k.records.groups.find { it.key == g }.label(),
                        value = rs(x),
                        below = { Meter((x.basisPointsOf(sum) ?: 0) / 10_000f to Tone.DARK) },
                    )
                }
            }
            val s = b.suppliers.filter { it.billed.isPositive }
            if (s.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.by_supplier)) }
                rows(s, { it.vendor.id }) { x ->
                    Line(
                        x.vendor.name,
                        if (x.billDue.isPositive) t(R.string.due_amount, rs(x.billDue)) else null,
                        value = rs(x.billed),
                        onClick = { go(Scr.G27, x.vendor.id) },
                    )
                }
            }
        }
    }

/** Nothing is closed silently: everything still open is named, and whoever signs is written down. */
@Composable
private fun CloseBooks() =
    WithKitchen(Scr.G30) { b, k ->
        val go = LocalGo.current
        val m = model()
        val p = papers()
        val all = b.suppliers.filter { it.billed.isPositive }
        val settled = all.count { !it.billDue.isPositive }
        val due = all.sumMoney { it.billDue }
        val signed = p?.signOffs.orEmpty().filter { it.what == "groceries" }
        val ready = due.isZero && k.pendingLines.isEmpty()
        var sign by rememberSaveable { mutableStateOf(false) }
        Page(
            Scr.G30,
            bottom = {
                ButtonPair(
                    { MainButton(t(R.string.export), { go(Scr.S284, "kitchen") }, it, Sym.Download, Kind.OUTLINE) },
                    { MainButton(t(R.string.sign_off), { sign = true }, it, Sym.TaskAlt, enabled = ready) },
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.close_ration_books),
                    t(
                        if (ready && signed.isNotEmpty()) R.string.settled
                        else if (ready) R.string.ready_to_close else R.string.still_open
                    ),
                    t(R.string.close_grocery_note),
                    tone = if (ready) Tone.GOOD else Tone.WARN,
                )
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.suppliers_settled),
                            value = "$settled / ${all.size}",
                            valueTone = if (settled == all.size) Tone.GOOD else Tone.WARN,
                            onClick = { go(Scr.G12) },
                        )
                    },
                    {
                        Line(
                            t(R.string.pending_balance),
                            value = rs(due),
                            valueTone = if (due.isPositive) Tone.WARN else Tone.GOOD,
                            onClick = { go(Scr.G28) },
                        )
                    },
                    {
                        Line(
                            t(R.string.deliveries_open),
                            value = k.pendingLines.size.toString(),
                            valueTone = if (k.pendingLines.isEmpty()) Tone.GOOD else Tone.WARN,
                            onClick = { go(Scr.G19) },
                        )
                    },
                    { Line(t(R.string.left_in_store), value = rs(k.stockValue), onClick = { go(Scr.G26) }) },
                    {
                        Line(
                            t(R.string.stock_adds_up),
                            tag = t(if (k.isSound) R.string.verified else R.string.doesnt_add),
                            tagTone = if (k.isSound) Tone.GOOD else Tone.BAD,
                        )
                    },
                )
            }
            if (signed.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.signed_off_by)) }
                rows(signed, { it.id }) { s ->
                    Line(
                        s.who,
                        day(
                            java.time.Instant.ofEpochMilli(s.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        ),
                        icon = Sym.Verified,
                        iconTone = Tone.GOOD,
                    )
                }
            }
            block { m.Refusal() }
        }
        if (sign) {
            val f = rememberForm("sign") { emptyMap() }
            Sheet(t(R.string.sign_off), { sign = false }) {
                ClosedNote()
                Txt(t(R.string.sign_grocery_note), Wl.type.body, Wl.color.soft)
                f.Text("who", t(R.string.name), caps = KeyboardCapitalization.Words, last = true)
                f.OtherIssues("who")
                MainButton(
                    t(R.string.sign_off),
                    {
                        if (f["who"].isBlank()) f.issues = listOf(Issue(Problem.REQUIRED, "who"))
                        else
                            m.send(f, { sign = false }) { w, op ->
                                m.ledger.signOff(w, op, "groceries", f["who"].trim())
                            }
                    },
                    icon = Sym.TaskAlt,
                    kind = Kind.DARK,
                    busy = m.busy,
                )
            }
        }
    }
