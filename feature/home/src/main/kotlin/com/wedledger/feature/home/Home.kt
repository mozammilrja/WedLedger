package com.wedledger.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.Due
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun Screens.home() {
    screen(Scr.S021) { Dashboard() }
    screen(Scr.S022) { Switcher() }
    screen(Scr.S023) { Overview() }
    screen(Scr.S024) { QuickActions() }
    screen(Scr.S025) { UpcomingDues() }
    screen(Scr.S026) { Countdown() }
    screen(Scr.S027) { AllWeddings() }
    screen(Scr.S029) { Customize() }
    screen(Scr.S039) { EmptyDashboard() }
    screen(Scr.S040) { Archive() }
    project()
}

/** The parts of the home screen, in their order; [on] says which are there before the user chose. */
internal enum class Part(val label: Int, val on: Boolean) {
    BUDGET(R.string.budget_and_cashflow_card, true),
    CATEGORIES(R.string.category_spend_breakdown, true),
    DUES(R.string.upcoming_vendor_dues, true),
    COUNTDOWN(R.string.ceremony_countdown_badge, true),
    GIFTS(R.string.shagun_and_gift_summary, false),
}

internal fun parts(saved: String): Set<Part> =
    if (saved.isBlank()) Part.entries.filterTo(LinkedHashSet()) { it.on }
    else saved.split(',').mapNotNullTo(LinkedHashSet()) { n -> Part.entries.find { it.name == n } }

@Composable
private fun Dashboard() {
    val b = books() ?: return Loading(Scr.S021)
    val go = LocalGo.current
    val w = b.wedding
    val p = parts(prefs().homeSections)
    val days = w.startDate?.let { ChronoUnit.DAYS.between(b.today, it) }
    if (b.expenses.isEmpty() && b.payments.isEmpty() && b.contracts.isEmpty() && b.ceremonies.isEmpty())
        return EmptyDashboard()
    Page(Scr.S021, back = null, brand = true) {
        block {
            Beside {
                Column(Modifier.weight(1f)) {
                    Row(
                        Modifier.heightIn(min = 48.dp).clip(Radius.small).clickable(role = Role.Button) {
                            go(Scr.S022)
                        },
                        Arrangement.spacedBy(4.dp),
                        Alignment.CenterVertically,
                    ) {
                        Txt(w.title, Wl.type.headline, modifier = Modifier.weight(1f, false), maxLines = 2)
                        Icon(Sym.ExpandMore, 18.dp, Wl.color.soft)
                    }
                    Small(
                        listOf(
                                range(w.startDate, w.endDate).takeIf { w.startDate != null } ?: t(R.string.date_open),
                                w.city,
                            )
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        Wl.color.soft,
                    )
                }
                if (Part.COUNTDOWN in p && days != null)
                    Box(
                        Modifier.heightIn(min = 48.dp)
                            .clip(Radius.pill)
                            .background(Wl.color.card)
                            .border(1.dp, Wl.color.hairline, Radius.pill)
                            .clickable(role = Role.Button) { go(Scr.S026) }
                            .padding(horizontal = 12.dp),
                        Alignment.Center,
                    ) {
                        Txt(if (days >= 0) t(R.string.days_n, days) else t(R.string.days_ago_n, -days), Wl.type.caps)
                    }
            }
        }
        if (w.status != WeddingStatus.ACTIVE) block { ClosedNote() }
        if (Part.BUDGET in p) block { MoneyCard(b) { go(Scr.S023) } }
        block {
            val tiles =
                listOf(
                    Triple(Sym.Add, R.string.expense, Scr.S024),
                    Triple(Sym.DocumentScanner, R.string.scan, Scr.S301),
                    Triple(Sym.Schedule, R.string.dues, Scr.S025),
                    Triple(Sym.Tune, R.string.tradition, Scr.S341),
                )
            // Four in a row; two by two when the letters are large, so no word is broken.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (row in tiles.chunked(if (largeLetters()) 2 else 4)) Row(
                    Modifier.height(IntrinsicSize.Min),
                    Arrangement.spacedBy(4.dp),
                ) {
                    for ((icon, name, to) in row) Quick(icon, t(name), to == Scr.S024) { go(to) }
                }
            }
        }
        if (Part.CATEGORIES in p) {
            val c = b.byCategory.filter { it.sum.entries > 0 }.sortedByDescending { it.sum.actual }
            block(gap = 8) {
                SectionTitle(t(R.string.category_breakdown), t(R.string.customize), { go(Scr.S029) }, tone = Tone.SOFT)
            }
            if (c.isEmpty()) block { Note(t(R.string.no_expenses_yet)) }
            else
                rows(c, { "c" + it.category.id }) { x ->
                    Line(
                        x.category.label(),
                        value = rs(x.sum.actual),
                        valueTone = if (x.isOver) Tone.BAD else Tone.PLAIN,
                        onClick = { go(Scr.S062, x.category.id) },
                    )
                }
        }
        if (Part.DUES in p) {
            val d = b.dues.filter { it.on != null }.take(3)
            if (d.isNotEmpty()) {
                block(gap = 8) {
                    SectionTitle(t(R.string.upcoming_vendor_dues), t(R.string.all), { go(Scr.S101) }, tone = Tone.SOFT)
                }
                rows(d, { "d" + (it.milestone?.id ?: it.expense!!.id) }) { x ->
                    DueLine(x, b.today) { go(Scr.S092, x.link()) }
                }
            }
        }
        if (Part.GIFTS in p) {
            block {
                Rows({
                    Line(
                        t(R.string.gifts_received),
                        value = rs(b.giftMoney),
                        valueTone = Tone.GOOD,
                        arrow = true,
                        onClick = { go(Scr.S221) },
                    )
                })
            }
        }
    }
}

/** "Paid" are payments matched with bills. Advances without a bill are named separately, never mixed in. */
@Composable
internal fun MoneyCard(b: Books, onOpen: () -> Unit) = Panel {
    val s = b.total
    val whole = maxOf(b.budget?.paise ?: 0, s.actual.paise).coerceAtLeast(1).toFloat()
    val large = largeLetters()
    if (large) Caps(t(R.string.actual_expenses))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (!large) Caps(t(R.string.actual_expenses), Modifier.weight(1f))
        Tag(
            if (b.budget == null) t(R.string.no_budget_yet) else t(R.string.share_of, share(b.usedBp), rs(b.budget)),
            if (b.remaining?.isNegative == true) Tone.BAD else Tone.PLAIN,
        )
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BigValue(rs(s.actual), modifier = Modifier.weight(1f))
        LinkText(t(R.string.overview), onOpen)
    }
    Meter(
        s.paid.paise / whole to Tone.DARK,
        s.due.paise / whole to Tone.ACCENT,
        height = 8.dp,
        label = t(R.string.meter_paid_due, rs(s.paid), rs(s.due)),
    )
    Stats(
        Triple(t(R.string.paid), rs(s.paid), Tone.PLAIN),
        Triple(t(R.string.dues), rs(s.due), if (s.due.isPositive) Tone.BAD else Tone.PLAIN),
        Triple(
            t(if (b.remaining?.isNegative == true) R.string.over_budget else R.string.remaining),
            rs(b.remaining),
            if (b.remaining?.isNegative == true) Tone.BAD else Tone.GOOD,
        ),
    )
    if (b.advanceTotal.isPositive)
        Txt(t(R.string.advances_without_bill, rs(b.advanceTotal)), Wl.type.label, Wl.color.soft)
    if (!b.isSound) Note(t(R.string.books_dont_add_up), Sym.Error, Tone.BAD)
}

@Composable
private fun RowScope.Quick(icon: String, text: String, main: Boolean, onClick: () -> Unit) {
    val ink = if (main) Wl.color.onPrimary else Wl.color.text
    Column(
        Modifier.weight(1f)
            .fillMaxHeight()
            .heightIn(min = 64.dp)
            .clip(Radius.tile)
            .background(if (main) Wl.color.primary else Wl.color.card)
            .then(if (main) Modifier else Modifier.border(1.dp, Wl.color.hairline, Radius.tile))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(4.dp),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(icon, 16.dp, ink)
        Txt(text, Wl.type.tab, ink, align = TextAlign.Center)
    }
}

@Composable
private fun Switcher() {
    val go = LocalGo.current
    val m = model()
    val all = weddings() ?: return Loading(Scr.S022)
    val now = books()?.wedding?.id
    Page(
        Scr.S022,
        state = null,
        bottom = { MainButton(t(R.string.create_new_wedding), { go(Scr.S017) }, icon = Sym.Add) },
    ) {
        block { Heading(t(R.string.switch_wedding_project), t(R.string.multi_project_vault)) }
        cards(all.filter { it.status == WeddingStatus.ACTIVE }, { it.id }) { w ->
            WeddingCard(w, w.id == now) {
                m.run { m.hub.choose(w.id) }
                go.home()
            }
        }
        block { Rows({ Line(t(R.string.manage_all_and_archived_weddings), arrow = true, onClick = { go(Scr.S027) }) }) }
    }
}

@Composable
private fun WeddingCard(w: Wedding, on: Boolean, onOpen: () -> Unit) =
    Panel(onClick = onOpen, selected = on) {
        Beside {
            Txt(w.title, Wl.type.titleL, modifier = Modifier.weight(1f))
            Tag(
                t(
                    when {
                        on -> R.string.open_now
                        w.status == WeddingStatus.CLOSED -> R.string.settled
                        w.status == WeddingStatus.ARCHIVED -> R.string.archived
                        else -> R.string.planning
                    }
                ),
                if (on || w.status == WeddingStatus.CLOSED) Tone.GOOD else Tone.SOFT,
            )
        }
        Txt(
            listOf(if (w.startDate == null) t(R.string.date_open) else range(w.startDate, w.endDate), w.city)
                .filter { it.isNotBlank() }
                .joinToString(" · "),
            Wl.type.label,
            Wl.color.soft,
        )
        Txt(t(R.string.budget_of, rs(w.budget)), Wl.type.label)
    }

@Composable
private fun Overview() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S023)
    val p = plans()
    val g = guests()
    val w = b.wedding
    val over = b.remaining?.isNegative == true
    Page(
        Scr.S023,
        state = null,
        bottom = { MainButton(t(R.string.edit_wedding_profile), { go(Scr.S028) }, kind = Kind.OUTLINE) },
    ) {
        block {
            Heading(
                w.title,
                t(R.string.executive_summary),
                listOfNotNull(
                        w.city.ifBlank { null },
                        w.startDate?.let { range(it, w.endDate) },
                        (g?.invited?.takeIf { it > 0 } ?: w.guestsExpected)?.let { t(R.string.guests_n, it) },
                    )
                    .joinToString(" · "),
            )
        }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pair2(
                    {
                        Box4(
                            it,
                            t(R.string.budget_health),
                            t(
                                when {
                                    b.budget == null -> R.string.no_budget_yet
                                    over -> R.string.over_budget
                                    (b.usedBp ?: 0) > 9_000 -> R.string.nearly_used
                                    else -> R.string.on_track
                                }
                            ),
                            if (over) Tone.BAD else if ((b.usedBp ?: 0) > 9_000) Tone.WARN else Tone.GOOD,
                        )
                    },
                    { Box4(it, t(R.string.ceremonies), b.ceremonies.size.toString()) },
                )
                Pair2(
                    {
                        Box4(
                            it,
                            t(R.string.booked_vendors),
                            b.vendors
                                .count { v ->
                                    v.kind == VendorKind.VENDOR &&
                                        v.stage in listOf(VendorStage.BOOKED, VendorStage.COMPLETED)
                                }
                                .toString(),
                        )
                    },
                    { Box4(it, t(R.string.tasks_done), p?.let { x -> "${x.done.size} / ${x.top.size}" } ?: "—") },
                )
            }
        }
        block {
            Rows(
                { Line(t(R.string.total_budget), value = rs(b.budget)) },
                { Line(t(R.string.actual_expenses), value = rs(b.total.actual)) },
                { Line(t(R.string.paid_to_date), value = rs(b.total.paid)) },
                {
                    Line(
                        t(R.string.outstanding_dues),
                        value = rs(b.total.due),
                        valueTone = if (b.total.due.isPositive) Tone.BAD else Tone.PLAIN,
                        arrow = true,
                        onClick = { go(Scr.S101) },
                    )
                },
                { Line(t(R.string.agreed_not_billed), value = rs(b.committed)) },
                { Line(t(R.string.advances), value = rs(b.advanceTotal)) },
                { Line(t(R.string.deposits_held), value = rs(b.depositsHeld), valueTone = Tone.INFO) },
            )
        }
    }
}

@Composable
internal fun Pair2(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) =
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
        a(Modifier.weight(1f).fillMaxHeight())
        b(Modifier.weight(1f).fillMaxHeight())
    }

@Composable
private fun Box4(m: Modifier, label: String, value: String, tone: Tone = Tone.PLAIN) =
    Panel(m) {
        Txt(label, Wl.type.label, Wl.color.soft)
        Txt(value, Wl.type.headline, tone.ink())
    }

@Composable
private fun QuickActions() {
    val go = LocalGo.current
    Frame(Scr.S024, back = go::back, close = true) { m ->
        Column(m.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.Bottom) {
            Heading(t(R.string.quick_actions), t(R.string.instant_capture))
            Spacer(Modifier.height(12.dp))
            Rows(
                {
                    Act(Sym.Add, true, t(R.string.log_expense), t(R.string.cash_upi_bank_transfer_or_card)) {
                        go.instead(Scr.S081)
                    }
                },
                {
                    Act(
                        Sym.DocumentScanner,
                        false,
                        t(R.string.smart_scan_receipt),
                        t(R.string.on_device_english_and_hindi_ocr),
                    ) {
                        go.instead(Scr.S301)
                    }
                },
                {
                    Act(Sym.Mic, false, t(R.string.voice_entry), t(R.string.speak_amount_vendor_and_ceremony)) {
                        go.instead(Scr.S335)
                    }
                },
                {
                    Act(Sym.Payments, false, t(R.string.record_payment), t(R.string.for_a_bill_or_as_advance)) {
                        go.instead(Scr.S092)
                    }
                },
                {
                    Act(
                        Sym.Redeem,
                        false,
                        t(R.string.record_gift_shagun),
                        t(R.string.voluntary_blessing_or_envelope_log),
                    ) {
                        go.instead(Scr.S224)
                    }
                },
                {
                    Act(Sym.ShoppingBasket, false, t(R.string.grocery_purchase), t(R.string.bill_from_a_supplier)) {
                        go.instead(Scr.G14)
                    }
                },
            )
        }
    }
}

@Composable
private fun Act(icon: String, main: Boolean, title: String, note: String, onClick: () -> Unit) =
    Line(
        title,
        note,
        plainSub = true,
        arrow = true,
        onClick = onClick,
        leading = {
            Box(
                Modifier.size(40.dp).background(if (main) Wl.color.primary else Wl.color.tone, Radius.pill),
                Alignment.Center,
            ) {
                Icon(icon, 16.dp, if (main) Wl.color.onPrimary else Wl.color.text)
            }
        },
    )

/** What a payment form needs to know to start with the right amount: the instalment or the bill. */
fun Due.link() = milestone?.let { "m:${it.id}" } ?: "e:${expense!!.id}"

@Composable
fun Due.whenText(today: LocalDate): String =
    daysLeft(today).let { d ->
        when {
            d == null -> t(R.string.no_date)
            d < 0 -> t(R.string.overdue_by_days, -d)
            d == 0L -> t(R.string.due_today)
            else -> t(R.string.in_days, d)
        }
    }

fun Due.tone(today: LocalDate) =
    daysLeft(today).let { d ->
        when {
            d == null -> Tone.SOFT
            d < 0 -> Tone.BAD
            d <= 3 -> Tone.WARN
            else -> Tone.SOFT
        }
    }

@Composable
internal fun DueLine(d: Due, today: LocalDate, onClick: () -> Unit) =
    Line(
        d.title,
        listOfNotNull(d.vendor?.name?.takeIf { it != d.title }, dayMonth(d.on).takeIf { d.on != null })
            .joinToString(" · "),
        value = rs(d.amount),
        tag = d.whenText(today),
        tagTone = d.tone(today),
        onClick = onClick,
    )

@Composable
private fun UpcomingDues() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S025)
    val d = b.dues
    Page(Scr.S025, state = null) {
        block {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Caps(t(R.string.installments_due_n, d.size), color = Wl.color.primary)
                Heading(t(R.string.upcoming_vendor_dues))
                Txt(rs(d.sumMoney { it.amount }), Wl.type.headline)
            }
        }
        if (d.isEmpty())
            block { Empty(Sym.CheckCircle, t(R.string.nothing_due), t(R.string.nothing_due_note), actionIcon = null) }
        else
            cards(d, { it.link() }) { x ->
                Panel {
                    Beside {
                        Column(Modifier.weight(1f)) {
                            Txt(x.title, Wl.type.labelL)
                            x.vendor?.name?.takeIf { it != x.title }?.let { Txt(it, Wl.type.label, Wl.color.soft) }
                        }
                        Tag(x.whenText(b.today), x.tone(b.today))
                    }
                    Txt(rs(x.amount), Wl.type.headline)
                    SmallButton(
                        t(R.string.record_payment),
                        { go(Scr.S092, x.link()) },
                        kind = if (x == d.first()) Kind.PRIMARY else Kind.QUIET,
                    )
                }
            }
    }
}

@Composable
private fun Countdown() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S026)
    val p = plans()
    val next =
        b.ceremonies.firstOrNull { it.date != null && it.date!! >= b.today && it.status == CeremonyStatus.PLANNED }
    val on = next?.date ?: b.wedding.startDate
    val tasks = p?.top.orEmpty().filter { next == null || it.ceremonyId == next.id }
    val done = tasks.count { it.doneAt != null }
    val open = tasks.filter { it.doneAt == null }
    Page(
        Scr.S026,
        state = null,
        bottom = {
            MainButton(
                t(R.string.open_ceremony_schedule),
                { if (next != null) go(Scr.S046, next.id) else go(Scr.S041) },
            )
        },
    ) {
        block {
            Panel(padding = PaddingValues(24.dp)) {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                    Caps(t(R.string.next_ceremony), color = Wl.color.primary)
                    if (on == null) Txt(t(R.string.date_open), Wl.type.headline)
                    else {
                        val d = ChronoUnit.DAYS.between(b.today, on)
                        Txt((if (d < 0) -d else d).toString(), Wl.type.display)
                        Caps(t(if (d < 0) R.string.days_ago else R.string.days_to_go))
                    }
                    Txt(next?.label() ?: b.wedding.title, Wl.type.headline, align = TextAlign.Center)
                    Small(
                        listOfNotNull(
                                on?.let { day(it) },
                                next?.startTime?.let { clock(it) },
                                next?.venue?.ifBlank { null },
                            )
                            .joinToString(" · "),
                        Wl.color.soft,
                        align = TextAlign.Center,
                    )
                }
            }
        }
        block {
            Panel {
                Row {
                    Txt(t(R.string.ceremony_readiness), Wl.type.labelL, modifier = Modifier.weight(1f))
                    Txt("$done / ${tasks.size}", Wl.type.mono)
                }
                Meter((if (tasks.isEmpty()) 0f else done / tasks.size.toFloat()) to Tone.GOOD)
                Txt(
                    if (tasks.isEmpty()) t(R.string.no_tasks_for_this_ceremony)
                    else if (open.isEmpty()) t(R.string.everything_done)
                    else t(R.string.tasks_pending_list, open.size, open.take(3).joinToString(", ") { it.title }),
                    Wl.type.label,
                    Wl.color.soft,
                )
            }
        }
    }
}

@Composable
private fun Customize() {
    val go = LocalGo.current
    val m = model()
    val saved = prefs().homeSections
    var on by rememberSaveable(saved) { mutableStateOf(parts(saved).joinToString(",") { it.name }) }
    val set = parts(on.ifBlank { "NONE" })
    Page(
        Scr.S029,
        state = null,
        bottom = {
            MainButton(
                t(R.string.apply_layout),
                {
                    m.choose { it.copy(homeSections = on.ifBlank { "NONE" }) }
                    go.back()
                },
            )
        },
    ) {
        block {
            Heading(
                t(R.string.customize_dashboard),
                t(R.string.home_layout),
                t(R.string.choose_which_financial_and_ceremony_modules_appear),
            )
        }
        block {
            Rows(
                *Part.entries
                    .map { x ->
                        @Composable {
                            SwitchLine(
                                t(x.label),
                                x in set,
                                { v ->
                                    on =
                                        Part.entries
                                            .filter { if (it == x) v else it in set }
                                            .joinToString(",") { it.name }
                                },
                            )
                        }
                    }
                    .toTypedArray()
            )
        }
    }
}

@Composable
private fun EmptyDashboard() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S039)
    Page(Scr.S039, back = null, brand = true, tabs = true) {
        block {
            Panel(padding = PaddingValues(24.dp), gap = 12.dp) {
                Box(Modifier.size(56.dp).background(Wl.color.tone, Radius.tile), Alignment.Center) {
                    Icon(Sym.AccountBalanceWallet, 28.dp, Wl.color.primary)
                }
                Txt(t(R.string.your_wedding_ledger_is_empty), Wl.type.displayM)
                Txt(t(R.string.start_by_choosing_your_ceremony_traditions_scanning_your), Wl.type.body, Wl.color.soft)
            }
        }
        block(gap = 8) { MainButton(t(R.string.n1_choose_wedding_tradition), { go(Scr.S341) }, icon = Sym.Tune) }
        block {
            MainButton(
                t(R.string.n2_log_first_expense_or_scan_bill),
                { go(Scr.S024) },
                icon = Sym.DocumentScanner,
                kind = Kind.OUTLINE,
            )
        }
        block {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Txt(b.wedding.title, Wl.type.label, Wl.color.soft)
                LinkText(t(R.string.edit_wedding_profile), { go(Scr.S028) })
            }
        }
    }
}

/** The "More" tab: the weddings on this phone, and every part of the app. */
@Composable
private fun AllWeddings() {
    val go = LocalGo.current
    val m = model()
    val all = weddings() ?: return Loading(Scr.S027)
    val b = books()
    Page(Scr.S027, state = null, back = null, tabs = true) {
        block { Heading(t(R.string.all_weddings), t(R.string.projects_on_device_n, all.size)) }
        cards(all.filter { it.status == WeddingStatus.ACTIVE }, { it.id }) { w ->
            val on = w.id == b?.wedding?.id
            Panel(
                onClick = {
                    m.run { m.hub.choose(w.id) }
                    if (on) go(Scr.S030) else go.home()
                },
                selected = on,
            ) {
                Beside(gap = 0.dp) {
                    Txt(w.title, Wl.type.titleL, modifier = Modifier.weight(1f))
                    Tag(t(if (on) R.string.open_now else R.string.planning), if (on) Tone.GOOD else Tone.SOFT)
                }
                if (on && b != null) {
                    Meter((b.usedBp ?: 0) / 10_000f to Tone.BAD)
                    Beside(gap = 0.dp) {
                        Txt("${rs(b.total.actual)} / ${rs(b.budget)}", Wl.type.mono, modifier = Modifier.weight(1f))
                        LinkText(t(R.string.edit), { go(Scr.S028) })
                    }
                } else Txt(t(R.string.budget_of, rs(w.budget)), Wl.type.label, Wl.color.soft)
            }
        }
        block {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.archive_n, all.count { w -> w.status != WeddingStatus.ACTIVE }),
                        { go(Scr.S040) },
                        it,
                        Sym.Archive,
                        Kind.OUTLINE,
                    )
                },
                { MainButton(t(R.string.add_wedding_project), { go(Scr.S017) }, it, Sym.Add) },
            )
        }
        if (b != null) {
            block(gap = 8) { SectionTitle(t(R.string.everything_in_this_wedding)) }
            rows(PLACES, { it.to }) { x ->
                Line(t(x.name), t(x.note), icon = x.icon, plainSub = true, arrow = true, onClick = { go(x.to) })
            }
        }
    }
}

private class Place(val to: Scr, val icon: String, val name: Int, val note: Int)

private val PLACES =
    listOf(
        Place(Scr.S030, Sym.Favorite, R.string.wedding_profile, R.string.place_profile),
        Place(Scr.S061, Sym.PieChart, R.string.budget, R.string.place_budget),
        Place(Scr.S091, Sym.ReceiptLong, R.string.expenses_and_payments, R.string.place_ledger),
        Place(Scr.S116, Sym.Storefront, R.string.vendors_and_contracts, R.string.place_vendors),
        Place(Scr.S141, Sym.Group, R.string.guests_and_invitations, R.string.place_guests),
        Place(Scr.S166, Sym.Diamond, R.string.shopping_and_jewellery, R.string.place_shopping),
        Place(Scr.S186, Sym.Restaurant, R.string.catering_and_kitchen, R.string.place_catering),
        Place(Scr.G01, Sym.ShoppingBasket, R.string.groceries_and_stock, R.string.place_groceries),
        Place(Scr.S206, Sym.Hotel, R.string.stay_and_transport, R.string.place_stay),
        Place(Scr.S221, Sym.Redeem, R.string.gifts_and_contributions, R.string.place_gifts),
        Place(Scr.S256, Sym.Checklist, R.string.tasks_and_reminders, R.string.place_tasks),
        Place(Scr.S236, Sym.Calculate, R.string.calculators, R.string.place_calculators),
        Place(Scr.S341, Sym.Celebration, R.string.traditions_and_ceremonies, R.string.place_traditions),
        Place(Scr.S271, Sym.Summarize, R.string.reports_and_documents, R.string.place_reports),
        Place(Scr.S286, Sym.Settings, R.string.settings_and_backup, R.string.place_settings),
        Place(Scr.X07, Sym.Search, R.string.search_everything, R.string.place_search),
    )

@Composable
private fun Archive() {
    val go = LocalGo.current
    val m = model()
    val all = weddings() ?: return Loading(Scr.S040)
    val old = all.filter { it.status != WeddingStatus.ACTIVE }
    Page(
        Scr.S040,
        state = null,
        bottom = { MainButton(t(R.string.back_to_active_weddings), { go.tab(Tab.MORE) }, kind = Kind.OUTLINE) },
    ) {
        block { Heading(t(R.string.wedding_archive), t(R.string.completed_projects)) }
        if (old.isEmpty())
            block {
                Empty(Sym.Archive, t(R.string.archive_is_empty), t(R.string.archive_is_empty_note), actionIcon = null)
            }
        else
            cards(old, { it.id }) { w ->
                Panel {
                    Beside(gap = 0.dp) {
                        Txt(w.title, Wl.type.labelL, modifier = Modifier.weight(1f))
                        Tag(t(if (w.closedAt != null) R.string.settled else R.string.archived), Tone.GOOD)
                    }
                    Small(
                        listOf(range(w.startDate, w.endDate), w.city).filter { it.isNotBlank() }.joinToString(" · "),
                        Wl.color.soft,
                    )
                    Beside(gap = 0.dp) {
                        Txt(t(R.string.read_only_encrypted_vault), Wl.type.label, Wl.color.soft, Modifier.weight(1f))
                        LinkText(
                            t(R.string.open),
                            {
                                m.run { m.hub.choose(w.id) }
                                go(Scr.S400)
                            },
                        )
                    }
                }
            }
    }
}
