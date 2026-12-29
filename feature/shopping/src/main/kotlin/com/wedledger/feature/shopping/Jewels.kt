package com.wedledger.feature.shopping

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.Catalogue
import com.wedledger.core.data.NewExpense
import com.wedledger.core.data.Things
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.JewelMath
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

internal fun Screens.jewels() {
    screen(Scr.S169) { Vault() }
    screen(Scr.S170) { MetalRates() }
    screen(Scr.S171) { Orders() }
    screen(Scr.S178) { Custody() }
}

/** A quantity's thousandth of a gram is a milligram, so weights are written the same way everywhere. */
@Composable internal fun grams(mg: Long) = Format.qty(Qty(mg), Dimension.WEIGHT, LocalLang.current)

private fun gramText(mg: Long) = if (mg == 0L) "" else Qty(mg).inUnitsOf(1_000).toPlainString()

@Composable
internal fun Metal.label() =
    t(
        when (this) {
            Metal.GOLD -> R.string.gold
            Metal.SILVER -> R.string.silver
            Metal.PLATINUM -> R.string.platinum
            Metal.DIAMOND -> R.string.diamond
            Metal.GEMSTONE -> R.string.gemstone
            Metal.OTHER -> R.string.other
        }
    )

@Composable private fun Jewellery.purity() = JewelMath.carat(metal, fineness) ?: metal.label()

internal val Jewellery.live
    get() = status != ShoppingStatus.RETURNED

@Composable
private fun Vault() =
    shop(Scr.S169) { b, x ->
        val m = model()
        var open by rememberSaveable { mutableStateOf<String?>(null) }
        val l = x.jewellery.sortedWith(compareBy({ !it.live }, { it.family }, { it.name }))
        val live = l.filter { it.live }
        val gold = live.filter { it.metal == Metal.GOLD }
        val places = live.map { it.custody }.filter { it.isNotBlank() }.distinct()
        Page(Scr.S169, bottom = { MainButton(t(R.string.add_jewellery), { open = newId() }, icon = Sym.Add) }) {
            block {
                Figure(
                    t(R.string.jewellery_vault),
                    grams(gold.sumOf { it.netMg }),
                    t(
                        R.string.jewels_note,
                        live.size,
                        places.joinToString(", ").ifBlank { t(R.string.place_not_noted) },
                    ),
                    tag =
                        if (gold.isEmpty()) null
                        else t(R.string.huid_n_of, gold.count { it.huid.isNotBlank() }, gold.size),
                    tagTone = if (gold.all { it.huid.isNotBlank() }) Tone.GOOD else Tone.WARN,
                )
            }
            if (l.isEmpty())
                block { Empty(Sym.Diamond, t(R.string.no_jewellery), t(R.string.no_jewellery_note), actionIcon = null) }
            else
                rows(l, { it.id }) { j ->
                    val worth = j.total ?: JewelMath.price(j)?.total
                    Line(
                        j.name,
                        listOfNotNull(
                                if (j.netMg > 0) grams(j.netMg) else null,
                                j.purity(),
                                j.huid.ifBlank { null }?.let { "HUID $it" },
                                j.custody.ifBlank { null },
                            )
                            .joinToString(" · "),
                        plainSub = true,
                        value = if (j.family) t(R.string.heirloom) else worth?.let { rs(it) } ?: "—",
                        valueTone = if (j.expenseId == null) Tone.SOFT else Tone.PLAIN,
                        tag = if (j.family) null else j.status.label(),
                        tagTone = j.status.tone,
                        soft = !j.live,
                        onClick = { open = j.id },
                    )
                }
        }
        open?.let { id -> JewelSheet(b, x, l.find { it.id == id }, id, m) { open = null } }
    }

/**
 * One piece with everything that stands on a jeweller's bill. The price is worked out in front of the user and can be
 * compared with the printed one.
 */
@Composable
internal fun JewelSheet(b: Books, x: Things, old: Jewellery?, id: String, m: ScreenModel, onClose: () -> Unit) {
    val go = LocalGo.current
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    var post by rememberSaveable { mutableStateOf(false) }
    val bill = old?.expenseId?.let(b::expense)
    val f =
        rememberForm(id) {
            val mode = old?.makingMode ?: MakingMode.PERCENT
            mapOf(
                "name" to (old?.name ?: ""),
                "whom" to (old?.forWhom ?: ForWhom.BRIDE).name,
                "metal" to (old?.metal ?: Metal.GOLD).name,
                "fine" to (if (old == null) 916 else old.fineness)?.toString().orEmpty(),
                "net" to gramText(old?.netMg ?: 0),
                "gross" to gramText(old?.grossMg ?: 0),
                "rate" to Form.text(old?.ratePerGram ?: x.rate(Metal.GOLD, 916)?.perGram),
                "mode" to mode.name,
                "making" to
                    (old?.making
                        ?.takeIf { it > 0 }
                        ?.let { java.math.BigDecimal(it).movePointLeft(2).stripTrailingZeros().toPlainString() } ?: ""),
                "waste" to
                    (old?.wastageBp
                        ?.takeIf { it > 0 }
                        ?.let { java.math.BigDecimal(it).movePointLeft(2).stripTrailingZeros().toPlainString() } ?: ""),
                "stones" to Form.text(old?.stones?.takeIf { it.isPositive }),
                "hall" to Form.text(old?.hallmarkFee?.takeIf { it.isPositive }),
                "less" to Form.text(old?.discount?.takeIf { it.isPositive }),
                "tax" to java.math.BigDecimal(old?.taxBp ?: 300).movePointLeft(2).stripTrailingZeros().toPlainString(),
                "huid" to (old?.huid ?: ""),
                "vendor" to (old?.vendorId ?: ""),
                "family" to if (old?.family == true) "1" else "0",
                "custody" to (old?.custody ?: ""),
                "ceremony" to (old?.ceremonyId ?: ""),
                "status" to (old?.status ?: ShoppingStatus.TO_BUY).name,
                "note" to (old?.note ?: ""),
                "date" to b.today.toString(),
            ) + b.payStart(true)
        }
    val metal = f.enum("metal", Metal.GOLD)
    val mode = f.enum("mode", MakingMode.PERCENT)
    val family = f.flag("family")
    val fine = f.int("fine")
    fun mg(k: String) = if (f[k].isBlank()) 0L else JewelMath.milligrams(f.number(k))
    fun make(w: String): Jewellery? {
        val net = mg("net")
        val gross = if (f["gross"].isBlank()) net else mg("gross")
        val making =
            if (f["making"].isBlank()) 0L
            else f.number("making")?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() }
        val waste = if (f["waste"].isBlank()) 0 else f.bp("waste")
        val tax = if (f["tax"].isBlank()) 0 else f.bp("tax")
        val stones = f.moneyOrZero("stones")
        val hall = f.moneyOrZero("hall")
        val less = f.moneyOrZero("less")
        f.issues =
            listOfNotNull(
                if (f["name"].isBlank()) Issue(Problem.REQUIRED, "name") else null,
                if (net == null) Issue(Problem.NOT_A_NUMBER, "net") else null,
                if (gross == null) Issue(Problem.NOT_A_NUMBER, "gross") else null,
                if (making == null) Issue(Problem.NOT_A_NUMBER, "making") else null,
                if (waste == null) Issue(Problem.NOT_A_NUMBER, "waste") else null,
                if (tax == null) Issue(Problem.NOT_A_NUMBER, "tax") else null,
                if (stones == null) Issue(Problem.NOT_A_NUMBER, "stones") else null,
                if (hall == null) Issue(Problem.NOT_A_NUMBER, "hall") else null,
                if (less == null) Issue(Problem.NOT_A_NUMBER, "less") else null,
                if (f["rate"].isNotBlank() && f.money("rate") == null) Issue(Problem.NOT_A_NUMBER, "rate") else null,
            )
        if (f.issues.isNotEmpty()) return null
        return (old ?: Jewellery(id, w, b.wedding.mode.defaultSide, "", ForWhom.BRIDE, metal)).copy(
            name = f["name"].trim(),
            forWhom = f.enum("whom", ForWhom.BRIDE),
            metal = metal,
            fineness = fine.takeIf { JewelMath.purities(metal).any { p -> p.first == it } },
            netMg = net!!,
            grossMg = gross!!,
            ratePerGram = f.or("rate")?.let { f.money("rate") },
            makingMode = mode,
            making = making!!,
            wastageBp = waste!!,
            stones = stones!!,
            hallmarkFee = hall!!,
            discount = less!!,
            taxBp = tax!!,
            huid = f["huid"].trim().uppercase(),
            vendorId = f.or("vendor"),
            family = family,
            custody = f["custody"].trim(),
            ceremonyId = f.or("ceremony"),
            status = f.enum("status", ShoppingStatus.TO_BUY),
            note = f["note"].trim(),
        )
    }
    val now =
        remember(f["net"], f["rate"], f["mode"], f["making"], f["waste"], f["stones"], f["hall"], f["less"], f["tax"]) {
            val rate = f.money("rate")
            val net = mg("net")
            if (rate == null || net == null || net == 0L) null
            else
                runCatching {
                        JewelMath.price(
                            net,
                            rate,
                            mode,
                            f.number("making")?.movePointRight(2)?.toLong() ?: 0,
                            f.bp("waste") ?: 0,
                            f.moneyOrZero("stones") ?: Money.ZERO,
                            f.moneyOrZero("hall") ?: Money.ZERO,
                            f.moneyOrZero("less") ?: Money.ZERO,
                            f.bp("tax") ?: 0,
                        )
                    }
                    .getOrNull()
        }
    Sheet(t(if (old == null) R.string.add_jewellery else R.string.edit), onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            f.Text("name", t(R.string.what_is_it), hint = t(R.string.jewel_hint))
            Beside(align = Alignment.Top) {
                f.Pick(
                    "metal",
                    t(R.string.metal_or_stone),
                    Metal.entries.map { Option(it.name, it.label()) },
                    Modifier.weight(1f),
                ) { v ->
                    val n = Metal.valueOf(v)
                    f["fine"] =
                        JewelMath.purities(n)
                            .let { p -> p.find { it.first == 916 } ?: p.firstOrNull() }
                            ?.first
                            ?.toString()
                            .orEmpty()
                    x.rate(n, f.int("fine") ?: 0)?.let { f["rate"] = Form.text(it.perGram) }
                }
                if (JewelMath.purities(metal).isNotEmpty())
                    f.Pick(
                        "fine",
                        t(R.string.purity),
                        JewelMath.purities(metal).map { (n, s) -> Option(n.toString(), "$s · $n") },
                        Modifier.weight(1f),
                    ) { v ->
                        x.rate(metal, v.toInt())?.let { f["rate"] = Form.text(it.perGram) }
                    }
            }
            Beside(align = Alignment.Top) {
                f.NumberBox("net", t(R.string.net_weight), Modifier.weight(1f), after = "g", decimal = true)
                f.NumberBox(
                    "gross",
                    t(R.string.with_stones),
                    Modifier.weight(1f),
                    hint = f["net"].ifBlank { "0" },
                    after = "g",
                    decimal = true,
                )
            }
            f.Toggle("family", t(R.string.is_heirloom), t(R.string.is_heirloom_note))
            if (!family) {
                f.Pick(
                    "vendor",
                    t(R.string.jeweller),
                    b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                    none = t(R.string.not_chosen),
                    addText = t(R.string.add_vendor),
                    onAdd = { go(Scr.S118) },
                )
                f.MoneyBox("rate", t(R.string.rate_per_gram), hint = t(R.string.not_known))
                Caps(t(R.string.making_charge))
                Chips {
                    MakingMode.entries.forEach { c ->
                        Chip(
                            t(
                                when (c) {
                                    MakingMode.PERCENT -> R.string.percent_of_metal
                                    MakingMode.PER_GRAM -> R.string.per_gram
                                    MakingMode.FLAT -> R.string.flat
                                }
                            ),
                            mode == c,
                            { f["mode"] = c.name },
                        )
                    }
                }
                Beside(align = Alignment.Top) {
                    f.Text(
                        "making",
                        t(R.string.making),
                        Modifier.weight(1f),
                        hint = "0",
                        type = androidx.compose.ui.text.input.KeyboardType.Decimal,
                        before = if (mode == MakingMode.PERCENT) null else "₹",
                        after = if (mode == MakingMode.PERCENT) "%" else null,
                        max = 12,
                    )
                    f.NumberBox("waste", t(R.string.wastage), Modifier.weight(1f), after = "%", decimal = true)
                }
                Beside(align = Alignment.Top) {
                    f.MoneyBox("stones", t(R.string.stones), Modifier.weight(1f))
                    f.MoneyBox("hall", t(R.string.hallmark_fee), Modifier.weight(1f))
                }
                Beside(align = Alignment.Top) {
                    f.MoneyBox("less", t(R.string.discount), Modifier.weight(1f))
                    f.NumberBox("tax", "GST", Modifier.weight(1f), after = "%", decimal = true)
                }
                if (now != null)
                    Rows(
                        { Fact(t(R.string.metal_value), rs(now.metal)) },
                        if ((now.making + now.wastage).isPositive)
                            ({ Fact(t(R.string.making_and_wastage), rs(now.making + now.wastage)) })
                        else null,
                        { Fact("GST", rs(now.tax)) },
                        { Fact(t(R.string.worked_out_price), rs(now.total), Tone.GOOD) },
                    )
                Caps(t(R.string.status))
                Chips {
                    listOf(ShoppingStatus.TO_BUY, ShoppingStatus.ORDERED, ShoppingStatus.READY, ShoppingStatus.BOUGHT)
                        .forEach { s -> Chip(s.label(), f["status"] == s.name, { f["status"] = s.name }) }
                }
            }
            Beside(align = Alignment.Top) {
                f.Text(
                    "huid",
                    "HUID",
                    Modifier.weight(1f),
                    hint = "AB12CD",
                    caps = KeyboardCapitalization.Characters,
                    max = 12,
                )
                f.Pick(
                    "whom",
                    t(R.string.for_whom),
                    ForWhom.entries.map { Option(it.name, it.label()) },
                    Modifier.weight(1f),
                )
            }
            f.Text("custody", t(R.string.where_it_is_kept), hint = t(R.string.custody_hint))
            f.Pick(
                "ceremony",
                t(R.string.worn_at),
                b.ceremonies.map { Option(it.id, it.label()) },
                none = t(R.string.not_chosen),
            )
            f.Text("note", t(R.string.note), hint = t(R.string.optional), last = true)
            if (bill != null)
                Rows(
                    {
                        Line(
                            t(R.string.price_paid_or_owed),
                            dayMonth(bill.date),
                            value = rs(b.net(bill)),
                            arrow = true,
                            onClick = { go(Scr.S082, bill.id) },
                        )
                    },
                    if (b.due(bill).isPositive)
                        ({
                            Line(
                                t(R.string.still_due),
                                value = rs(b.due(bill)),
                                valueTone = Tone.BAD,
                                arrow = true,
                                onClick = { go(Scr.S092, "e:${bill.id}") },
                            )
                        })
                    else null,
                )
            f.issue("weight")?.let { Note(t(R.string.net_above_gross), Sym.Error, Tone.BAD) }
            f.OtherIssues(
                "name",
                "net",
                "gross",
                "weight",
                "rate",
                "making",
                "waste",
                "stones",
                "hall",
                "less",
                "tax",
                "price",
                *PAY_FIELDS,
            )
        }
        MainButton(
            t(R.string.save),
            {
                if (make("") != null)
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.registry.save(w, op, make(w)!!)
                    }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
        if (!family && bill == null)
            MainButton(
                t(R.string.enter_the_price),
                {
                    if (make("") != null) {
                        if (f["price"].isBlank()) f["price"] = Form.text(now?.total)
                        post = true
                    }
                },
                icon = Sym.ReceiptLong,
                kind = Kind.OUTLINE,
            )
        if (old != null && old.expenseId == null)
            LinkText(
                t(R.string.remove_from_list),
                { m.send(f, { onClose() }) { w, op -> m.registry.remove(w, "$op:x", old) } },
                tone = Tone.SOFT,
            )
    }
    if (post)
        BuySheet(
            b,
            f,
            f["name"],
            "jewellery",
            m,
            { double ->
                { w, op ->
                    val j = make(w)!!
                    val total = f.money("price")!!
                    val on = f.date("date") ?: b.today
                    val p = JewelMath.price(j)
                    m.registry.buyJewellery(
                        w,
                        op,
                        j,
                        NewExpense(
                            Expense(
                                newId(),
                                w,
                                j.side,
                                j.name,
                                total,
                                on,
                                Catalogue.categoryId(w, "jewellery"),
                                j.ceremonyId,
                                j.vendorId,
                                invoiceNo = f["invoice"].trim(),
                                billed = f["invoice"].isNotBlank(),
                                taxBp = j.taxBp.takeIf { it > 0 },
                                tax =
                                    if (p != null && p.total == total) p.tax
                                    else total.taxInside(j.taxBp).takeIf { it.isPositive },
                            ),
                            payNow = f.paidNow(w, j.side, total, on),
                            evenIfDouble = double,
                        ),
                    )
                }
            },
            { post = false },
        ) {
            shell.say(saved)
            post = false
            onClose()
        }
}

/** Prices the family wrote down. The app never fetches any, so each one carries its day. */
@Composable
private fun MetalRates() =
    shop(Scr.S170) { b, x ->
        val m = model()
        var add by rememberSaveable { mutableStateOf(false) }
        val newest =
            x.rates
                .groupBy { it.metal to it.fineness }
                .values
                .map { l -> l.maxBy { it.date } }
                .sortedWith(compareBy({ it.metal }, { -it.fineness }))
        val g22 = x.rate(Metal.GOLD, 916)
        val g24 = x.rate(Metal.GOLD, 999)
        val main = g22?.perGram ?: g24?.let { JewelMath.convert(it.perGram, 999, 916) }
        val guessed = g22 == null && g24 != null
        val age = (g22 ?: g24)?.let { java.time.temporal.ChronoUnit.DAYS.between(it.date, b.today) }
        val makers =
            x.jewellery
                .filter { it.live && !it.family && it.vendorId != null }
                .mapNotNull { j -> JewelMath.makingBp(j)?.takeIf { it > 0 }?.let { j to it } }
                .sortedBy { it.second }
        val gold = x.jewellery.filter { it.live && it.metal == Metal.GOLD }
        Page(Scr.S170, bottom = { MainButton(t(R.string.enter_todays_rate), { add = true }, icon = Sym.EditNote) }) {
            block {
                Figure(
                    t(R.string.n22k_benchmark_10g),
                    main?.let { rs(it * 10L) } ?: "—",
                    if (main == null) t(R.string.metal_rates_note)
                    else if (guessed) t(R.string.worked_out_from_24k)
                    else g24?.let { t(R.string.rate_24k, rs(it.perGram * 10L)) } ?: t(R.string.metal_rates_note),
                    tag = age?.let { if (it == 0L) t(R.string.today) else t(R.string.days_old_n, it) },
                    tagTone = if ((age ?: 0) > 3) Tone.WARN else Tone.SOFT,
                )
            }
            if (newest.isEmpty())
                block {
                    Empty(Sym.Monitoring, t(R.string.no_rates), t(R.string.no_metal_rates_note), actionIcon = null)
                }
            else
                rows(newest, { it.id }) { r ->
                    Line(
                        r.metal.label() + " " + (JewelMath.carat(r.metal, r.fineness) ?: r.fineness.toString()),
                        listOfNotNull(dayMonth(r.date), r.source.ifBlank { null }).joinToString(" · "),
                        value =
                            if (r.metal == Metal.SILVER) rs(r.perGram * 1_000L) + " / kg"
                            else rs(r.perGram * 10L) + " / 10 g",
                    )
                }
            if (makers.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.making_charges_compared)) }
                rows(makers, { "m" + it.first.id }) { (j, bp) ->
                    Line(
                        b.vendor(j.vendorId)?.name.orEmpty(),
                        j.name,
                        plainSub = true,
                        value = pct(bp),
                        valueTone = if (bp == makers.first().second) Tone.GOOD else Tone.PLAIN,
                    )
                }
            }
            block {
                Rows({
                    Line(
                        t(R.string.bis_huid_verification),
                        t(R.string.huid_note),
                        plainSub = true,
                        value = "${gold.count { it.huid.isNotBlank() }} / ${gold.size}",
                        valueTone = if (gold.all { it.huid.isNotBlank() }) Tone.GOOD else Tone.WARN,
                    )
                })
            }
        }
        if (add) {
            val f =
                rememberForm("mrate") {
                    mapOf("metal" to Metal.GOLD.name, "fine" to "916", "per" to "10", "date" to b.today.toString())
                }
            val metal = f.enum("metal", Metal.GOLD)
            Sheet(t(R.string.enter_todays_rate), { add = false }) {
                ClosedNote()
                Beside(align = Alignment.Top) {
                    f.Pick(
                        "metal",
                        t(R.string.metal),
                        listOf(Metal.GOLD, Metal.SILVER, Metal.PLATINUM).map { Option(it.name, it.label()) },
                        Modifier.weight(1f),
                    ) { v ->
                        val n = Metal.valueOf(v)
                        f["fine"] = JewelMath.purities(n).first().first.toString()
                        f["per"] = if (n == Metal.SILVER) "1000" else "10"
                    }
                    f.Pick(
                        "fine",
                        t(R.string.purity),
                        JewelMath.purities(metal).map { (n, s) -> Option(n.toString(), "$s · $n") },
                        Modifier.weight(1f),
                    )
                }
                Beside(align = Alignment.Top) {
                    f.MoneyBox("rate", t(R.string.price), Modifier.weight(1f))
                    f.Pick(
                        "per",
                        t(R.string.per),
                        listOf(Option("1", "1 g"), Option("10", "10 g"), Option("1000", "1 kg")),
                        Modifier.weight(1f),
                    )
                }
                Beside(align = Alignment.Top) {
                    f.Date("date", t(R.string.date), Modifier.weight(1f))
                    f.Text(
                        "source",
                        t(R.string.from_whom),
                        Modifier.weight(1f),
                        hint = t(R.string.optional),
                        last = true,
                    )
                }
                f.OtherIssues("rate")
                MainButton(
                    t(R.string.save),
                    {
                        val r = f.money("rate")
                        if (r == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "rate"))
                        else
                            m.send(f, { add = false }) { w, op ->
                                m.registry.save(
                                    w,
                                    op,
                                    MetalRate(
                                        newId(),
                                        w,
                                        metal,
                                        f.int("fine") ?: 999,
                                        r.share(1, (f.int("per") ?: 1).toLong()),
                                        f.date("date") ?: b.today,
                                        f["source"].trim(),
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

@Composable
private fun Orders() =
    shop(Scr.S171) { b, x ->
        val go = LocalGo.current
        val m = model()
        var open by rememberSaveable { mutableStateOf<String?>(null) }
        val l = x.jewellery.filter { it.live && !it.family && it.vendorId != null }.sortedBy { it.status }
        val ids = l.mapNotNull { it.vendorId }.distinct()
        val v = ids.mapNotNull(b::vendorLine)
        val paid = v.sumMoney { it.paid }
        val due = v.sumMoney { it.due }
        Page(
            Scr.S171,
            bottom = {
                ButtonPair(
                    { MainButton(t(R.string.order), { open = newId() }, it, Sym.Add, Kind.OUTLINE) },
                    {
                        MainButton(
                            t(R.string.pay_an_advance),
                            {
                                go(
                                    Scr.S092,
                                    (v.firstOrNull { x2 -> x2.due.isPositive } ?: v.firstOrNull())?.let {
                                        "v:${it.vendor.id}"
                                    },
                                )
                            },
                            it,
                            Sym.Payments,
                            enabled = v.isNotEmpty(),
                        )
                    },
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.jeweller_advances),
                    rs(paid),
                    t(
                        R.string.orders_note,
                        l.count { it.status == ShoppingStatus.ORDERED || it.status == ShoppingStatus.READY },
                        rs(due),
                    ),
                )
            }
            if (l.isEmpty())
                block { Empty(Sym.ReceiptLong, t(R.string.no_orders), t(R.string.no_orders_note), actionIcon = null) }
            else
                rows(l, { it.id }) { j ->
                    val e = j.expenseId?.let(b::expense)
                    Line(
                        j.name,
                        listOfNotNull(
                                b.vendor(j.vendorId)?.name,
                                e?.let { t(R.string.paid_amount, rs(b.paid(it))) },
                                e?.let(b::due)?.takeIf { it.isPositive }?.let { t(R.string.due_amount, rs(it)) },
                            )
                            .joinToString(" · "),
                        plainSub = true,
                        value = (j.total ?: JewelMath.price(j)?.total)?.let { rs(it) } ?: "—",
                        tag = j.status.label(),
                        tagTone = j.status.tone,
                        onClick = { open = j.id },
                    )
                }
            val free = b.advances.filter { it.first.vendorId in ids }
            if (free.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.advances_no_bill)) }
                rows(free, { "a" + it.first.id }) { (p, r) ->
                    Line(
                        p.payee,
                        dayMonth(p.date),
                        value = rs(r),
                        valueTone = Tone.INFO,
                        onClick = { go(Scr.S093, p.id) },
                    )
                }
            }
        }
        open?.let { id -> JewelSheet(b, x, l.find { it.id == id }, id, m) { open = null } }
    }

@Composable
private fun Custody() =
    shop(Scr.S178) { b, x ->
        val m = model()
        var policy by rememberSaveable { mutableStateOf(false) }
        val l = x.jewellery.filter { it.live && it.status != ShoppingStatus.TO_BUY }
        fun covered(j: Jewellery) = j.policyNo.isNotBlank() && j.insuredUntil?.let { it >= b.today } != false
        val last = b.wedding.endDate ?: b.wedding.startDate
        val active = l.filter(::covered)
        val sum = active.sumMoney { it.insuredFor ?: Money.ZERO }
        val early = active.filter { j -> last != null && j.insuredUntil != null && j.insuredUntil!! < last }
        val places = l.groupBy { it.custody.trim() }.toList().sortedBy { it.first.isBlank() }
        var open by rememberSaveable { mutableStateOf<String?>(null) }
        Page(
            Scr.S178,
            bottom = {
                MainButton(
                    t(R.string.enter_a_policy),
                    { policy = true },
                    icon = Sym.VerifiedUser,
                    enabled = l.isNotEmpty(),
                )
            },
        ) {
            block {
                Figure(
                    t(R.string.transit_and_venue_cover),
                    rs(sum),
                    active.map { it.policyNo }.distinct().joinToString(", ").ifBlank { t(R.string.no_policy) },
                    tag =
                        t(
                            if (active.size == l.size && l.isNotEmpty()) R.string.all_covered
                            else if (active.isEmpty()) R.string.not_covered else R.string.partly_covered
                        ),
                    tagTone = if (active.size == l.size && l.isNotEmpty()) Tone.GOOD else Tone.WARN,
                )
            }
            if (early.isNotEmpty()) block { Note(t(R.string.policy_ends_early, early.size), Sym.Warning, Tone.BAD) }
            if (l.isEmpty())
                block { Empty(Sym.Diamond, t(R.string.no_jewellery), t(R.string.no_jewellery_note), actionIcon = null) }
            for ((who, j) in places) {
                block(key = "p$who", gap = 8) { SectionTitle(who.ifBlank { t(R.string.place_not_noted) }) }
                rows(j, { it.id }) { i ->
                    Line(
                        i.name,
                        listOfNotNull(
                                if (i.netMg > 0) grams(i.netMg) else null,
                                i.insuredFor?.let { t(R.string.insured_for, rs(it)) },
                                i.insuredUntil?.let { t(R.string.until_, day(it)) },
                            )
                            .joinToString(" · "),
                        plainSub = true,
                        tag = t(if (covered(i)) R.string.covered else R.string.not_covered),
                        tagTone = if (covered(i)) Tone.GOOD else Tone.WARN,
                        onClick = { open = i.id },
                    )
                }
            }
        }
        open?.let { id -> JewelSheet(b, x, l.find { it.id == id }, id, m) { open = null } }
        if (policy) {
            val f =
                rememberForm("policy") {
                    mapOf("until" to (last?.toString() ?: "")) +
                        l.associate { "j" + it.id to if (covered(it)) "0" else "1" }
                }
            val chosen = l.filter { f.flag("j" + it.id) }
            val shell = LocalShell.current
            val saved = t(R.string.saved)
            Sheet(t(R.string.enter_a_policy), { policy = false }, scroll = false) {
                SheetForm {
                    ClosedNote()
                    Beside(align = Alignment.Top) {
                        f.Text("insurer", t(R.string.insurer), Modifier.weight(1f))
                        f.Text(
                            "no",
                            t(R.string.policy_number),
                            Modifier.weight(1f),
                            caps = KeyboardCapitalization.Characters,
                        )
                    }
                    Beside(align = Alignment.Top) {
                        f.MoneyBox("sum", t(R.string.sum_insured), Modifier.weight(1f))
                        f.Date("until", t(R.string.valid_until), Modifier.weight(1f), true)
                    }
                    Rows(
                        *l.map { j -> @Composable { CheckLine(j.name, f.flag("j" + j.id), { f["j" + j.id] = it }) } }
                            .toTypedArray()
                    )
                    Txt(t(R.string.sum_is_shared), Wl.type.label, Wl.color.soft)
                    f.OtherIssues("no", "sum")
                }
                MainButton(
                    t(R.string.save),
                    {
                        val total = f.money("sum")
                        f.issues =
                            listOfNotNull(
                                if (f["no"].isBlank()) Issue(Problem.REQUIRED, "no") else null,
                                if (total == null) Issue(Problem.NOT_A_NUMBER, "sum") else null,
                            )
                        if (f.issues.isEmpty() && chosen.isNotEmpty())
                            m.send(
                                f,
                                {
                                    shell.say(saved)
                                    policy = false
                                },
                            ) { w, op ->
                                val parts =
                                    total!!.split(
                                        chosen.map {
                                            (it.total ?: JewelMath.price(it)?.total)?.paise?.coerceAtLeast(1) ?: 1L
                                        }
                                    )
                                m.registry.saveAll(
                                    w,
                                    op,
                                    chosen.mapIndexed { i, j ->
                                        j.copy(
                                            insurer = f["insurer"].trim(),
                                            policyNo = f["no"].trim(),
                                            insuredFor = parts[i],
                                            insuredUntil = f.date("until"),
                                        )
                                    },
                                )
                            }
                    },
                    icon = Sym.Check,
                    kind = Kind.DARK,
                    enabled = chosen.isNotEmpty(),
                    busy = m.busy,
                )
            }
        }
    }
