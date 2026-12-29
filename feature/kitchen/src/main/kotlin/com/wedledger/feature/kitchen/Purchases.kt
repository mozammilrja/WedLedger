package com.wedledger.feature.kitchen

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.Catalogue
import com.wedledger.core.data.InvoiceLine
import com.wedledger.core.data.NewPayment
import com.wedledger.core.data.NewPurchase
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.Rules
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.inventory.LineState
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.time.LocalDate

internal fun Screens.purchases() {
    screen(Scr.G12) { Suppliers() }
    screen(Scr.G13) { Rates() }
    screen(Scr.G14) { QuickPurchase(it) }
    screen(Scr.G15) { if (it?.startsWith("p:") == true) PurchaseDetail(it.drop(2)) else Invoice(it) }
    screen(Scr.G16) { BillCamera() }
    screen(Scr.G18) { History(it) }
    screen(Scr.G07) { ListReview(it) }
    screen(Scr.G17) { BillReview(it) }
    screen(Scr.G19) { Deliveries() }
    screen(Scr.G20) { Receive(it) }
    screen(Scr.G24) { Returns(it) }
    screen(Scr.G27) { SupplierLedger(it) }
    screen(Scr.G28) { PaySupplier(it) }
}

internal val Books.suppliers
    get() =
        byVendor
            .filter { it.vendor.kind == VendorKind.SUPPLIER && !it.vendor.archived }
            .sortedWith(
                compareByDescending<com.wedledger.core.finance.VendorLine> { it.billDue.paise }
                    .thenBy { it.vendor.name }
            )

@Composable
private fun supplierOptions(b: Books) =
    b.vendors
        .filter { !it.archived && it.kind == VendorKind.SUPPLIER }
        .map { v ->
            Option(
                v.id,
                v.name,
                b.vendorLine(v.id)?.billDue?.takeIf { it.isPositive }?.let { t(R.string.due_amount, rs(it)) }
                    ?: v.trade,
            )
        } + b.vendors.filter { !it.archived && it.kind == VendorKind.VENDOR }.map { Option(it.id, it.name, it.trade) }

@Composable
internal fun itemOptions(k: Kitchen) =
    k.items.map { Option(it.id, it.label(), if (LocalLang.current == Lang.HI) it.name else it.nameHi) }

@Composable
internal fun storeOptions(k: Kitchen) = k.stores.filter { !it.archived }.map { Option(it.id, it.label(), it.keeper) }

private fun groceries(b: Books) = Catalogue.categoryId(b.wedding.id, "groceries")

@Composable
private fun Suppliers() =
    WithKitchen(Scr.G12) { b, _ ->
        val go = LocalGo.current
        val l = b.suppliers
        Page(
            Scr.G12,
            bottom = { MainButton(t(R.string.add_supplier), { go(Scr.S118, "k:SUPPLIER") }, icon = Sym.Add) },
        ) {
            block {
                Figure(
                    t(R.string.kirana_mandi_and_dairy),
                    l.size.toString(),
                    t(R.string.suppliers_note),
                    unit = t(R.string.suppliers),
                    tag = l.sumMoney { it.billDue }.takeIf { it.isPositive }?.let { t(R.string.udhaar_amount, rs(it)) },
                    tagTone = Tone.WARN,
                )
            }
            if (l.isEmpty())
                block {
                    Empty(Sym.Storefront, t(R.string.no_suppliers), t(R.string.no_suppliers_note), actionIcon = null)
                }
            else
                rows(l, { it.vendor.id }) { x ->
                    Line(
                        x.vendor.name,
                        listOf(x.vendor.trade, x.vendor.city).filter { it.isNotBlank() }.joinToString(" · "),
                        value = if (x.billDue.isPositive) rs(x.billDue) else null,
                        tag =
                            t(
                                if (x.billDue.isPositive) R.string.udhaar
                                else if (x.billed.isPositive) R.string.settled else R.string.no_bill_yet
                            ),
                        tagTone =
                            if (x.billDue.isPositive) Tone.WARN else if (x.billed.isPositive) Tone.GOOD else Tone.SOFT,
                        onClick = { go(Scr.G27, x.vendor.id) },
                    )
                }
        }
    }

/** Only the newest price of each supplier counts. The cheapest is first, whatever unit it was quoted in. */
internal fun Kitchen.offers(itemId: String): List<SupplierRate> =
    records.rates
        .filter { it.itemId == itemId }
        .groupBy { it.vendorId }
        .values
        .map { l -> l.maxBy { it.date } }
        .sortedBy { it.rate.share(1_000_000, it.unitMilli) }

@Composable
private fun Rates() =
    WithKitchen(Scr.G13) { b, k ->
        val go = LocalGo.current
        val m = model()
        var add by rememberSaveable { mutableStateOf(false) }
        var open by rememberSaveable { mutableStateOf<String?>(null) }
        val all =
            remember(k) {
                k.records.rates
                    .map { it.itemId }
                    .distinct()
                    .mapNotNull(k::item)
                    .map { it to k.offers(it.id) }
                    .sortedBy { it.first.name }
            }
        fun saves(i: GroceryItem, o: List<SupplierRate>): Money {
            val n = k.line(i.id)?.toBuy ?: Qty.ZERO
            return if (o.size < 2) Money.ZERO
            else n.costAt(o.last().rate, o.last().unitMilli) - n.costAt(o.first().rate, o.first().unitMilli)
        }
        val saving = all.sumMoney { (i, o) -> saves(i, o) }
        Page(Scr.G13, bottom = { MainButton(t(R.string.add_rate), { add = true }, icon = Sym.Add) }) {
            block {
                Figure(
                    t(R.string.side_by_side_quotes),
                    if (saving.isPositive) t(R.string.save_amount, rs(saving)) else t(R.string.items_n, all.size),
                    t(R.string.supplier_rates_note),
                )
            }
            if (all.isEmpty())
                block { Empty(Sym.CompareArrows, t(R.string.no_rates), t(R.string.no_rates_note), actionIcon = null) }
            else
                rows(all, { it.first.id }) { (i, o) ->
                    val best = o.first()
                    Line(
                        i.label(),
                        listOfNotNull(
                                b.vendor(best.vendorId)?.name,
                                t(R.string.quotes_n, o.size),
                                saves(i, o).takeIf { it.isPositive }?.let { t(R.string.save_amount, rs(it)) },
                            )
                            .joinToString(" · "),
                        value = rs(best.rate) + " / " + unit(best.unit),
                        valueTone = Tone.GOOD,
                        tag = if (o.size > 1) t(R.string.best) else null,
                        tagTone = Tone.GOOD,
                        onClick = { open = i.id },
                    )
                }
        }
        open?.let { id ->
            val i = k.item(id) ?: return@let
            val base = MeasureUnit.baseOf(i.dimension)
            Sheet(i.label(), { open = null }) {
                Rows(
                    *k.offers(id)
                        .mapIndexed { n, r ->
                            @Composable {
                                Line(
                                    b.vendor(r.vendorId)?.name.orEmpty(),
                                    listOfNotNull(
                                            dayMonth(r.date),
                                            rs(r.rate) +
                                                " / " +
                                                unit(r.unit) +
                                                if (r.unit.isPackage) " (" + q(Qty(r.unitMilli), i) + ")" else "",
                                            r.note.ifBlank { null },
                                        )
                                        .joinToString(" · "),
                                    value = rs(r.rate.share(base.milli!!, r.unitMilli)) + " / " + unit(base),
                                    valueTone = if (n == 0) Tone.GOOD else Tone.PLAIN,
                                    onClick = {
                                        open = null
                                        go(Scr.G14, "o:${r.id}")
                                    },
                                )
                            }
                        }
                        .toTypedArray()
                )
                Txt(t(R.string.tap_to_buy), Wl.type.label, Wl.color.soft)
            }
        }
        if (add) {
            val f = rememberForm("rate") { mapOf("unit" to MeasureUnit.KILOGRAM.name, "date" to b.today.toString()) }
            val i = k.item(f.or("item"))
            val shell = LocalShell.current
            val saved = t(R.string.saved)
            Sheet(t(R.string.add_rate), { add = false }) {
                ClosedNote()
                f.Pick(
                    "vendor",
                    t(R.string.supplier),
                    supplierOptions(b),
                    addText = t(R.string.add_supplier),
                    onAdd = { go(Scr.S118, "k:SUPPLIER") },
                )
                f.Pick("item", t(R.string.item), itemOptions(k)) { x ->
                    k.item(x)?.let { f["unit"] = MeasureUnit.baseOf(it.dimension).name }
                }
                Beside(align = Alignment.Top) {
                    f.MoneyBox("rate", t(R.string.price), Modifier.weight(1f))
                    f.Pick("unit", t(R.string.per), unitOptions(i?.dimension ?: Dimension.WEIGHT), Modifier.weight(1f))
                }
                if (i != null) f.PackFields(k, i, "unit", "")
                f.Text("note", t(R.string.note), hint = t(R.string.rate_note_hint), last = true)
                f.OtherIssues("vendor", "item", "rate", "unit", "size")
                MainButton(
                    t(R.string.save),
                    {
                        val u = f.enum("unit", MeasureUnit.KILOGRAM)
                        val rate = f.money("rate")
                        val size = i?.let { u.milli ?: f.pack(it, "") }
                        f.issues =
                            listOfNotNull(
                                if (f["vendor"].isBlank()) Issue(Problem.REQUIRED, "vendor") else null,
                                if (i == null) Issue(Problem.REQUIRED, "item") else null,
                                if (rate == null) Issue(Problem.NOT_A_NUMBER, "rate") else null,
                                if (i != null && size == null) Issue(Problem.PACK_SIZE_UNKNOWN, "size") else null,
                            )
                        if (f.issues.isEmpty())
                            m.send(
                                f,
                                {
                                    shell.say(saved)
                                    add = false
                                },
                            ) { w, op ->
                                m.pantry.saveRate(
                                    w,
                                    op,
                                    SupplierRate(
                                        newId(),
                                        w,
                                        f["vendor"],
                                        i!!.id,
                                        rate!!,
                                        u,
                                        size!!,
                                        f.date("date") ?: b.today,
                                        f["note"].trim(),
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
    }

/**
 * What a package holds, asked where a tin, sack or crate is chosen. Sizes that were used before are offered; none is
 * ever assumed. [n] tells the fields of several lines apart.
 */
@Composable
internal fun Form.PackFields(k: Kitchen, i: GroceryItem, unitKey: String, n: String) {
    val u = enum(unitKey, MeasureUnit.baseOf(i.dimension))
    if (!u.isPackage) return
    val known = k.packs(i.id).filter { it.unit == u }
    if (this["in$n"].isBlank() || MeasureUnit.valueOf(this["in$n"]).dimension != i.dimension)
        this["in$n"] = MeasureUnit.baseOf(i.dimension).name
    if (known.isNotEmpty())
        Chips {
            known.forEach { p ->
                val base = MeasureUnit.baseOf(i.dimension)
                val text = Qty(p.milli).inUnitsOf(base.milli!!).toPlainString()
                Chip(
                    "1 " + unit(u) + " = " + q(Qty(p.milli), i),
                    pack(i, n) == p.milli,
                    {
                        this@PackFields["size$n"] = text
                        this@PackFields["in$n"] = base.name
                    },
                )
            }
        }
    Beside(align = Alignment.Top) {
        NumberBox("size$n", t(R.string.one_holds, unit(u)), Modifier.weight(1f), hint = "?", decimal = true)
        Pick("in$n", t(R.string.unit), unitOptions(i.dimension, false), Modifier.weight(1f))
    }
}

internal fun Form.pack(i: GroceryItem, n: String): Long? =
    number("size$n")?.let { Qty.of(it, enum("in$n", MeasureUnit.baseOf(i.dimension))) }?.milli?.takeIf { it > 0 }

/**
 * Buying one thing: how much, from whom, for what. [arg]: i: an item, v: a supplier, o: an offer from the price
 * comparison.
 */
@Composable
private fun QuickPurchase(arg: String?) =
    WithKitchen(Scr.G14) { b, k ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val offer = arg?.takeIf { it.startsWith("o:") }?.let { x -> k.records.rates.find { it.id == x.drop(2) } }
        val first = k.item(offer?.itemId ?: arg?.takeIf { it.startsWith("i:") }?.drop(2))
        val open = first?.let { k.line(it.id)?.toBuy }?.takeIf { it.isPositive }
        val f =
            rememberForm(arg) {
                val u = offer?.unit ?: first?.let { MeasureUnit.baseOf(it.dimension) } ?: MeasureUnit.KILOGRAM
                val size = offer?.unitMilli ?: u.milli
                val n = if (open != null && size != null) open.inUnitsOf(size) else null
                mapOf(
                    "p" to newId(),
                    "e" to newId(),
                    "vendor" to (offer?.vendorId ?: arg?.takeIf { it.startsWith("v:") }?.drop(2) ?: ""),
                    "item" to (first?.id ?: ""),
                    "amount" to (n?.toPlainString() ?: ""),
                    "unit" to u.name,
                    "total" to
                        if (n != null && offer != null) Form.text(Money.of(offer.rate.toDecimal().multiply(n))) else "",
                    "size" to
                        if (offer != null && u.isPackage)
                            Qty(offer.unitMilli)
                                .inUnitsOf(MeasureUnit.baseOf(first!!.dimension).milli!!)
                                .toPlainString()
                        else "",
                    "date" to b.today.toString(),
                    "arrived" to "1",
                    "store" to (k.stores.firstOrNull { !it.archived }?.id ?: ""),
                    "side" to b.wedding.mode.defaultSide.name,
                ) + b.payStart(true)
            }
        val i = k.item(f.or("item"))
        val u = f.enum("unit", MeasureUnit.KILOGRAM)
        val total = f.money("total")
        val n = f.number("amount")?.takeIf { it.signum() > 0 }
        val size = i?.let { u.milli ?: f.pack(it, "") }
        val per = if (n != null && total != null) InvoiceLine.whole("", "", n, u, total).rate else null
        val usual = i?.refRate?.let { r -> i.refUnit?.milli?.let { r to it } }
        fun send(double: Boolean = false) {
            f.issues =
                listOfNotNull(
                    if (f["vendor"].isBlank()) Issue(Problem.REQUIRED, "vendor") else null,
                    if (i == null) Issue(Problem.REQUIRED, "item") else null,
                    if (total == null || !total.isPositive) Issue(Problem.NOT_A_NUMBER, "total") else null,
                    if (n == null) Issue(Problem.NOT_A_NUMBER, "amount") else null,
                    if (i != null && size == null) Issue(Problem.PACK_SIZE_UNKNOWN, "size") else null,
                )
            if (f.issues.isNotEmpty()) return
            val on = f.date("date") ?: b.today
            m.send(
                f,
                { x ->
                    shell.say(saved)
                    go.instead(Scr.G15, "p:$x")
                },
            ) { w, op ->
                val side = f.enum("side", b.wedding.mode.defaultSide)
                m.pantry.buy(
                    w,
                    op,
                    NewPurchase(
                        Purchase(
                            f["p"],
                            w,
                            side,
                            f["vendor"],
                            f["invoice"].trim(),
                            on,
                            f.or("ceremony"),
                            Money.ZERO,
                            total = Money.ZERO,
                            expenseId = f["e"],
                        ),
                        listOf(InvoiceLine.whole(i!!.id, i.name, n!!, u, total!!, size)),
                        groceries(b),
                        payNow = f.paidNow(w, side, total, on),
                        receiveInto = if (f.flag("arrived")) f.or("store") else null,
                        dueOn = f.date("due"),
                        evenIfDouble = double,
                    ),
                )
            }
        }
        Page(
            Scr.G14,
            bottom = {
                if (f.issues.any { it.problem == Problem.DUPLICATE })
                    MainButton(
                        t(R.string.save_anyway),
                        { send(true) },
                        icon = Sym.Warning,
                        kind = Kind.OUTLINE,
                        busy = m.busy,
                    )
                ButtonPair(
                    {
                        MainButton(
                            t(R.string.several_items),
                            { go.instead(Scr.G15, f.or("vendor")?.let { v -> "v:$v" }) },
                            it,
                            Sym.Receipt,
                            Kind.OUTLINE,
                        )
                    },
                    { MainButton(t(R.string.save_purchase), { send() }, it, Sym.Check, busy = m.busy) },
                )
            },
        ) {
            block { ClosedNote() }
            block {
                f.Amount(
                    "total",
                    t(R.string.actual_expense_entry),
                    note =
                        if (per != null)
                            t(R.string.rate_is, rs(per), unit(u)) +
                                (if (usual != null && size != null && !u.isPackage)
                                    " · " + t(R.string.usual_rate_is, rs(usual.first), unit(i.refUnit!!))
                                else "")
                        else t(R.string.whole_amount_note),
                )
            }
            block {
                Panel(gap = 12.dp) {
                    f.Pick(
                        "vendor",
                        t(R.string.supplier),
                        supplierOptions(b),
                        addText = t(R.string.add_supplier),
                        onAdd = { go(Scr.S118, "k:SUPPLIER") },
                    )
                    f.Pick(
                        "item",
                        t(R.string.item),
                        itemOptions(k),
                        addText = t(R.string.add_grocery_item),
                        onAdd = { go(Scr.G04) },
                    ) { x ->
                        k.item(x)?.let { f["unit"] = MeasureUnit.baseOf(it.dimension).name }
                    }
                    Beside(align = Alignment.Top) {
                        f.NumberBox("amount", t(R.string.quantity), Modifier.weight(1f), decimal = true)
                        f.Pick(
                            "unit",
                            t(R.string.unit),
                            unitOptions(i?.dimension ?: Dimension.WEIGHT),
                            Modifier.weight(1f),
                        )
                    }
                    if (i != null) f.PackFields(k, i, "unit", "")
                    if (i != null && n != null && size != null && u.isPackage)
                        Txt("= " + q(Qty.of(n, u, size), i), Wl.type.mono)
                }
            }
            block {
                Panel(gap = 12.dp) {
                    f.PayNow(b, total, t(R.string.paid_already), t(R.string.udhaar_note))
                    if (!f.flag("pay")) f.Date("due", t(R.string.pay_until), optional = true)
                }
            }
            block {
                Panel(gap = 12.dp) {
                    f.Toggle("arrived", t(R.string.goods_have_arrived), t(R.string.goods_note))
                    if (f.flag("arrived")) f.Pick("store", t(R.string.store), storeOptions(k))
                    Beside(align = Alignment.Top) {
                        f.Date("date", t(R.string.date), Modifier.weight(1f))
                        f.Text(
                            "invoice",
                            t(R.string.invoice_number),
                            Modifier.weight(1f),
                            hint = t(R.string.optional),
                            caps = KeyboardCapitalization.Characters,
                            last = true,
                        )
                    }
                    f.Pick(
                        "ceremony",
                        t(R.string.ceremony),
                        b.ceremonies.map { Option(it.id, it.label()) },
                        none = t(R.string.whole_wedding),
                    )
                    if (b.wedding.mode == Mode.BOTH)
                        f.Pick(
                            "side",
                            t(R.string.whose_expense),
                            listOf(Side.SHARED, Side.GROOM, Side.BRIDE).map { Option(it.name, it.label()) },
                        )
                }
            }
            block {
                f.OtherIssues(
                    "total",
                    "vendor",
                    "item",
                    "amount",
                    "unit",
                    "size",
                    "due",
                    "date",
                    "invoice",
                    "store",
                    *PAY_FIELDS,
                )
            }
        }
    }

// ---- an invoice with several lines
/**
 * The lines are kept as text in the form, so nothing typed is lost when the phone is turned: i item, a amount, u unit,
 * r rate, t printed amount, size and in what a package holds, w the words on the bill.
 */
internal fun Form.lineCount() = int("n") ?: 0

internal fun Form.line(k: Kitchen, i: Int): InvoiceLine? {
    val item = k.item(this["i$i"]) ?: return null
    val a = number("a$i")?.takeIf { it.signum() > 0 } ?: return null
    val u = enum("u$i", MeasureUnit.baseOf(item.dimension))
    val size = u.milli ?: pack(item, "$i")
    val rate = money("r$i")
    val printed = money("t$i")
    val name = this["w$i"].ifBlank { item.name }
    return if (rate != null) InvoiceLine(item.id, name, a, u, rate, size, date("d$i"), printed)
    else if (printed != null) InvoiceLine.whole(item.id, name, a, u, printed, size).copy(dueOn = date("d$i")) else null
}

internal fun Form.lines(k: Kitchen) = (0 until lineCount()).filter { this["x$it"] != "1" }.map { it to line(k, it) }

internal fun Form.dropLine(i: Int) = set("x$i", "1")

/**
 * What is asked about the invoice as a whole. The same form checks what was read from a photo. [start] is what is known
 * already.
 */
@Composable
internal fun InvoiceForm(
    scr: Scr,
    key: String?,
    start: Map<String, String>,
    title: @Composable (total: Money, open: Int) -> Unit,
    extra: (PageScope.() -> Unit)? = null,
    /** The photo it was read from. */
    scanId: String? = null,
) =
    WithKitchen(scr) { b, k ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val f =
            rememberForm(key) {
                mapOf(
                    "p" to newId(),
                    "e" to newId(),
                    "date" to b.today.toString(),
                    "arrived" to "1",
                    "store" to (k.stores.firstOrNull { !it.archived }?.id ?: ""),
                    "side" to b.wedding.mode.defaultSide.name,
                    "n" to "0",
                ) + b.payStart(false) + start
            }
        var edit by rememberSaveable { mutableStateOf<Int?>(null) }
        val lines = f.lines(k)
        val good = lines.mapNotNull { it.second }
        val goods = good.sumMoney { it.total }
        val less = f.moneyOrZero("discount")
        val tax = f.moneyOrZero("tax")
        val freight = f.moneyOrZero("freight")
        val sum = if (less == null || tax == null || freight == null) goods else goods - less + tax + freight
        val printed = f.money("printed")
        val off = printed?.minus(sum)
        val round = off?.takeIf { it.paise in -99..99 } ?: Money.ZERO
        val total = sum + round
        val wrong = off != null && off.paise !in -99..99
        fun send(double: Boolean = false) {
            val bad = lines.firstOrNull { it.second == null }
            f.issues =
                listOfNotNull(
                    if (f["vendor"].isBlank()) Issue(Problem.REQUIRED, "vendor") else null,
                    if (lines.isEmpty()) Issue(Problem.REQUIRED, "lines") else null,
                    if (bad != null) Issue(Problem.REQUIRED, "line${bad.first}") else null,
                    if (less == null) Issue(Problem.NOT_A_NUMBER, "discount") else null,
                    if (tax == null) Issue(Problem.NOT_A_NUMBER, "tax") else null,
                    if (freight == null) Issue(Problem.NOT_A_NUMBER, "freight") else null,
                )
            if (f.issues.isNotEmpty()) return
            val on = f.date("date") ?: b.today
            val side = f.enum("side", b.wedding.mode.defaultSide)
            m.send(
                f,
                { x ->
                    shell.say(saved)
                    go.instead(Scr.G15, "p:$x")
                },
            ) { w, op ->
                m.pantry.buy(
                    w,
                    op,
                    NewPurchase(
                        Purchase(
                            f["p"],
                            w,
                            side,
                            f["vendor"],
                            f["invoice"].trim(),
                            on,
                            f.or("ceremony"),
                            goods,
                            less!!,
                            tax!!,
                            freight!!,
                            round,
                            total,
                            f["e"],
                            documentId = f.or("document"),
                            note = f["note"].trim(),
                        ),
                        good,
                        groceries(b),
                        printed,
                        f.paidNow(w, side, total, on),
                        if (f.flag("arrived")) f.or("store") else null,
                        f.date("due"),
                        double,
                        scanId,
                    ),
                )
            }
        }
        Page(
            scr,
            bottom = {
                if (f.issues.any { it.problem == Problem.DUPLICATE })
                    MainButton(
                        t(R.string.save_anyway),
                        { send(true) },
                        icon = Sym.Warning,
                        kind = Kind.OUTLINE,
                        busy = m.busy,
                    )
                ButtonPair(
                    {
                        MainButton(
                            t(R.string.add_line),
                            {
                                val n = f.lineCount()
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
                            t(R.string.save_invoice),
                            { send() },
                            it,
                            Sym.Check,
                            busy = m.busy,
                            enabled = lines.isNotEmpty() && !wrong,
                        )
                    },
                )
            },
        ) {
            block { ClosedNote() }
            block { title(total, lines.count { it.second == null }) }
            extra?.invoke(this)
            block {
                Panel(gap = 12.dp) {
                    f.Pick(
                        "vendor",
                        t(R.string.supplier),
                        supplierOptions(b),
                        addText = t(R.string.add_supplier),
                        onAdd = { go(Scr.S118, "k:SUPPLIER") },
                    )
                    Beside(align = Alignment.Top) {
                        f.Text(
                            "invoice",
                            t(R.string.invoice_number),
                            Modifier.weight(1f),
                            hint = t(R.string.optional),
                            caps = KeyboardCapitalization.Characters,
                        )
                        f.Date("date", t(R.string.date), Modifier.weight(1f))
                    }
                }
            }
            if (lines.isEmpty())
                block { Empty(Sym.Receipt, t(R.string.no_lines), t(R.string.no_lines_note), actionIcon = null) }
            else
                rows(lines, { "l" + it.first }) { (i, l) ->
                    val item = k.item(f["i$i"])
                    Line(
                        item?.label() ?: f["w$i"].ifBlank { t(R.string.choose_item) },
                        if (l == null)
                            listOf(f["w$i"], f["a$i"])
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                                .ifBlank { t(R.string.still_incomplete) }
                        else
                            l.amount.stripTrailingZeros().toPlainString() +
                                " " +
                                unit(l.unit) +
                                " × " +
                                rs(l.rate) +
                                if (l.unit.isPackage && item != null)
                                    " = " + q(Qty.of(l.amount, l.unit, l.packMilli), item)
                                else "",
                        value = l?.let { rs(it.total) },
                        tag =
                            if (l == null) t(R.string.please_check) else if (!l.adds) t(R.string.doesnt_add) else null,
                        tagTone = Tone.WARN,
                        onClick = { edit = i },
                    )
                }
            block {
                Panel(gap = 12.dp) {
                    Beside(align = Alignment.Top) {
                        f.MoneyBox("discount", t(R.string.discount), Modifier.weight(1f))
                        f.MoneyBox("tax", t(R.string.gst_and_cess), Modifier.weight(1f))
                        f.MoneyBox("freight", t(R.string.freight), Modifier.weight(1f))
                    }
                    f.MoneyBox("printed", t(R.string.total_on_the_bill), hint = t(R.string.checks_the_sum))
                }
            }
            block {
                Rows(
                    { Line(t(R.string.lines_n, good.size), value = rs(goods)) },
                    if (tax?.isPositive == true) ({ Line(t(R.string.gst_and_cess), value = rs(tax)) }) else null,
                    if (less?.isPositive == true)
                        ({ Line(t(R.string.discount), value = rs(-less), valueTone = Tone.GOOD) })
                    else null,
                    if (freight?.isPositive == true) ({ Line(t(R.string.freight), value = rs(freight)) }) else null,
                    if (!round.isZero) ({ Line(t(R.string.round_off), value = rs(round, true)) }) else null,
                    {
                        Line(
                            t(
                                if (printed != null && !wrong) R.string.verified_invoice_total
                                else R.string.invoice_total
                            ),
                            value = rs(total),
                            valueTone = if (printed != null && !wrong) Tone.GOOD else Tone.PLAIN,
                        )
                    },
                )
            }
            if (wrong)
                block { Note(t(R.string.bill_mismatch, rs(sum), rs(printed), rs(off, true)), Sym.Warning, Tone.BAD) }
            block {
                Panel(gap = 12.dp) {
                    f.PayNow(b, total, t(R.string.paid_already), t(R.string.udhaar_note))
                    if (!f.flag("pay")) f.Date("due", t(R.string.pay_until), optional = true)
                    f.Toggle("arrived", t(R.string.goods_have_arrived), t(R.string.goods_note))
                    if (f.flag("arrived")) f.Pick("store", t(R.string.store), storeOptions(k))
                    f.Pick(
                        "ceremony",
                        t(R.string.ceremony),
                        b.ceremonies.map { Option(it.id, it.label()) },
                        none = t(R.string.whole_wedding),
                    )
                    if (b.wedding.mode == Mode.BOTH)
                        f.Pick(
                            "side",
                            t(R.string.whose_expense),
                            listOf(Side.SHARED, Side.GROOM, Side.BRIDE).map { Option(it.name, it.label()) },
                        )
                }
            }
            block {
                f.OtherIssues(
                    "vendor",
                    "invoice",
                    "date",
                    "discount",
                    "tax",
                    "freight",
                    "printed",
                    "due",
                    "store",
                    *PAY_FIELDS,
                )
            }
        }
        edit?.let { i -> LineSheet(b, k, f, i) { edit = null } }
    }

@Composable
private fun Invoice(arg: String?) =
    InvoiceForm(
        Scr.G15,
        arg,
        arg?.takeIf { it.startsWith("v:") }?.let { mapOf("vendor" to it.drop(2)) }.orEmpty(),
        title = { total, _ -> Figure(t(R.string.line_item_breakdown), rs(total), t(R.string.invoice_note)) },
    )

/** One line of the bill. Rate and amount are both optional, but one of them is needed: the other follows. */
@Composable
private fun LineSheet(b: Books, k: Kitchen, f: Form, i: Int, onClose: () -> Unit) {
    val go = LocalGo.current
    val x =
        rememberForm("${f.op}:$i") {
            mapOf(
                "item" to f["i$i"],
                "a" to f["a$i"],
                "u" to f["u$i"].ifBlank { MeasureUnit.KILOGRAM.name },
                "r" to f["r$i"],
                "t" to f["t$i"],
                "size" to f["size$i"],
                "in" to f["in$i"],
                "d" to f["d$i"],
            )
        }
    val item = k.item(x.or("item"))
    val u = x.enum("u", MeasureUnit.KILOGRAM)
    val a = x.number("a")
    val rate = x.money("r")
    val now = if (a != null && rate != null) InvoiceLine("", "", a, u, rate).calculated else null
    val fresh = f["i$i"].isBlank() && f["w$i"].isBlank()
    Sheet(
        t(if (fresh) R.string.add_line else R.string.edit_line),
        {
            if (fresh) f.dropLine(i)
            onClose()
        },
    ) {
        if (f["w$i"].isNotBlank()) Txt(t(R.string.written_as, f["w$i"]), Wl.type.body, Wl.color.soft)
        x.Pick(
            "item",
            t(R.string.item),
            itemOptions(k),
            addText = t(R.string.add_grocery_item),
            onAdd = { go(Scr.G04, f.or("w$i")?.let { "n:$it" }) },
        ) { id ->
            k.item(id)?.let { n ->
                if (u.dimension != null && u.dimension != n.dimension) x["u"] = MeasureUnit.baseOf(n.dimension).name
            }
        }
        Beside(align = Alignment.Top) {
            x.NumberBox("a", t(R.string.quantity), Modifier.weight(1f), decimal = true)
            x.Pick("u", t(R.string.unit), unitOptions(item?.dimension ?: Dimension.WEIGHT), Modifier.weight(1f))
        }
        if (item != null) x.PackFields(k, item, "u", "")
        Beside(align = Alignment.Top) {
            x.MoneyBox("r", t(R.string.rate_per, unit(u)), Modifier.weight(1f))
            x.MoneyBox(
                "t",
                t(R.string.amount),
                Modifier.weight(1f),
                hint = now?.let { Form.text(it) } ?: "0",
                last = true,
            )
        }
        x.Date("d", t(R.string.comes_later_on), optional = true)
        x.OtherIssues("item", "a", "u", "size", "r", "t")
        MainButton(
            t(R.string.take_over),
            {
                val size = item?.let { u.milli ?: x.pack(it, "") }
                x.issues =
                    listOfNotNull(
                        if (item == null) Issue(Problem.REQUIRED, "item") else null,
                        if (a == null || a.signum() <= 0) Issue(Problem.NOT_A_NUMBER, "a") else null,
                        if (rate == null && x.money("t") == null) Issue(Problem.REQUIRED, "r") else null,
                        if (item != null && size == null) Issue(Problem.PACK_SIZE_UNKNOWN, "size") else null,
                    )
                if (x.issues.isEmpty()) {
                    val l = if (rate != null) InvoiceLine("", "", a!!, u, rate, size, null, x.money("t")) else null
                    if (l != null && !l.adds) x.issues = listOf(Issue(Problem.TOTAL_MISMATCH, "t", rs(l.calculated)))
                    else {
                        f["i$i"] = x["item"]
                        f["a$i"] = x["a"]
                        f["u$i"] = x["u"]
                        f["r$i"] = x["r"]
                        f["t$i"] = x["t"]
                        f["size$i"] = x["size"]
                        f["in$i"] = x["in"]
                        f["d$i"] = x["d"]
                        onClose()
                    }
                }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
        )
        if (!fresh)
            LinkText(
                t(R.string.remove_line),
                {
                    f.dropLine(i)
                    onClose()
                },
                tone = Tone.SOFT,
            )
    }
}

@Composable
private fun PurchaseDetail(id: String) =
    WithKitchen(Scr.G15) { b, k ->
        val go = LocalGo.current
        val m = model()
        val p = k.records.purchases.find { it.id == id }
        if (p == null)
            Page(Scr.G15) {
                block { Empty(Sym.Receipt, t(R.string.err_not_found), t(R.string.nothing_here_yet), actionIcon = null) }
            }
        else {
            val e = b.expense(p.expenseId)
            val lines = k.linesOf(p)
            val live = p.status == PurchaseStatus.POSTED
            val due = e?.let(b::due) ?: Money.ZERO
            val open = lines.count { !it.isComplete }
            var back by rememberSaveable { mutableStateOf(false) }
            val shell = LocalShell.current
            val saved = t(R.string.saved)
            Page(
                Scr.G15,
                bottom =
                    if (!live) null
                    else
                        ({
                            ButtonPair(
                                {
                                    MainButton(
                                        t(R.string.return_goods),
                                        { go(Scr.G24, "p:$id") },
                                        it,
                                        Sym.AssignmentReturn,
                                        Kind.OUTLINE,
                                    )
                                },
                                {
                                    if (open > 0)
                                        MainButton(
                                            t(R.string.receive_goods),
                                            { go(Scr.G19) },
                                            it,
                                            Sym.LocalShipping,
                                            Kind.DARK,
                                        )
                                    else
                                        MainButton(
                                            if (due.isPositive) t(R.string.pay_amount, rs(due)) else t(R.string.paid),
                                            { go(Scr.G28, p.vendorId) },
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
                    Figure(
                        t(R.string.line_item_breakdown),
                        rs(e?.let(b::net) ?: p.total),
                        listOfNotNull(b.vendor(p.vendorId)?.name, p.invoiceNo.ifBlank { null }, day(p.date))
                            .joinToString(" · "),
                        tag =
                            t(if (!live) R.string.reversed else if (due.isPositive) R.string.udhaar else R.string.paid),
                        tagTone = if (!live) Tone.BAD else if (due.isPositive) Tone.WARN else Tone.GOOD,
                    )
                }
                rows(lines, { it.line.id }) { s ->
                    val i = k.item(s.line.itemId)!!
                    Line(
                        i.label(),
                        s.line.entered +
                            " " +
                            unit(s.line.unit) +
                            " × " +
                            rs(s.line.rate) +
                            if (s.line.unit.isPackage) " = " + q(s.line.quantity, i) else "",
                        value = rs(s.line.lineTotal),
                        tag =
                            if (s.isComplete)
                                (if (s.returned.isPositive) t(R.string.sent_back_n, q(s.returned, i))
                                else t(R.string.received))
                            else t(R.string.open_n, q(s.pending, i)),
                        tagTone =
                            if (s.isComplete) (if (s.returned.isPositive) Tone.SOFT else Tone.GOOD) else Tone.WARN,
                        plainTag = true,
                        onClick = if (live && !s.isComplete) ({ go(Scr.G20, s.line.id) }) else ({ go(Scr.G05, i.id) }),
                    )
                }
                block {
                    Rows(
                        { Fact(t(R.string.goods), rs(p.goods)) },
                        if (p.discount.isPositive) ({ Fact(t(R.string.discount), rs(-p.discount)) }) else null,
                        if (p.tax.isPositive) ({ Fact(t(R.string.gst_and_cess), rs(p.tax)) }) else null,
                        if (p.freight.isPositive) ({ Fact(t(R.string.freight), rs(p.freight)) }) else null,
                        if (!p.roundOff.isZero) ({ Fact(t(R.string.round_off), rs(p.roundOff, true)) }) else null,
                        { Fact(t(R.string.invoice_total), rs(p.total)) },
                        e?.let { x ->
                            b.credits(x)
                                .sumMoney { it.amount }
                                .takeIf { it.isPositive }
                                ?.let { c -> { Fact(t(R.string.returns_and_credits), rs(-c), Tone.GOOD) } }
                        },
                        { Fact(t(R.string.paid), rs(e?.let(b::paid)), Tone.GOOD) },
                        { Fact(t(R.string.still_due), rs(due), if (due.isPositive) Tone.BAD else Tone.GOOD) },
                    )
                }
                block {
                    Note(
                        t(R.string.one_expense_note),
                        Sym.Verified,
                        Tone.GOOD,
                        action = { SmallButton(t(R.string.open), { go(Scr.S082, p.expenseId) }) },
                    )
                }
                if (live && lines.none { it.returned.isPositive })
                    block { LinkText(t(R.string.take_invoice_back), { back = true }, tone = Tone.SOFT) }
                block { m.Refusal() }
            }
            if (back) {
                val f = rememberForm("back$id") { emptyMap() }
                Sheet(t(R.string.take_invoice_back), { back = false }) {
                    Txt(t(R.string.take_invoice_back_note), Wl.type.body, Wl.color.soft)
                    f.Text("reason", t(R.string.why_changed), last = true)
                    f.OtherIssues("reason")
                    MainButton(
                        t(R.string.take_back),
                        {
                            m.send(
                                f,
                                {
                                    shell.say(saved)
                                    back = false
                                },
                            ) { w, op ->
                                m.pantry.reversePurchase(w, op, id, f["reason"].trim())
                            }
                        },
                        icon = Sym.Undo,
                        kind = Kind.DANGER,
                        busy = m.busy,
                    )
                }
            }
        }
    }

@Composable
private fun BillCamera() {
    val go = LocalGo.current
    val p = papers()
    val l = p?.scans.orEmpty().filter { it.kind == ScanKind.GROCERY_BILL && it.status != ScanStatus.DISCARDED }
    Page(
        Scr.G16,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.choose_photos), { go(Scr.S306, "bill") }, it, Sym.PhotoLibrary, Kind.OUTLINE) },
                { MainButton(t(R.string.photograph), { go(Scr.S302, "bill") }, it, Sym.DocumentScanner) },
            )
        },
    ) {
        block { Figure(t(R.string.smart_scan_offline), "EN + HI", t(R.string.bill_scan_note)) }
        block {
            Rows(
                { Line(t(R.string.ocr_engine_en_hi), tag = t(R.string.on_this_phone), tagTone = Tone.GOOD) },
                { Line(t(R.string.arithmetic_check), tag = t(R.string.on), tagTone = Tone.GOOD) },
                {
                    Line(
                        t(R.string.default_payment_state),
                        t(R.string.never_paid_by_itself),
                        plainSub = true,
                        tag = t(R.string.to_review),
                        tagTone = Tone.WARN,
                    )
                },
            )
        }
        if (l.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.scanned_bills)) }
            rows(l, { it.id }) { s ->
                Line(
                    t(
                        when (s.status) {
                            ScanStatus.POSTED -> R.string.posted
                            ScanStatus.UNREADABLE -> R.string.unreadable
                            else -> R.string.waiting_for_review
                        }
                    ),
                    day(java.time.Instant.ofEpochMilli(s.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()),
                    arrow = true,
                    onClick = {
                        if (s.status == ScanStatus.POSTED) go(Scr.G15, "p:${s.resultId}") else go(Scr.G17, s.id)
                    },
                )
            }
        }
    }
}

/** [arg]: v: one supplier. */
@Composable
private fun History(arg: String?) =
    WithKitchen(Scr.G18) { b, k ->
        val go = LocalGo.current
        val who = arg?.takeIf { it.startsWith("v:") }?.drop(2)
        val f = rememberForm("bills$arg") { mapOf("s" to "all") }
        val mine = k.purchases.filter { who == null || it.vendorId == who }
        fun due(p: Purchase) = b.expense(p.expenseId)?.let(b::due) ?: Money.ZERO
        fun net(p: Purchase) = b.expense(p.expenseId)?.let(b::net) ?: Money.ZERO
        val paid = mine.sumMoney { net(it) - due(it) }
        val open = mine.sumMoney(::due)
        val back =
            k.records.purchases.filter {
                it.status == PurchaseStatus.REVERSED &&
                    (who == null || it.vendorId == who) &&
                    b.wedding.mode.shows(it.side)
            }
        val l =
            when (f["s"]) {
                "due" -> mine.filter { due(it).isPositive }
                "paid" -> mine.filter { !due(it).isPositive }
                "back" -> back.sortedByDescending { it.date }
                else -> mine
            }
        Page(
            Scr.G18,
            bottom = {
                MainButton(
                    t(R.string.add_grocery_purchase),
                    { go(Scr.G14, who?.let { "v:$it" }) },
                    icon = Sym.AddShoppingCart,
                )
            },
        ) {
            block {
                Figure(
                    who?.let { b.vendor(it)?.name } ?: t(R.string.all_confirmed_bills),
                    mine.size.toString(),
                    t(R.string.bills_note),
                    unit = t(R.string.bills),
                )
            }
            block {
                Rows(
                    { Line(t(R.string.paid_of_the_bills), value = rs(paid), valueTone = Tone.GOOD) },
                    {
                        Line(
                            t(R.string.credit_bills_udhaar),
                            value = rs(open),
                            valueTone = if (open.isPositive) Tone.WARN else Tone.GOOD,
                        )
                    },
                    {
                        Line(
                            t(R.string.total_confirmed_purchases),
                            t(R.string.after_returns),
                            value = rs(paid + open),
                            valueTone = Tone.GOOD,
                        )
                    },
                )
            }
            block {
                Chips {
                    Chip(t(R.string.all), f["s"] == "all", { f["s"] = "all" })
                    Chip(t(R.string.udhaar), f["s"] == "due", { f["s"] = "due" })
                    Chip(t(R.string.paid), f["s"] == "paid", { f["s"] = "paid" })
                    if (back.isNotEmpty()) Chip(t(R.string.taken_back), f["s"] == "back", { f["s"] = "back" })
                }
            }
            if (l.isEmpty())
                block { Empty(Sym.Receipt, t(R.string.no_purchases), t(R.string.no_purchases_note), actionIcon = null) }
            else
                rows(l, { it.id }) { p ->
                    val d = due(p)
                    Line(
                        b.vendor(p.vendorId)?.name.orEmpty(),
                        listOfNotNull(
                                dayMonth(p.date),
                                p.invoiceNo.ifBlank { null },
                                t(R.string.items_n, k.records.lines.count { it.purchaseId == p.id }),
                            )
                            .joinToString(" · "),
                        value = rs(if (p.status == PurchaseStatus.REVERSED) p.total else net(p)),
                        struck = p.status == PurchaseStatus.REVERSED,
                        tag =
                            t(
                                if (p.status == PurchaseStatus.REVERSED) R.string.reversed
                                else if (!d.isPositive) R.string.paid
                                else if (d == net(p)) R.string.udhaar else R.string.partial
                            ),
                        tagTone =
                            if (p.status == PurchaseStatus.REVERSED) Tone.SOFT
                            else if (d.isPositive) Tone.WARN else Tone.GOOD,
                        plainTag = true,
                        onClick = { go(Scr.G15, "p:${p.id}") },
                    )
                }
        }
    }

@Composable
private fun Deliveries() =
    WithKitchen(Scr.G19) { b, k ->
        val go = LocalGo.current
        val m = model()
        val split =
            k.purchases.filter { p ->
                k.linesOf(p).any { !it.isComplete } || k.linesOf(p).any { it.line.dueOn != null }
            }
        val l = split.flatMap(k::linesOf)
        val open = k.pendingLines
        val done = l.filter { it.isComplete }
        var none by rememberSaveable { mutableStateOf<String?>(null) }
        fun from(s: LineState) =
            b.vendor(k.records.purchases.find { it.id == s.line.purchaseId }?.vendorId)?.name.orEmpty()
        Page(Scr.G19) {
            block {
                Figure(
                    t(R.string.split_lot_tracking),
                    if (l.isEmpty()) "0" else "${done.size} / ${l.size}",
                    t(R.string.deliveries_note),
                    unit = t(R.string.delivered),
                )
            }
            if (open.isEmpty())
                block {
                    Empty(
                        Sym.LocalShipping,
                        t(R.string.nothing_on_the_way),
                        t(R.string.nothing_on_the_way_note),
                        actionIcon = null,
                    )
                }
            else
                rows(open, { it.line.id }) { s ->
                    val i = k.item(s.line.itemId)!!
                    val late = s.line.dueOn?.let { it < b.today } == true
                    Line(
                        i.label() + " · " + q(s.pending, i),
                        listOfNotNull(
                                from(s),
                                s.line.dueOn?.let { t(R.string.due_on, dayMonth(it)) },
                                if (s.received.isPositive) t(R.string.received_n, q(s.received, i)) else null,
                            )
                            .joinToString(" · "),
                        tag = t(if (late) R.string.overdue else R.string.to_come),
                        tagTone = if (late) Tone.BAD else Tone.WARN,
                        onClick = { go(Scr.G20, s.line.id) },
                        below = {
                            Chips {
                                SmallButton(t(R.string.receive_goods), { go(Scr.G20, s.line.id) }, kind = Kind.DARK)
                                SmallButton(t(R.string.wont_come), { none = s.line.id }, kind = Kind.OUTLINE)
                            }
                        },
                    )
                }
            if (done.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.delivered)) }
                rows(done, { "d" + it.line.id }) { s ->
                    val i = k.item(s.line.itemId)!!
                    Line(
                        i.label() + " · " + q(s.line.quantity, i),
                        from(s),
                        tag = t(R.string.delivered),
                        tagTone = Tone.GOOD,
                        onClick = { go(Scr.G15, "p:${s.line.purchaseId}") },
                    )
                }
            }
        }
        none?.let { id ->
            val s = open.find { it.line.id == id }
            if (s != null) ShortSheet(b, k, s, m) { none = null }
        }
    }

/** What was billed but never came: the supplier credits it, and the order is closed. */
@Composable
private fun ShortSheet(b: Books, k: Kitchen, s: LineState, m: ScreenModel, onClose: () -> Unit) {
    val i = k.item(s.line.itemId)!!
    val p = k.records.purchases.find { it.id == s.line.purchaseId }
    val e = b.expense(p?.expenseId)
    val value =
        s.line.cost -
            k.records.moves.filter { it.lineId == s.line.id && it.kind == MoveKind.RECEIVED }.sumMoney { it.value }
    val over = e?.let { (value - b.due(it)).orZeroIfNegative() } ?: Money.ZERO
    val f = rememberForm("short${s.line.id}") { mapOf("refund" to if (over.isPositive) "1" else "0") }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    Sheet(t(R.string.wont_come), onClose) {
        Txt(t(R.string.short_note, q(s.pending, i), i.label(), rs(value)), Wl.type.body)
        if (over.isPositive)
            f.Toggle("refund", t(R.string.money_comes_back), t(R.string.money_comes_back_note, rs(over)))
        f.Text("reason", t(R.string.reason), last = true)
        f.OtherIssues("reason")
        MainButton(
            t(R.string.reduce_the_bill),
            {
                m.send(
                    f,
                    {
                        shell.say(saved)
                        onClose()
                    },
                ) { w, op ->
                    m.pantry.shortage(w, op, s.line.id, b.today, f["reason"].trim(), f.flag("refund"))
                }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
    }
}

/** The storekeeper's check: what was billed, what was really weighed. [arg]: the line of the invoice. */
@Composable
private fun Receive(arg: String?) =
    WithKitchen(Scr.G20) { b, k ->
        val go = LocalGo.current
        val m = model()
        var now by rememberSaveable { mutableStateOf(arg ?: k.pendingLines.firstOrNull()?.line?.id) }
        val s = k.pendingLines.find { it.line.id == now }
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        var pick by rememberSaveable { mutableStateOf(false) }
        var short by rememberSaveable { mutableStateOf(false) }
        if (s == null)
            Page(Scr.G20) {
                block {
                    Empty(
                        Sym.Verified,
                        t(R.string.nothing_on_the_way),
                        t(R.string.nothing_on_the_way_note),
                        t(R.string.all_bills),
                        null,
                    ) {
                        go(Scr.G18)
                    }
                }
            }
        else {
            val i = k.item(s.line.itemId)!!
            val base = MeasureUnit.baseOf(i.dimension)
            val f =
                rememberForm("in${s.line.id}:${s.received.milli}") {
                    mapOf(
                        "q" to s.pending.inUnitsOf(base.milli!!).toPlainString(),
                        "store" to (k.stores.firstOrNull { !it.archived }?.id ?: ""),
                        "date" to b.today.toString(),
                    )
                }
            val q = f.number("q")?.let { Qty.of(it, base) }
            val less = q?.let { (s.pending - it).orZeroIfNegative() } ?: Qty.ZERO
            val match = q?.let {
                (it.milli.toBigInteger() * 10_000.toBigInteger() / s.pending.milli.toBigInteger()).toInt()
            }
            Page(
                Scr.G20,
                bottom = {
                    MainButton(
                        t(R.string.put_into_store),
                        {
                            if (q == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "q"))
                            else
                                m.send(
                                    f,
                                    {
                                        shell.say(saved)
                                        if (less.isPositive) short = true else go.back()
                                    },
                                ) { w, op ->
                                    m.pantry.receive(
                                        w,
                                        op,
                                        s.line.id,
                                        f["store"],
                                        q,
                                        f.date("date") ?: b.today,
                                        f["batch"].trim(),
                                        f.date("expiry"),
                                        f["who"].trim(),
                                    )
                                }
                        },
                        icon = Sym.Verified,
                        busy = m.busy,
                    )
                },
            ) {
                block { ClosedNote() }
                block {
                    Figure(
                        t(R.string.storekeeper_sign_off),
                        i.label(),
                        t(R.string.receive_note),
                        onClick = if (k.pendingLines.size > 1) ({ pick = true }) else null,
                    )
                }
                block {
                    Rows(
                        { Line(t(R.string.billed_and_open), value = q(s.pending, i)) },
                        {
                            Line(
                                t(R.string.weighed_vs_billed_match),
                                value = match?.let { share(it) } ?: "—",
                                valueTone = if (match == 10_000) Tone.GOOD else Tone.WARN,
                            )
                        },
                        if (less.isPositive) ({ Line(t(R.string.shortage), value = q(less, i), valueTone = Tone.WARN) })
                        else null,
                    )
                }
                block {
                    Panel(gap = 12.dp) {
                        Beside(align = Alignment.Top) {
                            f.NumberBox(
                                "q",
                                t(R.string.weighed),
                                Modifier.weight(1f),
                                after = unit(base),
                                decimal = true,
                            )
                            f.Pick("store", t(R.string.store), storeOptions(k), Modifier.weight(1f))
                        }
                        Beside(align = Alignment.Top) {
                            f.Text("batch", t(R.string.batch), Modifier.weight(1f), hint = t(R.string.optional))
                            f.Date("expiry", t(R.string.best_before_date), Modifier.weight(1f), optional = true)
                        }
                        Beside(align = Alignment.Top) {
                            f.Text(
                                "who",
                                t(R.string.checked_by),
                                Modifier.weight(1f),
                                caps = KeyboardCapitalization.Words,
                                last = true,
                            )
                            f.Date("date", t(R.string.date), Modifier.weight(1f))
                        }
                    }
                }
                block {
                    f.OtherIssues("q", "store", "batch", "expiry", "date")
                    f.issue("quantity")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
                }
            }
        }
        if (pick)
            ChooseSheet(
                t(R.string.deliveries),
                k.pendingLines.map { x ->
                    Option(x.line.id, k.item(x.line.itemId).label(), q(x.pending, k.item(x.line.itemId)!!))
                },
                now,
                { pick = false },
            ) {
                now = it
                pick = false
            }
        if (short)
            Ask(
                t(R.string.rest_is_missing),
                t(R.string.rest_is_missing_note),
                t(R.string.comes_later),
                { go.back() },
                {
                    short = false
                    go(Scr.G19)
                },
            )
    }

/** Unopened goods go back: out of the store and off the bill. [arg]: p: a purchase. */
@Composable
private fun Returns(arg: String?) =
    WithKitchen(Scr.G24) { b, k ->
        val go = LocalGo.current
        val m = model()
        val only = arg?.takeIf { it.startsWith("p:") }?.drop(2)
        val moves = k.moves.filter { it.kind == MoveKind.RETURNED_TO_SUPPLIER }
        val credit = b.groceryBills().sumMoney { e -> b.credits(e).sumMoney { it.amount } }
        var open by rememberSaveable { mutableStateOf<String?>(null) }
        val can =
            k.purchases
                .filter { only == null || it.id == only }
                .flatMap(k::linesOf)
                .filter { (it.received - it.returned).isPositive && k.stock(it.line.itemId).quantity.isPositive }
        Page(Scr.G24) {
            block {
                Figure(
                    t(R.string.unopened_tin_and_bori_return),
                    rs(-credit),
                    t(R.string.returns_note),
                    tone = if (credit.isPositive) Tone.GOOD else Tone.PLAIN,
                )
            }
            if (can.isEmpty())
                block {
                    Empty(
                        Sym.AssignmentReturn,
                        t(R.string.nothing_to_return),
                        t(R.string.nothing_to_return_note),
                        t(R.string.all_bills),
                        null,
                    ) {
                        go(Scr.G18)
                    }
                }
            else {
                block(gap = 8) { SectionTitle(t(R.string.can_be_returned)) }
                rows(can, { it.line.id }) { s ->
                    val i = k.item(s.line.itemId)!!
                    val p = k.records.purchases.find { it.id == s.line.purchaseId }!!
                    Line(
                        i.label(),
                        listOfNotNull(b.vendor(p.vendorId)?.name, dayMonth(p.date), p.invoiceNo.ifBlank { null })
                            .joinToString(" · "),
                        value = q(minOf(s.received - s.returned, k.stock(i.id).quantity), i),
                        arrow = true,
                        onClick = { open = s.line.id },
                    )
                }
            }
            if (moves.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.returned_goods)) }
                rows(moves, { it.id }) { MoveLine(b, k, it, true) }
            }
        }
        open?.let { id ->
            val s = can.find { it.line.id == id }
            if (s != null) SendBackSheet(b, k, s, m) { open = null }
        }
    }

@Composable
private fun SendBackSheet(b: Books, k: Kitchen, s: LineState, m: ScreenModel, onClose: () -> Unit) {
    val i = k.item(s.line.itemId)!!
    val base = MeasureUnit.baseOf(i.dimension)
    val stores = k.stores.filter { k.stock(i.id, it.id).quantity.isPositive }
    val e = b.expense(k.records.purchases.find { it.id == s.line.purchaseId }?.expenseId)
    val f =
        rememberForm("ret${s.line.id}:${s.returned.milli}") {
            mapOf("store" to (stores.firstOrNull()?.id ?: ""), "date" to b.today.toString(), "refund" to "1")
        }
    val q = f.number("q")?.let { Qty.of(it, base) }
    val worth = q?.let { s.line.cost.share(it.milli, (s.line.quantity.milli).coerceAtLeast(1)) }
    val credit = if (f["credit"].isBlank()) worth else f.money("credit")
    val over = if (e != null && credit != null) (credit - b.due(e)).orZeroIfNegative() else Money.ZERO
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    Sheet(t(R.string.return_item, i.label()), onClose) {
        ClosedNote()
        f.Pick(
            "store",
            t(R.string.from_store),
            stores.map { x -> Option(x.id, x.label(), q(k.stock(i.id, x.id).quantity, i)) },
        )
        Beside(align = Alignment.Top) {
            f.NumberBox(
                "q",
                t(R.string.quantity),
                Modifier.weight(1f),
                hint = (s.received - s.returned).inUnitsOf(base.milli!!).toPlainString(),
                after = unit(base),
                decimal = true,
            )
            f.MoneyBox(
                "credit",
                t(R.string.supplier_credits),
                Modifier.weight(1f),
                hint = worth?.let { Form.text(it) } ?: "0",
            )
        }
        if (over.isPositive)
            f.Toggle("refund", t(R.string.money_comes_back), t(R.string.money_comes_back_note, rs(over)))
        f.Text("reason", t(R.string.reason), hint = t(R.string.unopened), last = true)
        f.issue("quantity")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
        f.OtherIssues("q", "store", "quantity", "credit", "reason")
        MainButton(
            t(R.string.return_goods),
            {
                if (q == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "q"))
                else if (credit == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "credit"))
                else
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.pantry.sendBack(
                            w,
                            op,
                            s.line.id,
                            f["store"],
                            q,
                            credit,
                            f.date("date") ?: b.today,
                            f["reason"].trim(),
                            over.isPositive && f.flag("refund"),
                        )
                    }
            },
            icon = Sym.AssignmentReturn,
            kind = Kind.DARK,
            busy = m.busy,
        )
    }
}

/** One line of a supplier's account. Bills add to it, payments and returns take away. */
private data class Turn(
    val id: String,
    val on: LocalDate,
    val at: Long,
    val title: Int,
    val detail: String,
    val amount: Money,
    val open: Pair<Scr, String>?,
)

@Composable
private fun SupplierLedger(id: String?) =
    WithKitchen(Scr.G27) { b, k ->
        val go = LocalGo.current
        var now by rememberSaveable { mutableStateOf(id ?: b.suppliers.firstOrNull()?.vendor?.id) }
        val v = b.vendorLine(now)
        var pick by rememberSaveable { mutableStateOf(false) }
        val a = LocalActions.current
        if (v == null)
            Page(Scr.G27) {
                block {
                    Empty(
                        Sym.MenuBook,
                        t(R.string.no_suppliers),
                        t(R.string.no_suppliers_note),
                        t(R.string.add_supplier),
                    ) {
                        go(Scr.S118, "k:SUPPLIER")
                    }
                }
            }
        else {
            val turns =
                remember(b, now) {
                    val bills = b.expenses.filter { it.vendorId == now }
                    (bills.map { e ->
                            Turn(
                                "e" + e.id,
                                e.date,
                                e.createdAt,
                                R.string.bill,
                                e.invoiceNo,
                                e.amount,
                                k.purchases.find { it.expenseId == e.id }?.let { Scr.G15 to "p:${it.id}" }
                                    ?: (Scr.S082 to e.id),
                            )
                        } +
                            bills.flatMap { e ->
                                b.credits(e).map { c ->
                                    Turn("c" + c.id, c.date, c.at, R.string.return_or_credit, c.reason, -c.amount, null)
                                }
                            } +
                            b.counted
                                .filter { it.vendorId == now }
                                .map { p ->
                                    Turn(
                                        "p" + p.id,
                                        p.date,
                                        p.createdAt,
                                        R.string.payment,
                                        p.reference,
                                        -(p.amount - b.refunded(p)),
                                        Scr.S093 to p.id,
                                    )
                                })
                        .sortedWith(compareBy({ it.on }, { it.at }))
                }
            val running =
                remember(turns) {
                    var x = Money.ZERO
                    turns.map {
                        x += it.amount
                        it to x
                    }
                }
            val gross = turns.filter { it.title == R.string.bill }.sumMoney { it.amount }
            val balance = running.lastOrNull()?.second ?: Money.ZERO
            val vendor = v.vendor
            Page(
                Scr.G27,
                bottom = {
                    ButtonPair(
                        {
                            MainButton(
                                t(R.string.add_grocery_purchase),
                                { go(Scr.G14, "v:${vendor.id}") },
                                it,
                                Sym.Add,
                                Kind.OUTLINE,
                            )
                        },
                        {
                            MainButton(
                                t(R.string.pay),
                                { go(Scr.G28, vendor.id) },
                                it,
                                Sym.Payments,
                                enabled = v.billDue.isPositive,
                            )
                        },
                    )
                },
            ) {
                block {
                    Figure(
                        vendor.name,
                        rs(if (balance.isNegative) -balance else balance),
                        t(R.string.ledger_note),
                        unit = t(if (balance.isNegative) R.string.paid_ahead else R.string.due),
                        tag = t(R.string.change),
                        onClick = { pick = true },
                    )
                }
                block {
                    Rows(
                        { Line(t(R.string.gross_purchases), value = rs(gross)) },
                        {
                            Line(
                                t(R.string.returns_and_part_payments),
                                value = rs(balance - gross),
                                valueTone = Tone.GOOD,
                            )
                        },
                        {
                            Line(
                                t(if (balance.isNegative) R.string.paid_ahead else R.string.net_payable_balance),
                                value = rs(if (balance.isNegative) -balance else balance),
                                valueTone = if (balance.isPositive) Tone.WARN else Tone.GOOD,
                            )
                        },
                    )
                }
                if (vendor.phone.isNotBlank())
                    block {
                        Rows(
                            {
                                Line(
                                    vendor.phone,
                                    vendor.contact,
                                    icon = Sym.Call,
                                    arrow = true,
                                    onClick = { a.dial(vendor.phone) },
                                )
                            },
                            {
                                Line(
                                    t(R.string.supplier_details),
                                    icon = Sym.Storefront,
                                    arrow = true,
                                    onClick = { go(Scr.S119, vendor.id) },
                                )
                            },
                        )
                    }
                if (running.isEmpty())
                    block {
                        Empty(Sym.MenuBook, t(R.string.no_purchases), t(R.string.no_purchases_note), actionIcon = null)
                    }
                else {
                    block(gap = 8) { SectionTitle(t(R.string.bill_by_bill)) }
                    rows(running.asReversed(), { it.first.id }) { (x, sum) ->
                        Line(
                            t(x.title),
                            listOf(dayMonth(x.on), x.detail).filter { it.isNotBlank() }.joinToString(" · "),
                            value = rs(x.amount, true),
                            valueTone = if (x.amount.isNegative) Tone.GOOD else Tone.PLAIN,
                            tag = t(R.string.balance_is, rs(sum)),
                            plainTag = true,
                            onClick = x.open?.let { (s, i) -> { go(s, i) } },
                        )
                    }
                }
            }
        }
        if (pick)
            ChooseSheet(
                t(R.string.supplier),
                b.suppliers.map { x ->
                    Option(
                        x.vendor.id,
                        x.vendor.name,
                        if (x.billDue.isPositive) t(R.string.due_amount, rs(x.billDue)) else null,
                    )
                },
                now,
                { pick = false },
            ) {
                now = it
                pick = false
            }
    }

/** Settles bills that are already in the books. A payment is never another expense. */
@Composable
private fun PaySupplier(id: String?) =
    WithKitchen(Scr.G28) { b, _ ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val owed = b.suppliers.filter { it.billDue.isPositive }
        val f =
            rememberForm("pay$id") {
                val v = id ?: owed.firstOrNull()?.vendor?.id
                mapOf(
                    "id" to newId(),
                    "vendor" to (v ?: ""),
                    "amount" to Form.text(b.vendorLine(v)?.billDue?.takeIf { it.isPositive }),
                    "method" to Method.UPI.name,
                    "payer" to b.defaultPayer(),
                    "date" to b.today.toString(),
                )
            }
        val v = b.vendorLine(f.or("vendor"))
        val amount = f.money("amount")
        val bills =
            b.expenses
                .filter { it.vendorId == f.or("vendor") && b.due(it).isPositive }
                .sortedWith(compareBy({ it.date }, { it.createdAt }))
        val split = amount?.let { a -> Rules.oldestFirst(a, bills.map { it.id to b.due(it) }) }.orEmpty()
        val rest = amount?.minus(split.map { it.second }.total())
        fun send(double: Boolean = false) {
            val a = amount
            if (a == null || !a.isPositive) {
                f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
                return
            }
            val x = v ?: return
            m.send(
                f,
                {
                    shell.say(saved)
                    go.instead(Scr.G27, x.vendor.id)
                },
            ) { w, op ->
                m.ledger.pay(
                    w,
                    op,
                    NewPayment(
                        Payment(
                                f["id"],
                                w,
                                bills.firstOrNull()?.side ?: x.vendor.side,
                                a,
                                f.date("date") ?: b.today,
                                f.enum("method", Method.UPI),
                                x.vendor.name,
                                vendorId = x.vendor.id,
                                reference = f["ref"].trim(),
                            )
                            .paidFrom(f["payer"]),
                        split,
                        double,
                    ),
                )
            }
        }
        Page(
            Scr.G28,
            bottom = {
                if (f.issues.any { it.problem == Problem.DUPLICATE })
                    MainButton(
                        t(R.string.save_anyway),
                        { send(true) },
                        icon = Sym.Warning,
                        kind = Kind.OUTLINE,
                        busy = m.busy,
                    )
                MainButton(
                    t(R.string.record_payment),
                    { send() },
                    icon = Sym.Payments,
                    enabled = v != null,
                    busy = m.busy,
                )
            },
        ) {
            block { ClosedNote() }
            if (owed.isEmpty() && id == null)
                block { Empty(Sym.TaskAlt, t(R.string.no_udhaar), t(R.string.no_udhaar_note), actionIcon = null) }
            block {
                f.Amount(
                    "amount",
                    t(R.string.settle_credit_balance),
                    note = v?.let { t(R.string.open_amount, rs(it.billDue)) },
                )
            }
            block {
                Panel(gap = 12.dp) {
                    f.Pick("vendor", t(R.string.supplier), supplierOptions(b)) { x ->
                        f["amount"] = Form.text(b.vendorLine(x)?.billDue?.takeIf { it.isPositive })
                    }
                    Beside(align = Alignment.Top) {
                        f.Pick(
                            "method",
                            t(R.string.payment_mode),
                            Method.entries.map { Option(it.name, it.label()) },
                            Modifier.weight(1f),
                        )
                        f.Text(
                            "ref",
                            t(R.string.utr_ref),
                            Modifier.weight(1f),
                            hint = t(R.string.optional),
                            caps = KeyboardCapitalization.Characters,
                            last = true,
                        )
                    }
                    Beside(align = Alignment.Top) {
                        f.Pick("payer", t(R.string.paid_from), payerOptions(b), Modifier.weight(1f))
                        f.Date("date", t(R.string.date), Modifier.weight(1f))
                    }
                }
            }
            if (v != null && amount != null)
                block {
                    Rows(
                        *(split.map { (e, x) ->
                                @Composable {
                                    val y = b.expense(e)!!
                                    Line(
                                        y.invoiceNo.ifBlank { t(R.string.bill_of, dayMonth(y.date)) },
                                        t(if (b.due(y) == x) R.string.settled_by_this else R.string.partly_settled),
                                        value = rs(x),
                                        valueTone = Tone.GOOD,
                                    )
                                }
                            } +
                                listOfNotNull<@Composable () -> Unit>(
                                    {
                                        Line(
                                            t(R.string.remaining_after_pay),
                                            value = rs((v.billDue - amount).orZeroIfNegative()),
                                            valueTone = if (v.billDue > amount) Tone.WARN else Tone.GOOD,
                                        )
                                    },
                                    if (rest?.isPositive == true)
                                        ({
                                            Line(t(R.string.stays_as_advance), value = rs(rest), valueTone = Tone.INFO)
                                        })
                                    else null,
                                ))
                            .toTypedArray()
                    )
                }
            block { Note(t(R.string.payment_no_expense), Sym.Verified, Tone.GOOD) }
            block { f.OtherIssues("amount", "vendor", "date", *PAY_FIELDS) }
        }
    }
