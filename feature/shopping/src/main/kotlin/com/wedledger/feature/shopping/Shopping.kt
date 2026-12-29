package com.wedledger.feature.shopping

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.Catalogue
import com.wedledger.core.data.NewExpense
import com.wedledger.core.data.Things
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import com.wedledger.core.ui.Field.What.*
import java.time.LocalDate

fun Screens.shopping() {
    jewels()
    screen(Scr.S166) { Board() }
    screen(Scr.S167) { Attire(Scr.S167, true) }
    screen(Scr.S168) { Attire(Scr.S168, false) }
    screen(Scr.S172) { Fittings() }
    screen(Scr.S173) { Accessories() }
    screen(Scr.S174) { Cosmetics() }
    screen(Scr.S175) { Trunks() }
    screen(Scr.S176) { OutfitMap() }
    screen(Scr.S177) { Rentals() }
    screen(Scr.S179) { FamilyGifts() }
    screen(Scr.S180) { ReturnDates() }
    screen(Scr.S181) { BillVault() }
    screen(Scr.S182) { AgainstBudget() }
    screen(Scr.S183) { Care() }
    screen(Scr.S184) { Pickups() }
    screen(Scr.S185) { Summary() }
}

/** The categories this part of the app is about. Costs are taken from the ledger, never from the lists. */
internal val SHOP_KEYS = listOf("jewellery", "attire", "beauty", "gifts", "household")

internal fun Books.shopLines() = SHOP_KEYS.mapNotNull { categoryLine(Catalogue.categoryId(wedding.id, it)) }

internal fun ShoppingSection.category() =
    when (this) {
        ShoppingSection.COSMETIC -> "beauty"
        ShoppingSection.HOUSEHOLD -> "household"
        ShoppingSection.GIFTING -> "gifts"
        ShoppingSection.OTHER -> "other"
        else -> "attire"
    }

@Composable
internal fun ShoppingSection.label() =
    t(
        when (this) {
            ShoppingSection.ATTIRE -> R.string.clothing
            ShoppingSection.FOOTWEAR -> R.string.footwear
            ShoppingSection.ACCESSORY -> R.string.accessories
            ShoppingSection.COSMETIC -> R.string.cosmetics
            ShoppingSection.TAILORING -> R.string.tailoring
            ShoppingSection.HOUSEHOLD -> R.string.for_the_home
            ShoppingSection.GIFTING -> R.string.gifts_for_family
            ShoppingSection.OTHER -> R.string.other
        }
    )

@Composable
internal fun ForWhom.label() =
    t(
        when (this) {
            ForWhom.BRIDE -> R.string.bride
            ForWhom.GROOM -> R.string.groom
            ForWhom.BRIDE_FAMILY -> R.string.brides_family
            ForWhom.GROOM_FAMILY -> R.string.grooms_family
            ForWhom.FAMILY -> R.string.both_families
            ForWhom.GUESTS -> R.string.guests
        }
    )

@Composable
internal fun ShoppingStatus.label() =
    t(
        when (this) {
            ShoppingStatus.TO_BUY -> R.string.to_buy
            ShoppingStatus.ORDERED -> R.string.being_made
            ShoppingStatus.READY -> R.string.ready
            ShoppingStatus.BOUGHT -> R.string.at_home
            ShoppingStatus.RETURNED -> R.string.returned
            ShoppingStatus.EXCHANGED -> R.string.exchanged
        }
    )

internal val ShoppingStatus.tone
    get() =
        when (this) {
            ShoppingStatus.TO_BUY -> Tone.SOFT
            ShoppingStatus.ORDERED -> Tone.WARN
            ShoppingStatus.READY,
            ShoppingStatus.BOUGHT -> Tone.GOOD
            else -> Tone.INFO
        }
internal val ShoppingItem.live
    get() = status != ShoppingStatus.RETURNED
/** What it cost, or what it probably will. */
internal val ShoppingItem.worth
    get() = price ?: estimate?.times(quantity.toLong())

/** Whether [d] is today, soon or past, said the way people say it. */
@Composable
internal fun whenIs(d: LocalDate, today: LocalDate): String {
    val n = java.time.temporal.ChronoUnit.DAYS.between(today, d)
    return when {
        n == 0L -> t(R.string.today)
        n == 1L -> t(R.string.tomorrow)
        n < 0 -> t(R.string.overdue_by_days, -n)
        n <= 14 -> t(R.string.days_left, n)
        else -> dayMonth(d)
    }
}

internal fun dateTone(d: LocalDate, today: LocalDate) =
    when {
        d < today -> Tone.BAD
        d <= today.plusDays(3) -> Tone.WARN
        else -> Tone.SOFT
    }

@Composable
internal fun WithThings(scr: Scr, content: @Composable (Books, Things) -> Unit) {
    val b = books() ?: return Loading(scr)
    val x = things() ?: return Loading(scr)
    content(b, x)
}

@Composable
private fun Board() =
    WithThings(Scr.S166) { b, x ->
        val go = LocalGo.current
        val l = b.shopLines()
        val actual = l.sumMoney { it.sum.actual }
        val paid = l.sumMoney { it.sum.paid }
        val items = x.shopping.filter { it.live }
        val open =
            items.filter { it.expenseId == null }.sumMoney { it.worth ?: Money.ZERO } +
                x.jewellery.filter { it.expenseId == null && !it.family }.sumMoney { it.total ?: Money.ZERO }
        val planned = actual + open
        val gold =
            x.jewellery
                .filter {
                    it.metal == Metal.GOLD && it.status != ShoppingStatus.TO_BUY && it.status != ShoppingStatus.RETURNED
                }
                .sumOf { it.netMg }
        Page(Scr.S166, bottom = { MainButton(t(R.string.add_to_the_list), { go(Scr.S167, "add") }, icon = Sym.Add) }) {
            block {
                Figure(
                    t(R.string.shopping_and_jewellery),
                    rs(planned),
                    t(R.string.shopping_board_note, rs(actual), rs(paid)),
                    tag =
                        planned
                            .takeIf { it.isPositive }
                            ?.let { t(R.string.bought_share, share(actual.basisPointsOf(it))) },
                    tagTone = Tone.GOOD,
                ) {
                    Beside(align = Alignment.Top) {
                        StatTile(t(R.string.gold_secured), grams(gold), Modifier.weight(1f))
                        StatTile(
                            t(R.string.balance_pending),
                            rs(actual - paid),
                            Modifier.weight(1f),
                            if (actual > paid) Tone.WARN else Tone.GOOD,
                        )
                    }
                }
            }
            val due = items.count { i -> i.fittingOn?.let { it >= b.today && it <= b.today.plusDays(7) } == true }
            val back = items.count { i -> i.returnBy?.let { it >= b.today && it <= b.today.plusDays(7) } == true }
            if (due + back > 0)
                block {
                    Note(
                        listOfNotNull(
                                due.takeIf { it > 0 }?.let { t(R.string.fittings_this_week_n, it) },
                                back.takeIf { it > 0 }?.let { t(R.string.returns_this_week_n, it) },
                            )
                            .joinToString(" · "),
                        Sym.Schedule,
                        Tone.WARN,
                    )
                }
            fun n(f: (ShoppingItem) -> Boolean) = items.count(f)
            val menu =
                listOf(
                    R.string.clothes to
                        listOf(
                            Triple(Sym.Checkroom, R.string.trousseau_and_bridal_attire, Scr.S167) to
                                n { it.isBride && it.isClothing },
                            Triple(Sym.Styler, R.string.groom_and_family_attire, Scr.S168) to
                                n { !it.isBride && it.isClothing },
                            Triple(Sym.Straighten, R.string.tailor_and_boutique_fittings, Scr.S172) to null,
                            Triple(Sym.Steps, R.string.footwear_and_accessories, Scr.S173) to
                                n { it.section == ShoppingSection.FOOTWEAR || it.section == ShoppingSection.ACCESSORY },
                            Triple(Sym.FaceRetouchingNatural, R.string.cosmetics_and_grooming_kit, Scr.S174) to
                                n { it.section == ShoppingSection.COSMETIC },
                            Triple(Sym.Style, R.string.ceremony_outfit_mapping, Scr.S176) to null,
                            Triple(Sym.CompareArrows, R.string.rental_vs_purchase_tracker, Scr.S177) to n { it.rental },
                        ),
                    R.string.jewellery to
                        listOf(
                            Triple(Sym.Diamond, R.string.jewellery_inventory_and_vault, Scr.S169) to x.jewellery.size,
                            Triple(Sym.Monitoring, R.string.gold_and_hallmark_rate_tracker, Scr.S170) to null,
                            Triple(Sym.ReceiptLong, R.string.jeweller_order_and_advance_log, Scr.S171) to null,
                            Triple(Sym.VerifiedUser, R.string.jewellery_insurance_and_custody, Scr.S178) to null,
                        ),
                    R.string.gifts_and_errands to
                        listOf(
                            Triple(Sym.CardGiftcard, R.string.family_gifting_sarees_and_suits, Scr.S179) to
                                n { it.section == ShoppingSection.GIFTING },
                            Triple(Sym.LocalShipping, R.string.shopping_pending_pickups, Scr.S184) to
                                n { it.status == ShoppingStatus.READY && !it.collected },
                            Triple(Sym.AssignmentReturn, R.string.return_and_exchange_deadlines, Scr.S180) to null,
                            Triple(Sym.Luggage, R.string.trousseau_packing_and_luggage, Scr.S175) to null,
                            Triple(Sym.DryCleaning, R.string.dry_cleaning_and_steaming_log, Scr.S183) to null,
                        ),
                    R.string.money to
                        listOf(
                            Triple(Sym.FolderOpen, R.string.shopping_receipt_and_bill_vault, Scr.S181) to null,
                            Triple(Sym.Analytics, R.string.shopping_budget_vs_actual, Scr.S182) to null,
                            Triple(Sym.Summarize, R.string.shopping_summary_and_export, Scr.S185) to null,
                        ),
                )
            for ((title, r) in menu) {
                block(key = "m$title", gap = 8) { SectionTitle(t(title)) }
                rows(r, { it.first.third }) { (q, c) ->
                    Line(
                        t(q.second),
                        c?.takeIf { it > 0 }?.let { t(R.string.items_n, it) },
                        icon = q.first,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(q.third) },
                    )
                }
            }
        }
    }

internal val ShoppingItem.isBride
    get() = forWhom == ForWhom.BRIDE || forWhom == ForWhom.BRIDE_FAMILY
internal val ShoppingItem.isClothing
    get() = section == ShoppingSection.ATTIRE || section == ShoppingSection.TAILORING

/** Opens an item, or a new one that begins with what the screen already knows. */
internal class ItemEditor(private val show: (String) -> Unit) {
    fun add() = show(newId())

    fun open(i: ShoppingItem) = show(i.id)
}

@Composable
internal fun rememberItems(
    b: Books,
    x: Things,
    m: ScreenModel,
    start: Boolean = false,
    preset: (ShoppingItem) -> ShoppingItem = { it },
): ItemEditor {
    var open by rememberSaveable { mutableStateOf(if (start) newId() else null) }
    val e = remember { ItemEditor { open = it } }
    open?.let { id ->
        val old = x.shopping.find { it.id == id }
        ItemSheet(
            b,
            x,
            old
                ?: preset(
                    ShoppingItem(
                        id,
                        b.wedding.id,
                        b.wedding.mode.defaultSide,
                        ForWhom.BRIDE,
                        ShoppingSection.ATTIRE,
                        "",
                    )
                ),
            old == null,
            m,
        ) {
            open = null
        }
    }
    return e
}

@Composable
private fun ItemSheet(b: Books, x: Things, i: ShoppingItem, isNew: Boolean, m: ScreenModel, onClose: () -> Unit) {
    val go = LocalGo.current
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val trunks = plans()?.list("trunks").orEmpty()
    var post by rememberSaveable { mutableStateOf(false) }
    var back by rememberSaveable { mutableStateOf(false) }
    val billed = i.expenseId?.let(b::expense)
    val f =
        rememberForm(i.id) {
            mapOf(
                "name" to i.name,
                "detail" to i.detail,
                "whom" to i.forWhom.name,
                "section" to i.section.name,
                "n" to i.quantity.toString(),
                "ceremony" to i.ceremonyId.orEmpty(),
                "vendor" to i.vendorId.orEmpty(),
                "estimate" to Form.text(i.estimate),
                "price" to "",
                "status" to i.status.name,
                "rental" to if (i.rental) "1" else "0",
                "fitting" to (i.fittingOn?.toString() ?: ""),
                "ready" to (i.readyOn?.toString() ?: ""),
                "back" to (i.returnBy?.toString() ?: ""),
                "trunk" to i.luggage,
                "note" to i.note,
                "date" to b.today.toString(),
                "invoice" to "",
            ) + b.payStart(true)
        }
    fun make() =
        i.copy(
            name = f["name"].trim(),
            detail = f["detail"].trim(),
            forWhom = f.enum("whom", i.forWhom),
            section = f.enum("section", i.section),
            quantity = f.int("n") ?: 0,
            ceremonyId = f.or("ceremony"),
            vendorId = f.or("vendor"),
            estimate = f.or("estimate")?.let { f.money("estimate") },
            status = f.enum("status", i.status),
            rental = f.flag("rental"),
            fittingOn = f.date("fitting"),
            readyOn = f.date("ready"),
            returnBy = f.date("back"),
            collected = i.collected || f.enum("status", i.status) == ShoppingStatus.BOUGHT,
            luggage = f["trunk"].trim(),
            note = f["note"].trim(),
        )
    fun ok(): Boolean {
        f.issues =
            listOfNotNull(
                if (f["name"].isBlank()) Issue(Problem.REQUIRED, "name") else null,
                if (f["estimate"].isNotBlank() && f.money("estimate") == null) Issue(Problem.NOT_A_NUMBER, "estimate")
                else null,
            )
        return f.issues.isEmpty()
    }
    Sheet(if (isNew) t(R.string.add_to_the_list) else i.name, onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            f.Text("name", t(R.string.what_is_it), hint = t(R.string.item_hint))
            Beside(align = Alignment.Top) {
                f.Pick(
                    "whom",
                    t(R.string.for_whom),
                    ForWhom.entries.map { Option(it.name, it.label()) },
                    Modifier.weight(1f),
                )
                f.Pick(
                    "section",
                    t(R.string.kind),
                    ShoppingSection.entries.map { Option(it.name, it.label()) },
                    Modifier.weight(1f),
                )
            }
            Beside(align = Alignment.Top) {
                f.NumberBox("n", t(R.string.how_many), Modifier.weight(1f))
                f.MoneyBox(
                    "estimate",
                    t(if (f.flag("rental")) R.string.price_if_bought else R.string.estimate_each),
                    Modifier.weight(1.4f),
                    hint = t(R.string.not_known),
                )
            }
            f.Pick(
                "vendor",
                t(R.string.shop_or_tailor),
                b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                none = t(R.string.not_chosen),
                addText = t(R.string.add_vendor),
                onAdd = { go(Scr.S118) },
            )
            f.Pick(
                "ceremony",
                t(R.string.ceremony),
                b.ceremonies.map { Option(it.id, it.label(), dayMonth(it.date)) },
                none = t(R.string.not_chosen),
            )
            f.Text("detail", t(R.string.size_colour_details), hint = t(R.string.optional))
            Caps(t(R.string.status))
            Chips {
                ShoppingStatus.entries
                    .filter { it != ShoppingStatus.RETURNED && it != ShoppingStatus.EXCHANGED || it == i.status }
                    .forEach { s -> Chip(s.label(), f["status"] == s.name, { f["status"] = s.name }) }
            }
            Beside(align = Alignment.Top) {
                f.Date("fitting", t(R.string.fitting_on), Modifier.weight(1f), true)
                f.Date("ready", t(R.string.ready_on), Modifier.weight(1f), true)
            }
            f.Toggle("rental", t(R.string.is_rented))
            f.Date("back", t(if (f.flag("rental")) R.string.give_back_by else R.string.exchange_until), optional = true)
            f.Pick(
                "trunk",
                t(R.string.packed_in),
                trunks.map { Option(it.title, it.title, it.person) },
                none = t(R.string.nowhere_yet),
            )
            f.Text("note", t(R.string.note), hint = t(R.string.optional), last = true)
            if (billed != null) {
                Rows(
                    {
                        Line(
                            t(R.string.price_paid_or_owed),
                            dayMonth(billed.date),
                            value = rs(b.net(billed)),
                            arrow = true,
                            onClick = { go(Scr.S082, billed.id) },
                        )
                    },
                    if (b.due(billed).isPositive)
                        ({
                            Line(
                                t(R.string.still_due),
                                value = rs(b.due(billed)),
                                valueTone = Tone.BAD,
                                arrow = true,
                                onClick = { go(Scr.S092, "e:${billed.id}") },
                            )
                        })
                    else null,
                )
            }
            f.OtherIssues("name", "estimate", "price")
        }
        MainButton(
            t(R.string.save),
            {
                if (ok())
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.registry.save(w, op, make())
                    }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
        if (i.expenseId == null)
            MainButton(
                t(if (f.flag("rental")) R.string.enter_the_rent else R.string.enter_the_price),
                {
                    if (ok()) {
                        if (f["price"].isBlank())
                            f["price"] =
                                Form.text(
                                    f.money("estimate")?.takeIf { !f.flag("rental") }?.times((f.int("n") ?: 1).toLong())
                                )
                        post = true
                    }
                },
                icon = Sym.ReceiptLong,
                kind = Kind.OUTLINE,
            )
        else if (i.status != ShoppingStatus.RETURNED)
            MainButton(
                t(R.string.return_or_exchange),
                { back = true },
                icon = Sym.AssignmentReturn,
                kind = Kind.OUTLINE,
            )
        if (!isNew && i.expenseId == null)
            LinkText(
                t(R.string.remove_from_list),
                { m.send(f, { onClose() }) { w, op -> m.registry.remove(w, "$op:x", i) } },
                tone = Tone.SOFT,
            )
    }
    if (post)
        BuySheet(
            b,
            f,
            f["name"],
            f.enum("section", i.section).category(),
            m,
            { double ->
                { w, op ->
                    val it = make()
                    val total = f.money("price")!!
                    val on = f.date("date") ?: b.today
                    m.registry.buyShopping(
                        w,
                        op,
                        it,
                        NewExpense(
                            Expense(
                                newId(),
                                w,
                                it.side,
                                it.name,
                                total,
                                on,
                                Catalogue.categoryId(w, it.section.category()),
                                it.ceremonyId,
                                it.vendorId,
                                invoiceNo = f["invoice"].trim(),
                                billed = f["invoice"].isNotBlank(),
                            ),
                            payNow = f.paidNow(w, it.side, total, on),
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
    if (back && billed != null)
        ReturnSheet(b, i, billed, m) {
            back = false
            onClose()
        }
}

/**
 * The price and how it was paid, for anything bought one by one. The expense is written together with the item, or
 * neither is.
 */
@Composable
internal fun BuySheet(
    b: Books,
    f: Form,
    title: String,
    category: String,
    m: ScreenModel,
    action: (double: Boolean) -> suspend (String, String) -> com.wedledger.core.common.Outcome<String>,
    onClose: () -> Unit,
    onDone: () -> Unit,
) {
    val total = f.money("price")
    val cat = b.categoryLine(Catalogue.categoryId(b.wedding.id, category))
    val after = cat?.cap?.let { c -> total?.let { cat.sum.actual + it - c } }
    val op = rememberSaveable { newId() }
    fun send(double: Boolean) {
        if (total == null || !total.isPositive) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "price"))
        else m.send(f, { onDone() }) { w, _ -> action(double)(w, op) }
    }
    Sheet(title, onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            f.MoneyBox("price", t(R.string.whole_price))
            if (after?.isPositive == true)
                Note(t(R.string.would_exceed, cat.category.label(), rs(after)), Sym.Warning, Tone.WARN)
            f.PayNow(b, total, t(R.string.paid_already), t(R.string.rest_stays_due))
            Beside(align = Alignment.Top) {
                f.Date("date", t(R.string.date), Modifier.weight(1f))
                f.Text(
                    "invoice",
                    t(R.string.invoice_number),
                    Modifier.weight(1f),
                    hint = t(R.string.optional),
                    last = true,
                )
            }
            f.OtherIssues("price", "date", "invoice", *PAY_FIELDS)
        }
        if (f.issues.any { it.problem == Problem.DUPLICATE })
            MainButton(t(R.string.save_anyway), { send(true) }, icon = Sym.Warning, kind = Kind.OUTLINE, busy = m.busy)
        MainButton(
            t(R.string.save_and_post_as_expense),
            { send(false) },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
    }
}

@Composable
private fun ReturnSheet(b: Books, i: ShoppingItem, e: Expense, m: ScreenModel, onClose: () -> Unit) {
    val f = rememberForm("ret${i.id}") { mapOf("how" to "back", "amount" to Form.text(b.net(e)), "refund" to "1") }
    val swap = f["how"] == "swap"
    val amount = f.moneyOrZero("amount")
    val over = amount?.let { (it - b.due(e)).orZeroIfNegative() } ?: Money.ZERO
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    Sheet(t(R.string.return_or_exchange), onClose) {
        ClosedNote()
        Chips {
            Chip(
                t(R.string.give_it_back),
                !swap,
                {
                    f["how"] = "back"
                    f["amount"] = Form.text(b.net(e))
                },
            )
            Chip(
                t(R.string.swap_it),
                swap,
                {
                    f["how"] = "swap"
                    f["amount"] = ""
                },
            )
        }
        f.MoneyBox("amount", t(if (swap) R.string.price_difference_back else R.string.shop_gives_back))
        if (over.isPositive) f.Toggle("refund", t(R.string.money_comes_back), t(R.string.shop_credit_note, rs(over)))
        f.Text("reason", t(R.string.reason), hint = t(R.string.optional), last = true)
        f.OtherIssues("amount", "reason")
        MainButton(
            t(R.string.save),
            {
                if (amount == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "amount"))
                else
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.registry.returnShopping(
                            w,
                            op,
                            i.id,
                            amount,
                            b.today,
                            f["reason"].trim(),
                            swap,
                            over.isPositive && f.flag("refund"),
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
private fun ShoppingItem.about(b: Books) =
    listOfNotNull(
            b.vendor(vendorId)?.name,
            ceremonyId?.let { b.ceremony(it).label() },
            fittingOn?.takeIf { status != ShoppingStatus.BOUGHT }?.let { t(R.string.trial_on, dayMonth(it)) },
            detail.ifBlank { null },
        )
        .joinToString(" · ")

@Composable
internal fun ItemLine(b: Books, i: ShoppingItem, sub: String? = null, onClick: () -> Unit) {
    val e = i.expenseId?.let(b::expense)
    val due = e?.let(b::due)
    Line(
        (if (i.quantity > 1) "${i.quantity} × " else "") + i.name,
        sub ?: i.about(b),
        plainSub = true,
        value = i.worth?.let { rs(it) } ?: "—",
        valueTone = if (e == null) Tone.SOFT else Tone.PLAIN,
        tag = if (due?.isPositive == true) t(R.string.due_amount, rs(due)) else i.status.label(),
        tagTone = if (due?.isPositive == true) Tone.WARN else i.status.tone,
        soft = !i.live,
        onClick = onClick,
    )
}

@Composable
private fun Attire(scr: Scr, bride: Boolean) =
    WithThings(scr) { b, x ->
        val m = model()
        val edit = rememberItems(b, x, m) { it.copy(forWhom = if (bride) ForWhom.BRIDE else ForWhom.GROOM) }
        val l =
            x.shopping
                .filter { it.isClothing && it.isBride == bride }
                .sortedWith(
                    compareBy({ !it.live }, { it.status == ShoppingStatus.BOUGHT }, { it.fittingOn ?: LocalDate.MAX })
                )
        val live = l.filter { it.live }
        val due = live.sumMoney { i -> i.expenseId?.let(b::expense)?.let(b::due) ?: Money.ZERO }
        Page(scr, bottom = { MainButton(t(R.string.add_outfit), edit::add, icon = Sym.Add) }) {
            block {
                if (bride)
                    Figure(
                        t(R.string.trousseau_and_bridal_attire),
                        rs(live.sumMoney { it.worth ?: Money.ZERO }),
                        t(R.string.outfits_and_due, live.size, rs(due)),
                    )
                else
                    Figure(
                        t(R.string.groom_and_family_attire),
                        live.sumOf { it.quantity }.toString(),
                        t(R.string.outfits_total_and_due, rs(live.sumMoney { it.worth ?: Money.ZERO }), rs(due)),
                        unit = t(R.string.outfits),
                    )
            }
            if (l.isEmpty())
                block { Empty(Sym.Checkroom, t(R.string.no_outfits), t(R.string.no_outfits_note), actionIcon = null) }
            else rows(l, { it.id }) { i -> ItemLine(b, i) { edit.open(i) } }
        }
    }

private val FITTINGS =
    ListSpec(
        "fittings",
        R.string.fitting,
        listOf(
            field(TITLE, R.string.who_and_what, true),
            field(DATE, R.string.date, true),
            field(TIME, R.string.time),
            field(VENDOR, R.string.shop_or_tailor),
            field(DETAIL, R.string.what_to_bring),
        ),
        listOf(
            ListState("planned", R.string.planned, Tone.WARN),
            ListState("done", R.string.fits, Tone.GOOD, true),
            ListState("again", R.string.to_alter, Tone.BAD),
        ),
    )

@Composable
private fun Fittings() =
    WithThings(Scr.S172) { b, x ->
        val m = model()
        val edit = rememberItems(b, x, m)
        val own =
            x.shopping
                .filter { it.live && it.fittingOn != null && it.status != ShoppingStatus.BOUGHT }
                .sortedBy { it.fittingOn }
        fun week(d: LocalDate?) = d != null && d >= b.today && d <= b.today.plusDays(7)
        RegisterPage(
            Scr.S172,
            FITTINGS,
            t(R.string.fitting_schedule),
            t(R.string.fittings_empty),
            Sym.Straighten,
            head = { l ->
                Head(
                    (l.count { !FITTINGS.isDone(it) && week(it.date) } + own.count { week(it.fittingOn) }).toString(),
                    t(R.string.trials_this_week),
                    t(R.string.bring_ceremony_footwear_and_drape_pins_to_every_final_fitting),
                )
            },
            value = { x2 -> x2.date?.let { whenIs(it, b.today) } },
            without = setOf(DATE),
            before = {
                if (own.isNotEmpty()) {
                    rows(own, { "o" + it.id }) { i ->
                        Line(
                            i.name,
                            listOfNotNull(b.vendor(i.vendorId)?.name, i.forWhom.label()).joinToString(" · "),
                            plainSub = true,
                            tag = whenIs(i.fittingOn!!, b.today),
                            tagTone = dateTone(i.fittingOn!!, b.today),
                            onClick = { edit.open(i) },
                        )
                    }
                }
            },
        )
    }

@Composable
private fun Accessories() =
    WithThings(Scr.S173) { b, x ->
        val m = model()
        val edit = rememberItems(b, x, m) { it.copy(section = ShoppingSection.FOOTWEAR) }
        val l =
            x.shopping
                .filter {
                    it.live && (it.section == ShoppingSection.FOOTWEAR || it.section == ShoppingSection.ACCESSORY)
                }
                .sortedWith(compareBy({ it.packed }, { it.section }, { it.name }))
        val spent = l.sumMoney { i -> i.expenseId?.let(b::expense)?.let(b::net) ?: Money.ZERO }
        Page(Scr.S173, bottom = { MainButton(t(R.string.add_to_the_list), edit::add, icon = Sym.Add) }) {
            block {
                Figure(
                    t(R.string.footwear_and_accessories),
                    "${l.count { it.packed }} / ${l.size}",
                    t(R.string.packed_and_spent, rs(spent)),
                    unit = t(R.string.packed),
                )
            }
            if (l.isEmpty())
                block {
                    Empty(Sym.Steps, t(R.string.nothing_here_yet), t(R.string.accessories_empty), actionIcon = null)
                }
            else
                rows(l, { it.id }) { i ->
                    CheckLine(
                        (if (i.quantity > 1) "${i.quantity} × " else "") + i.name,
                        i.packed,
                        { on -> m.send { w, op -> m.registry.save(w, op, i.copy(packed = on)) } },
                        listOfNotNull(i.forWhom.label(), i.detail.ifBlank { null }, i.worth?.let { rs(it) })
                            .joinToString(" · "),
                        tag = i.status.label(),
                        tagTone = i.status.tone,
                        onOpen = { edit.open(i) },
                    )
                }
            block { m.Refusal() }
        }
    }

@Composable
private fun Cosmetics() =
    WithThings(Scr.S174) { b, x ->
        val m = model()
        val edit = rememberItems(b, x, m) { it.copy(section = ShoppingSection.COSMETIC) }
        val l = x.shopping.filter { it.live && it.section == ShoppingSection.COSMETIC }
        Page(Scr.S174, bottom = { MainButton(t(R.string.add_to_the_list), edit::add, icon = Sym.Add) }) {
            block {
                Figure(
                    t(R.string.cosmetics_and_grooming),
                    rs(l.sumMoney { it.worth ?: Money.ZERO }),
                    t(R.string.cosmetics_note),
                )
            }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.FaceRetouchingNatural,
                        t(R.string.nothing_here_yet),
                        t(R.string.cosmetics_empty),
                        actionIcon = null,
                    )
                }
            else
                rows(l, { it.id }) { i ->
                    ItemLine(
                        b,
                        i,
                        listOfNotNull(
                                i.forWhom.label(),
                                i.detail.ifBlank { null },
                                i.readyOn
                                    ?.takeIf { i.status == ShoppingStatus.ORDERED }
                                    ?.let { t(R.string.ready_by, dayMonth(it)) },
                            )
                            .joinToString(" · "),
                    ) {
                        edit.open(i)
                    }
                }
        }
    }

private val TRUNKS =
    ListSpec(
        "trunks",
        R.string.trunk,
        listOf(
            field(TITLE, R.string.name_or_number, true),
            field(PERSON, R.string.who_looks_after_it),
            field(DETAIL, R.string.where_and_what),
            field(CEREMONY, R.string.ceremony),
        ),
        listOf(
            ListState("packing", R.string.packing, Tone.WARN),
            ListState("sealed", R.string.closed, Tone.GOOD, true),
            ListState("there", R.string.arrived, Tone.GOOD, true),
        ),
    )

@Composable
private fun Trunks() =
    WithThings(Scr.S175) { b, x ->
        val m = model()
        val edit = rememberItems(b, x, m)
        val loose =
            x.shopping.filter {
                it.live &&
                    it.luggage.isBlank() &&
                    it.status == ShoppingStatus.BOUGHT &&
                    (it.isClothing || it.section == ShoppingSection.FOOTWEAR || it.section == ShoppingSection.ACCESSORY)
            }
        RegisterPage(
            Scr.S175,
            TRUNKS,
            t(R.string.luggage_manifest),
            t(R.string.trunks_empty),
            Sym.Luggage,
            head = { l -> Head(l.size.toString(), t(R.string.trunks), t(R.string.trunks_note)) },
            value = { t2 ->
                x.shopping
                    .count { it.live && it.luggage == t2.title }
                    .takeIf { it > 0 }
                    ?.let { t(R.string.items_n, it) }
            },
            after = {
                if (loose.isNotEmpty()) {
                    block(gap = 8) { SectionTitle(t(R.string.not_packed_yet)) }
                    rows(loose, { "o" + it.id }) { i ->
                        Line(i.name, i.forWhom.label(), arrow = true, onClick = { edit.open(i) })
                    }
                }
            },
        )
    }

/** Who wears what at which ceremony. */
@Composable
private fun OutfitMap() =
    WithThings(Scr.S176) { b, x ->
        val go = LocalGo.current
        val m = model()
        val l = b.ceremonies.filter { it.status != CeremonyStatus.CANCELLED }
        var open by rememberSaveable { mutableStateOf<String?>(null) }
        val wear =
            x.shopping.filter {
                it.live &&
                    it.section != ShoppingSection.COSMETIC &&
                    it.section != ShoppingSection.HOUSEHOLD &&
                    it.section != ShoppingSection.GIFTING
            }
        Page(Scr.S176) {
            block {
                Figure(
                    t(R.string.outfit_and_jewellery_matrix),
                    l.size.toString(),
                    t(R.string.outfit_map_note),
                    unit = t(R.string.ceremonies),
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
                cards(l, { it.id }) { c ->
                    val w = wear.filter { it.ceremonyId == c.id }
                    val j = x.jewellery.filter { it.ceremonyId == c.id }
                    val bride = w.any { it.forWhom == ForWhom.BRIDE && it.isClothing }
                    val groom = w.any { it.forWhom == ForWhom.GROOM && it.isClothing }
                    Panel(onClick = { open = c.id }) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            Txt(c.label(), Wl.type.title, modifier = Modifier.weight(1f))
                            Tag(
                                t(
                                    if (bride && groom) R.string.complete
                                    else if (bride) R.string.groom_missing
                                    else if (groom) R.string.bride_missing else R.string.nothing_chosen
                                ),
                                if (bride && groom) Tone.GOOD else if (bride || groom) Tone.WARN else Tone.SOFT,
                            )
                        }
                        Txt(
                            (w.map { it.name } + j.map { it.name }).joinToString(" + ").ifBlank {
                                c.dressCode.ifBlank { t(R.string.tap_to_choose) }
                            },
                            Wl.type.body,
                            Wl.color.soft,
                        )
                    }
                }
            block { m.Refusal() }
        }
        open?.let { id ->
            Sheet(b.ceremony(id).label(), { open = null }, scroll = false) {
                SheetForm {
                    if (wear.isEmpty() && x.jewellery.isEmpty())
                        Txt(t(R.string.no_outfits_note), Wl.type.body, Wl.color.soft)
                    Rows(
                        *(wear.map { i ->
                                @Composable {
                                    CheckLine(
                                        i.name,
                                        i.ceremonyId == id,
                                        { on ->
                                            m.send { w, op ->
                                                m.registry.save(w, op, i.copy(ceremonyId = if (on) id else null))
                                            }
                                        },
                                        listOfNotNull(
                                                i.forWhom.label(),
                                                i.ceremonyId?.takeIf { it != id }?.let { b.ceremony(it).label() },
                                            )
                                            .joinToString(" · "),
                                    )
                                }
                            } +
                                x.jewellery.map { i ->
                                    @Composable {
                                        CheckLine(
                                            i.name,
                                            i.ceremonyId == id,
                                            { on ->
                                                m.send { w, op ->
                                                    m.registry.save(w, op, i.copy(ceremonyId = if (on) id else null))
                                                }
                                            },
                                            listOfNotNull(
                                                    t(R.string.jewellery),
                                                    i.ceremonyId?.takeIf { it != id }?.let { b.ceremony(it).label() },
                                                )
                                                .joinToString(" · "),
                                        )
                                    }
                                })
                            .toTypedArray()
                    )
                }
            }
        }
    }

/** What renting saved. The retail price is only a comparison and never part of the costs. */
@Composable
private fun Rentals() =
    WithThings(Scr.S177) { b, x ->
        val go = LocalGo.current
        val m = model()
        val edit = rememberItems(b, x, m) { it.copy(rental = true, section = ShoppingSection.ACCESSORY) }
        val l = x.shopping.filter { it.live && it.rental }.sortedBy { it.returnBy ?: LocalDate.MAX }
        val saved = l.sumMoney { i ->
            i.price?.let { p -> i.estimate?.let { it * i.quantity.toLong() - p } } ?: Money.ZERO
        }
        val held =
            b.deposits
                .filter { d -> l.any { it.vendorId != null && it.vendorId == d.deposit.vendorId } }
                .sumMoney { it.held }
        Page(Scr.S177, bottom = { MainButton(t(R.string.add_rental), edit::add, icon = Sym.Add) }) {
            block {
                Figure(
                    t(R.string.net_rental_savings),
                    rs(saved),
                    t(R.string.rentals_note, rs(held)),
                    tag = if (l.isEmpty()) null else t(R.string.rentals_n, l.size),
                    tagTone = Tone.GOOD,
                )
            }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.CompareArrows,
                        t(R.string.nothing_rented),
                        t(R.string.nothing_rented_note),
                        actionIcon = null,
                    )
                }
            else
                rows(l, { it.id }) { i ->
                    Line(
                        (if (i.quantity > 1) "${i.quantity} × " else "") + i.name,
                        listOfNotNull(
                                i.price?.let { t(R.string.rent_amount, rs(it)) },
                                i.estimate?.let { t(R.string.retail_amount, rs(it * i.quantity.toLong())) },
                                b.vendor(i.vendorId)?.name,
                            )
                            .joinToString(" · "),
                        plainSub = true,
                        tag = i.returnBy?.let { t(R.string.back_by, dayMonth(it)) } ?: i.status.label(),
                        tagTone = i.returnBy?.let { dateTone(it, b.today) } ?: Tone.SOFT,
                        onClick = { edit.open(i) },
                    )
                }
            block { Rows({ Line(t(R.string.deposits), value = rs(held), arrow = true, onClick = { go(Scr.S104) }) }) }
        }
    }

@Composable
private fun FamilyGifts() =
    WithThings(Scr.S179) { b, x ->
        val m = model()
        val edit = rememberItems(b, x, m) { it.copy(section = ShoppingSection.GIFTING, forWhom = ForWhom.FAMILY) }
        val l = x.shopping.filter { it.live && it.section == ShoppingSection.GIFTING }.sortedBy { it.packed }
        Page(Scr.S179, bottom = { MainButton(t(R.string.add_gift_set), edit::add, icon = Sym.Add) }) {
            block {
                Figure(
                    t(R.string.ceremonial_wardrobe_gifts),
                    l.sumOf { it.quantity }.toString(),
                    t(R.string.family_gifts_note, rs(l.sumMoney { it.worth ?: Money.ZERO })),
                    unit = t(R.string.gift_sets),
                )
            }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.CardGiftcard,
                        t(R.string.nothing_here_yet),
                        t(R.string.family_gifts_empty),
                        actionIcon = null,
                    )
                }
            else
                rows(l, { it.id }) { i ->
                    CheckLine(
                        "${i.quantity} × ${i.name}",
                        i.packed,
                        { on -> m.send { w, op -> m.registry.save(w, op, i.copy(packed = on)) } },
                        listOfNotNull(i.forWhom.label(), i.worth?.let { rs(it) }, i.detail.ifBlank { null })
                            .joinToString(" · "),
                        tag = t(if (i.packed) R.string.wrapped else R.string.to_wrap),
                        tagTone = if (i.packed) Tone.GOOD else Tone.WARN,
                        onOpen = { edit.open(i) },
                    )
                }
            block { m.Refusal() }
        }
    }

@Composable
private fun ReturnDates() =
    WithThings(Scr.S180) { b, x ->
        val m = model()
        val edit = rememberItems(b, x, m)
        val all = x.shopping.filter { !it.rental && it.returnBy != null && it.expenseId != null }
        val l =
            all.filter {
                    it.status != ShoppingStatus.RETURNED &&
                        it.status != ShoppingStatus.EXCHANGED &&
                        it.returnBy!! >= b.today
                }
                .sortedBy { it.returnBy }
        val done = x.shopping.filter { it.status == ShoppingStatus.RETURNED || it.status == ShoppingStatus.EXCHANGED }
        val late = all.filter { it.status == ShoppingStatus.BOUGHT && it.returnBy!! < b.today }
        Page(Scr.S180) {
            block {
                Figure(
                    t(R.string.exchange_windows),
                    l.size.toString(),
                    t(R.string.returns_eligible, rs(l.sumMoney { it.price ?: Money.ZERO })),
                    unit = t(R.string.active_bills),
                )
            }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.AssignmentReturn,
                        t(R.string.no_return_dates),
                        t(R.string.no_return_dates_note),
                        actionIcon = null,
                    )
                }
            else
                rows(l, { it.id }) { i ->
                    Line(
                        listOfNotNull(b.vendor(i.vendorId)?.name, i.name).joinToString(" · "),
                        listOfNotNull(i.expenseId?.let(b::expense)?.invoiceNo?.ifBlank { null }, rs(i.price))
                            .joinToString(" · "),
                        plainSub = true,
                        tag = whenIs(i.returnBy!!, b.today),
                        tagTone = dateTone(i.returnBy!!, b.today),
                        onClick = { edit.open(i) },
                    )
                }
            if (done.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.returned_or_exchanged)) }
                rows(done, { "d" + it.id }) { i -> ItemLine(b, i) { edit.open(i) } }
            }
            if (late.isNotEmpty()) block { Txt(t(R.string.windows_closed_n, late.size), Wl.type.label, Wl.color.soft) }
        }
    }

@Composable
private fun BillVault() =
    WithThings(Scr.S181) { b, _ ->
        val go = LocalGo.current
        val p = papers()
        val keys = SHOP_KEYS.map { Catalogue.categoryId(b.wedding.id, it) }
        val l = b.expenses.filter { b.rootOf(it.categoryId)?.id in keys }
        fun docs(e: Expense) = p?.of("expense", e.id).orEmpty() + listOfNotNull(p?.document(e.documentId))
        val (with, without) = l.partition { docs(it).isNotEmpty() }
        Page(Scr.S181) {
            block {
                Figure(
                    t(R.string.receipt_and_bill_vault),
                    with.size.toString(),
                    t(R.string.bill_vault_note, without.size),
                    unit = t(R.string.bills_kept),
                )
            }
            if (l.isEmpty())
                block {
                    Empty(Sym.FolderOpen, t(R.string.no_bills_yet), t(R.string.shopping_bills_empty), actionIcon = null)
                }
            if (with.isNotEmpty())
                rows(with, { it.id }) { e ->
                    Line(
                        listOfNotNull(b.vendor(e.vendorId)?.name ?: e.title, e.invoiceNo.ifBlank { null })
                            .joinToString(" · "),
                        e.title,
                        plainSub = true,
                        value = rs(b.net(e)),
                        icon = Sym.Verified,
                        iconTone = Tone.GOOD,
                        onClick = { docs(e).firstOrNull()?.let { go(Scr.S279, it.id) } },
                    )
                }
            if (without.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.bill_missing)) }
                rows(without, { "m" + it.id }) { e ->
                    Line(
                        e.title,
                        b.vendor(e.vendorId)?.name,
                        value = rs(b.net(e)),
                        tag = t(R.string.attach),
                        tagTone = Tone.WARN,
                        plainTag = true,
                        onClick = { go(Scr.S082, e.id) },
                    )
                }
            }
        }
    }

@Composable
private fun AgainstBudget() =
    WithThings(Scr.S182) { b, _ ->
        val go = LocalGo.current
        val l = b.shopLines().filter { it.cap != null || it.sum.actual.isPositive || it.committed.isPositive }
        val capped = l.filter { it.cap != null }
        val cap = capped.sumMoney { it.cap!! }
        val used = capped.sumMoney { it.sum.actual + it.committed }
        val diff = used - cap
        Page(
            Scr.S182,
            bottom = { MainButton(t(R.string.set_caps), { go(Scr.S063) }, icon = Sym.Savings, kind = Kind.OUTLINE) },
        ) {
            block {
                Figure(
                    t(R.string.variance_check),
                    if (capped.isEmpty()) "—" else rs(diff, true),
                    if (capped.isEmpty()) t(R.string.no_shopping_caps)
                    else t(R.string.committed_vs_cap, rs(used), rs(cap)),
                    tag =
                        if (capped.isEmpty()) null
                        else t(if (diff.isPositive) R.string.over_cap else R.string.under_cap),
                    tagTone = if (diff.isPositive) Tone.BAD else Tone.GOOD,
                    tone = if (diff.isPositive) Tone.BAD else Tone.PLAIN,
                )
            }
            if (l.isEmpty())
                block {
                    Empty(Sym.Analytics, t(R.string.nothing_here_yet), t(R.string.no_shopping_caps), actionIcon = null)
                }
            else
                rows(l, { it.category.id }) { x ->
                    val sum = x.sum.actual + x.committed
                    val d = x.cap?.let { sum - it }
                    Line(
                        x.category.label(),
                        t(R.string.budget_and_actual, x.cap?.let { rs(it) } ?: "—", rs(x.sum.actual)) +
                            if (x.committed.isPositive) " + " + t(R.string.agreed_amount, rs(x.committed)) else "",
                        plainSub = true,
                        value = d?.let { rs(it, true) } ?: "—",
                        valueTone = if (d == null) Tone.SOFT else if (d.isPositive) Tone.BAD else Tone.GOOD,
                        onClick = { go(Scr.S062, x.category.id) },
                        below =
                            x.cap?.let { c ->
                                {
                                    Meter(
                                        (sum.basisPointsOf(c) ?: 0) / 10_000f to
                                            if (d!!.isPositive) Tone.BAD else Tone.DARK
                                    )
                                }
                            },
                    )
                }
        }
    }

private val CARE =
    ListSpec(
        "care",
        R.string.garment_care,
        listOf(
            field(TITLE, R.string.what_and_how, true),
            field(DATE, R.string.date),
            field(TIME, R.string.time),
            field(DETAIL, R.string.place),
            field(COUNT, R.string.pieces),
            field(VENDOR, R.string.vendor),
            field(AMOUNT, R.string.cost),
        ),
        listOf(
            ListState("planned", R.string.planned, Tone.WARN),
            ListState("booked", R.string.confirmed, Tone.GOOD),
            ListState("done", R.string.done, Tone.GOOD, true),
        ),
        category = "attire",
    )

@Composable
private fun Care() =
    RegisterPage(
        Scr.S183,
        CARE,
        t(R.string.garment_care_and_steaming),
        t(R.string.care_empty),
        Sym.DryCleaning,
        head = { l ->
            Head(
                l.filter { !CARE.isDone(it) }.sumOf { it.count ?: 1 }.toString(),
                t(R.string.outfits_queued),
                t(R.string.pre_ceremony_hotel_steaming_and_post_wedding_preservation_care),
            )
        },
    )

private val ERRANDS =
    ListSpec(
        "pickups",
        R.string.errand,
        listOf(
            field(TITLE, R.string.what_to_fetch, true),
            field(PERSON, R.string.who_goes),
            field(DATE, R.string.date),
            field(TIME, R.string.shop_closes_at),
            field(VENDOR, R.string.vendor),
            field(DETAIL, R.string.what_to_bring),
        ),
        listOf(ListState("open", R.string.open_, Tone.WARN), ListState("done", R.string.fetched, Tone.GOOD, true)),
    )

@Composable
private fun Pickups() =
    WithThings(Scr.S184) { b, x ->
        val m = model()
        val edit = rememberItems(b, x, m)
        val own =
            x.shopping
                .filter {
                    it.live &&
                        !it.collected &&
                        (it.status == ShoppingStatus.READY ||
                            (it.status == ShoppingStatus.ORDERED && it.readyOn != null))
                }
                .sortedWith(compareBy({ it.status != ShoppingStatus.READY }, { it.readyOn ?: LocalDate.MAX }))
        RegisterPage(
            Scr.S184,
            ERRANDS,
            t(R.string.pickup_dispatch_queue),
            t(R.string.pickups_empty),
            Sym.LocalShipping,
            head = { l ->
                Head(
                    (own.count { it.status == ShoppingStatus.READY } + l.count { !ERRANDS.isDone(it) }).toString(),
                    t(R.string.to_fetch),
                    t(R.string.pickups_note),
                )
            },
            before = {
                if (own.isNotEmpty())
                    rows(own, { "o" + it.id }) { i ->
                        val due = i.expenseId?.let(b::expense)?.let(b::due)
                        Line(
                            listOfNotNull(b.vendor(i.vendorId)?.name, i.name).joinToString(" · "),
                            listOfNotNull(
                                    i.readyOn?.let { t(R.string.ready_by, dayMonth(it)) },
                                    due?.takeIf { it.isPositive }?.let { t(R.string.due_amount, rs(it)) },
                                )
                                .joinToString(" · "),
                            plainSub = true,
                            tag = i.status.label(),
                            tagTone = i.status.tone,
                            onClick = { edit.open(i) },
                            trailing = {
                                SmallButton(
                                    t(R.string.fetched),
                                    {
                                        m.send { w, op ->
                                            m.registry.save(
                                                w,
                                                op,
                                                i.copy(collected = true, status = ShoppingStatus.BOUGHT),
                                            )
                                        }
                                    },
                                    kind = Kind.OUTLINE,
                                )
                            },
                        )
                    }
            },
        )
    }

@Composable
private fun Summary() =
    WithThings(Scr.S185) { b, x ->
        val go = LocalGo.current
        val l = b.shopLines()
        val live = x.shopping.filter { it.live }
        val gold = x.jewellery.filter { it.metal == Metal.GOLD }
        val trunks = plans()?.list(TRUNKS.name).orEmpty()
        val hall = gold.count { it.huid.isNotBlank() }
        val keys = SHOP_KEYS.map { Catalogue.categoryId(b.wedding.id, it) }
        val p = papers()
        val kept =
            b.expenses
                .filter { b.rootOf(it.categoryId)?.id in keys }
                .count { e -> e.documentId != null || p?.of("expense", e.id)?.isNotEmpty() == true }
        Page(Scr.S185, bottom = { MainButton(t(R.string.export), { go(Scr.S284, "shopping") }, icon = Sym.Download) }) {
            block {
                Figure(
                    t(R.string.final_shopping_ledger),
                    rs(l.sumMoney { it.sum.actual }),
                    t(
                        R.string.shopping_summary_note,
                        live.filter { it.isClothing }.sumOf { it.quantity },
                        grams(gold.sumOf { it.netMg }),
                        live.filter { it.section == ShoppingSection.GIFTING }.sumOf { it.quantity },
                    ),
                )
            }
            block {
                Rows(
                    *l.filter { it.sum.actual.isPositive }
                        .map { c ->
                            @Composable {
                                Line(
                                    c.category.label(),
                                    if (c.sum.due.isPositive) t(R.string.due_amount, rs(c.sum.due)) else null,
                                    value = rs(c.sum.actual),
                                    onClick = { go(Scr.S062, c.category.id) },
                                )
                            }
                        }
                        .toTypedArray()
                )
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.huid_recorded),
                            value = "$hall / ${gold.size}",
                            valueTone = if (hall == gold.size) Tone.GOOD else Tone.WARN,
                            onClick = { go(Scr.S169) },
                        )
                    },
                    {
                        Line(
                            t(R.string.trunks_closed),
                            value = "${trunks.count { TRUNKS.isDone(it) }} / ${trunks.size}",
                            onClick = { go(Scr.S175) },
                        )
                    },
                    { Line(t(R.string.bills_kept), value = kept.toString(), onClick = { go(Scr.S181) }) },
                    {
                        Line(
                            t(R.string.still_to_buy),
                            value = live.count { it.status == ShoppingStatus.TO_BUY }.toString(),
                            onClick = { go(Scr.S166) },
                        )
                    },
                )
            }
        }
    }
