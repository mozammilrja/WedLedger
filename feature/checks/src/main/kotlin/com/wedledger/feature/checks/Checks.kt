package com.wedledger.feature.checks

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.wedledger.core.data.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Finding
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

fun Screens.checks() {
    screen(Scr.X01) { FirstSteps() }
    screen(Scr.X03) { Permissions() }
    screen(Scr.X05) { Guards() }
    screen(Scr.X06) { Shortages() }
    screen(Scr.X07) { Everywhere(it) }
}

/** What a new wedding still lacks. Everything is optional and the order is only a proposal. */
@Composable
private fun FirstSteps() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.X01)
    val g = guests()
    val k = kitchen()
    val pl = plans()
    val p = papers()
    val backup = prefs().lastBackupAt > 0
    class Step(val name: Int, val icon: String, val count: Int, val list: Scr, val add: Scr, val arg: String? = null)
    val l =
        listOf(
            Step(R.string.ceremonies, Sym.Celebration, b.ceremonies.size, Scr.S041, Scr.S059),
            Step(R.string.expenses, Sym.ReceiptLong, b.expenses.size, Scr.S091, Scr.S081),
            Step(R.string.vendors, Sym.Storefront, b.vendors.count { !it.archived }, Scr.S116, Scr.S118),
            Step(R.string.guests, Sym.Group, g?.households?.size ?: 0, Scr.S141, Scr.S143),
            Step(
                R.string.groceries_and_stock,
                Sym.ShoppingBasket,
                k?.byItem?.count { it.bought.isPositive || it.needed.isPositive } ?: 0,
                Scr.G01,
                Scr.G06,
            ),
            Step(R.string.tasks, Sym.Checklist, pl?.top?.size ?: 0, Scr.S256, Scr.S258),
            Step(R.string.papers, Sym.Description, p?.documents?.size ?: 0, Scr.S279, Scr.S302),
        )
    val next = l.firstOrNull { it.count == 0 }
    val total = l.sumOf { it.count }
    Page(
        Scr.X01,
        title = if (total == 0) t(R.string.your_wedding_keepsake) else null,
        bottom = {
            if (next != null)
                MainButton(t(R.string.add_first_of, t(next.name)), { go(next.add, next.arg) }, icon = Sym.Add)
            else
                MainButton(
                    t(R.string.back_up_now),
                    { go(Scr.S294) },
                    icon = Sym.EnhancedEncryption,
                    kind = if (backup) Kind.OUTLINE else Kind.PRIMARY,
                )
        },
    ) {
        if (total == 0)
            block {
                Panel(padding = PaddingValues(0.dp), gap = 0.dp) {
                    Illustration(
                        com.wedledger.core.designsystem.R.drawable.keepsake,
                        Modifier.fillMaxWidth().height(176.dp),
                    )
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        Arrangement.spacedBy(8.dp),
                        Alignment.CenterHorizontally,
                    ) {
                        Overline(t(R.string.a_fresh_beginning), align = TextAlign.Center)
                        Txt(t(R.string.no_entries_logged_yet), Wl.type.headlineL, align = TextAlign.Center)
                        Txt(
                            t(R.string.start_by_adding_your_first_ceremony_venue_booking_or),
                            Wl.type.body,
                            Wl.color.soft,
                            align = TextAlign.Center,
                        )
                    }
                }
            }
        else
            block {
                Figure(
                    t(R.string.first_steps),
                    t(R.string.entries_n, total),
                    t(if (next == null) R.string.first_steps_done else R.string.first_steps_note),
                ) {
                    Meter(l.count { it.count > 0 } / l.size.toFloat() to Tone.DARK)
                }
            }
        rows(l, { it.name }) { x ->
            Line(
                t(x.name),
                icon = x.icon,
                iconTone = if (x.count > 0) Tone.GOOD else Tone.SOFT,
                value = if (x.count > 0) x.count.toString() else null,
                valueTone = Tone.GOOD,
                tag = if (x.count == 0) t(R.string.add_first) else null,
                tagTone = Tone.WARN,
                onClick = { go(if (x.count > 0) x.list else x.add, if (x.count > 0) null else x.arg) },
            )
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.budget),
                        value = b.budget?.takeIf { it.isPositive }?.let { rs(it) } ?: "—",
                        onClick = { go(Scr.S061) },
                    )
                },
                {
                    Line(
                        t(R.string.backup_with_password),
                        tag = t(if (backup) R.string.done else R.string.not_yet),
                        tagTone = if (backup) Tone.GOOD else Tone.WARN,
                        onClick = { go(Scr.S294) },
                    )
                },
                {
                    Line(
                        t(R.string.unknown_is_a_dash),
                        t(R.string.unknown_is_a_dash_note),
                        plainSub = true,
                        value = "—",
                    )
                },
            )
        }
    }
}

/** The three things Android may refuse, what works without them, and how an amount is understood. */
@Composable
private fun Permissions() {
    val go = LocalGo.current
    val a = LocalActions.current
    val c = LocalContext.current
    val b = books()
    var turn by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        turn++
        onPauseOrDispose {}
    }
    val asked = remember { mutableStateListOf<String>() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { turn++ }
    class Need(val permission: String, val icon: String, val name: Int, val without: Int)
    val needs =
        listOfNotNull(
            Need(Manifest.permission.CAMERA, Sym.PhotoCamera, R.string.camera_, R.string.without_camera),
            Need(Manifest.permission.RECORD_AUDIO, Sym.Mic, R.string.microphone_, R.string.without_microphone),
            if (Build.VERSION.SDK_INT >= 33)
                Need(
                    Manifest.permission.POST_NOTIFICATIONS,
                    Sym.NotificationsActive,
                    R.string.notifications,
                    R.string.without_notifications,
                )
            else null,
        )
    val given =
        remember(turn) {
            needs.associate {
                it.permission to
                    (ContextCompat.checkSelfPermission(c, it.permission) == PackageManager.PERMISSION_GRANTED)
            }
        }
    val off = given.count { !it.value }
    val f = rememberForm("try") { mapOf("a" to "") }
    val m = f.money("a")
    val open = b?.findings?.size ?: 0
    val settings: () -> Unit = {
        a.system(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null)))
    }
    Page(
        Scr.X03,
        bottom = { MainButton(t(R.string.open_app_settings), settings, icon = Sym.Settings, kind = Kind.OUTLINE) },
    ) {
        block {
            Figure(
                t(R.string.permissions_and_input),
                if (off == 0) t(R.string.all_allowed) else t(R.string.not_allowed_n, off),
                t(R.string.permissions_note),
                tone = if (off == 0) Tone.GOOD else Tone.PLAIN,
            )
        }
        cards(needs, { it.permission }) { x ->
            val ok = given[x.permission] == true
            Panel(padding = PaddingValues(12.dp), gap = 8.dp) {
                Beside {
                    Icon(x.icon, 20.dp, if (ok) Wl.color.good else Wl.color.soft)
                    Txt(t(x.name), Wl.type.labelL, modifier = Modifier.weight(1f))
                    Tag(t(if (ok) R.string.allowed_ else R.string.off), if (ok) Tone.GOOD else Tone.WARN)
                }
                if (!ok) {
                    Txt(t(x.without), Wl.type.body, Wl.color.soft)
                    // After a second refusal Android doesn't ask any more. Then only its settings help.
                    Chips {
                        SmallButton(
                            t(if (x.permission in asked) R.string.open_app_settings else R.string.allow_),
                            {
                                if (x.permission in asked) settings()
                                else {
                                    asked += x.permission
                                    ask.launch(x.permission)
                                }
                            },
                            icon = if (x.permission in asked) Sym.Settings else Sym.Check,
                        )
                    }
                }
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.how_amounts_are_read)) }
        block {
            Panel(gap = 8.dp) {
                f.MoneyBox("a", t(R.string.type_an_amount), hint = "1,25,000.50", last = true)
                Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    if (f["a"].isNotBlank())
                        Txt(
                            if (m == null) t(R.string.not_an_amount)
                            else if (!m.isPositive) t(R.string.more_than_zero)
                            else t(R.string.is_read_as, Format.money(m)),
                            Wl.type.body,
                            if (m?.isPositive == true) Wl.color.good else Wl.color.bad,
                        )
                    else Txt(t(R.string.amounts_rule), Wl.type.label, Wl.color.soft)
                }
            }
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.entries_to_look_at),
                        value = open.toString(),
                        valueTone = if (open > 0) Tone.WARN else Tone.GOOD,
                        onClick = { go(Scr.S099) },
                    )
                },
                {
                    Line(
                        t(R.string.mistakes_stop_saving),
                        t(R.string.mistakes_stop_saving_note),
                        plainSub = true,
                        tag = t(R.string.always),
                        tagTone = Tone.GOOD,
                    )
                },
            )
        }
    }
}

/**
 * What the app asks about before it saves: bills and payments that may be there twice, and limits that would be broken.
 */
@Composable
private fun Guards() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.X05)
    val p = papers()
    val doubles =
        b.findings.filter { it is Finding.SameInvoice || it is Finding.SameReference || it is Finding.LooksDouble }
    val over = b.findings.filterIsInstance<Finding.OverCap>()
    val sum = over.sumMoney { -(it.line.left ?: Money.ZERO) }
    val near = b.categories.mapNotNull { b.categoryLine(it.id) }.filter { x -> !x.isOver && (x.usedBp ?: 0) >= 9_000 }
    Page(
        Scr.X05,
        bottom = {
            MainButton(
                t(R.string.doubles_to_compare),
                { go(Scr.S329) },
                icon = Sym.CompareArrows,
                kind = if (doubles.isEmpty()) Kind.OUTLINE else Kind.PRIMARY,
            )
        },
    ) {
        block {
            Figure(
                t(R.string.before_it_is_saved),
                if (sum.isPositive) rs(sum, true) else t(R.string.within_limits),
                t(if (sum.isPositive) R.string.over_the_limits_note else R.string.guards_note),
                tone = if (sum.isPositive) Tone.BAD else Tone.GOOD,
            )
        }
        if (doubles.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.maybe_twice)) }
            rows(doubles, { it.hashCode() }) { FindingLine(b, it) }
        }
        if (over.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.over_the_limit)) }
            rows(over, { "o" + it.line.category.id }) { FindingLine(b, it) }
        }
        if (near.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.nearly_used_up)) }
            rows(near, { "n" + it.category.id }) { x ->
                Line(
                    x.category.label(),
                    t(R.string.actual_of_cap, rs(x.sum.actual), rs(x.cap)),
                    plainSub = true,
                    value = share(x.usedBp),
                    valueTone = Tone.WARN,
                    onClick = { go(Scr.S062, x.category.id) },
                )
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.what_is_checked)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.same_bill_or_utr),
                        t(R.string.same_bill_or_utr_note),
                        plainSub = true,
                        tag = t(R.string.always),
                        tagTone = Tone.GOOD,
                    )
                },
                {
                    Line(
                        t(R.string.budget_warnings),
                        t(R.string.budget_warnings_note),
                        plainSub = true,
                        value =
                            listOf("alert75" to "75%", "alert90" to "90%", "alert100" to "100%")
                                .filter { p?.flag(it.first, true) != false }
                                .joinToString(" · ") { it.second }
                                .ifBlank { t(R.string.off) },
                        onClick = { go(Scr.S069) },
                    )
                },
            )
        }
    }
}

/** What is missing in the store, and who is waiting for money. */
@Composable
private fun Shortages() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.X06)
    val k = kitchen() ?: return Loading(Scr.X06)
    val need = remember(k) { k.consolidated() }
    class Gap(val item: GroceryItem, val left: Qty, val wanted: Qty) {
        val short
            get() = wanted - left
    }
    val gaps =
        remember(k) {
            k.byItem
                .mapNotNull { x ->
                    val dishes = need[x.item] ?: Qty.ZERO
                    val want = maxOf(dishes, x.item.lowStock ?: Qty.ZERO)
                    if (want > x.onHand) Gap(x.item, x.onHand, want) else null
                }
                .sortedByDescending { it.short }
        }
    val late = b.overdue
    val wages = k.byWorker.filter { it.toPost.isPositive }
    val n = gaps.size + late.size + wages.size
    Page(
        Scr.X06,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.shopping_list), { go(Scr.G03) }, it, Sym.PlaylistAdd, Kind.OUTLINE) },
                { MainButton(t(R.string.enter_purchase), { go(Scr.G06) }, it, Sym.Add) },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.store_and_vendors),
                t(R.string.hints_n, n),
                t(R.string.shortages_note),
                tone = if (n == 0) Tone.GOOD else Tone.WARN,
            )
        }
        if (gaps.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.not_enough_in_store)) }
            rows(gaps.take(30), { it.item.id }) { x ->
                Line(
                    x.item.label(),
                    t(R.string.have_of_need, qty(x.left, x.item.dimension), qty(x.wanted, x.item.dimension)),
                    plainSub = true,
                    value = "−" + qty(x.short, x.item.dimension),
                    valueTone = Tone.WARN,
                    onClick = { go(Scr.G05, x.item.id) },
                )
            }
        }
        if (late.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.payments_overdue)) }
            rows(late, { "d" + it.title + it.on + it.amount.paise }) { x ->
                Line(
                    x.title,
                    x.on?.let { t(R.string.due_since, dayMonth(it)) },
                    plainSub = true,
                    value = rs(x.amount),
                    valueTone = Tone.BAD,
                    onClick = {
                        val v = x.vendor
                        val e = x.expense
                        val i = x.milestone
                        if (v?.kind == VendorKind.SUPPLIER) go(Scr.G28, v.id)
                        else if (e != null) go(Scr.S092, "e:${e.id}")
                        else if (i != null) go(Scr.S092, "m:${i.id}") else go(Scr.S101)
                    },
                )
            }
        }
        if (wages.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.wages_to_settle)) }
            rows(wages, { "w" + it.worker.id }) { x ->
                Line(
                    x.worker.name,
                    x.worker.role,
                    plainSub = true,
                    value = rs(x.toPost),
                    valueTone = Tone.WARN,
                    onClick = { go(Scr.C03) },
                )
            }
        }
        if (n == 0)
            block {
                Empty(Sym.Inventory, t(R.string.nothing_missing), t(R.string.nothing_missing_note), actionIcon = null)
            }
        block {
            Rows({
                Line(
                    t(R.string.stock_never_below_zero),
                    t(R.string.stock_never_below_zero_note),
                    plainSub = true,
                    tag = t(R.string.always),
                    tagTone = Tone.GOOD,
                )
            })
        }
    }
}

private val Area.label
    get() =
        when (this) {
            Area.MONEY -> R.string.expenses
            Area.PAYMENTS -> R.string.payments
            Area.VENDORS -> R.string.vendors
            Area.GUESTS -> R.string.guests
            Area.EVENTS -> R.string.ceremonies
            Area.TASKS -> R.string.tasks
            Area.GROCERIES -> R.string.groceries
            Area.SHOPPING -> R.string.shopping_
            Area.GIFTS -> R.string.gifts
            Area.PAPERS -> R.string.papers
        }
private val Area.icon
    get() =
        when (this) {
            Area.MONEY -> Sym.ReceiptLong
            Area.PAYMENTS -> Sym.Payments
            Area.VENDORS -> Sym.Storefront
            Area.GUESTS -> Sym.Group
            Area.EVENTS -> Sym.Celebration
            Area.TASKS -> Sym.Checklist
            Area.GROCERIES -> Sym.ShoppingBasket
            Area.SHOPPING -> Sym.Checkroom
            Area.GIFTS -> Sym.Redeem
            Area.PAPERS -> Sym.Description
        }

private fun Go.open(h: Hit) =
    when (h.area) {
        Area.MONEY -> invoke(Scr.S082, h.id)
        Area.PAYMENTS -> invoke(Scr.S093, h.id)
        Area.VENDORS -> if (h.section == VendorKind.SUPPLIER.name) invoke(Scr.G27, h.id) else invoke(Scr.S119, h.id)
        Area.GUESTS -> invoke(Scr.S144, h.id)
        Area.EVENTS -> invoke(Scr.S044, h.id)
        Area.TASKS -> invoke(Scr.S259, h.id)
        Area.GROCERIES -> invoke(Scr.G05, h.id)
        Area.SHOPPING ->
            invoke(
                when (h.section) {
                    "JEWELLERY" -> Scr.S169
                    ForWhom.BRIDE.name -> Scr.S167
                    ForWhom.GROOM.name -> Scr.S168
                    else -> Scr.S166
                }
            )
        Area.GIFTS -> invoke(Scr.S225, h.id)
        Area.PAPERS -> invoke(Scr.S279, h.id)
    }

/**
 * One field that searches the whole wedding: names, notes, bill numbers, phone numbers and amounts, in both scripts.
 */
@Composable
private fun Everywhere(start: String?) {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.X07)
    val g = guests()
    val k = kitchen()
    val pl = plans()
    val th = things()
    val p = papers()
    val f = rememberForm("search") { mapOf("q" to (start ?: ""), "in" to "") }
    val q = f["q"].trim()
    val focus = remember { FocusRequester() }
    val all by
        produceState<Search?>(null, b, g, k, pl, th, p) {
            value = withContext(Dispatchers.Default) { Search.over(b, g, k, pl, th, p) }
        }
    val l by
        produceState<List<Hit>?>(null, q, all) {
            val x = all ?: return@produceState
            if (value != null) delay(80)
            value = withContext(Dispatchers.Default) { x.find(q) }
        }
    val hits = l.orEmpty()
    val only = Area.entries.find { it.name == f["in"] }
    val shown = hits.filter { only == null || it.area == only }
    val counts = hits.groupingBy { it.area }.eachCount()
    LaunchedEffect(Unit) { if (start == null && f["q"].isEmpty()) runCatching { focus.requestFocus() } }
    Page(Scr.X07) {
        block {
            f.Text(
                "q",
                t(R.string.search_everything),
                Modifier.focusRequester(focus),
                t(R.string.search_hint),
                last = true,
            )
        }
        if (q.isEmpty()) {
            block {
                Figure(t(R.string.offline_first), t(R.string.on_this_phone), t(R.string.search_note), tone = Tone.GOOD)
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.by_name_),
                            t(R.string.by_name_note),
                            plainSub = true,
                            icon = Sym.Badge,
                            iconTone = Tone.SOFT,
                        )
                    },
                    {
                        Line(
                            t(R.string.by_amount_),
                            t(R.string.by_amount_note),
                            plainSub = true,
                            icon = Sym.CurrencyRupee,
                            iconTone = Tone.SOFT,
                        )
                    },
                    {
                        Line(
                            t(R.string.by_number_),
                            t(R.string.by_number_note),
                            plainSub = true,
                            icon = Sym.ReceiptLong,
                            iconTone = Tone.SOFT,
                        )
                    },
                    { Line(t(R.string.needs_internet), tag = t(R.string.never), tagTone = Tone.GOOD) },
                )
            }
            block { Note(t(R.string.search_leaves_out), Sym.Lock) }
        } else {
            if (counts.size > 1)
                block {
                    Chips {
                        Chip(t(R.string.all_n, hits.size), only == null, { f["in"] = "" })
                        counts
                            .toList()
                            .sortedByDescending { it.second }
                            .forEach { (x, n) -> Chip(t(x.label) + " $n", only == x, { f["in"] = x.name }) }
                    }
                }
            if (l != null && shown.isEmpty())
                block {
                    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                        Empty(
                            Sym.SearchOff,
                            t(R.string.no_matches),
                            t(R.string.nothing_found_for, q),
                            t(R.string.clear_the_search),
                            Sym.Close,
                        ) {
                            f["q"] = ""
                            f["in"] = ""
                        }
                    }
                }
            else
                rows(shown, { it.area.name + it.id }) { h ->
                    Line(
                        h.title.ifBlank { t(h.area.label) },
                        listOf(t(h.area.label), h.sub, h.date?.let { dayMonth(it) }.orEmpty())
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        plainSub = true,
                        icon = h.area.icon,
                        iconTone = Tone.SOFT,
                        value = h.amount?.let { rs(it) },
                        onClick = { go.open(h) },
                    )
                }
        }
    }
}
