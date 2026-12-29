package com.wedledger.feature.kitchen

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.Catalogue
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.VendorLine
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import com.wedledger.core.ui.Field.What.*
import java.math.BigDecimal
import java.math.RoundingMode

internal fun Screens.catering() {
    screen(Scr.S186) { Board() }
    screen(Scr.S187) { Teams() }
    screen(Scr.S188) { Menus() }
    screen(Scr.S189) { Zones() }
    screen(Scr.S190) { Tasting() }
    screen(Scr.S191) { HeadcountLock() }
    screen(Scr.S192) { Counters() }
    screen(Scr.S193) { Drinks() }
    screen(Scr.S194) { SweetBoxes() }
    screen(Scr.S195) { Roster() }
    screen(Scr.S196) { Crockery() }
    screen(Scr.S197) { VipTables() }
    screen(Scr.S198) { CrewPacks() }
    screen(Scr.S199) { Rescue() }
    screen(Scr.S200) { Reconcile() }
    screen(Scr.S201) { Balance() }
    screen(Scr.S202) { Buffet() }
    screen(Scr.S203) { WaterAndIce() }
    screen(Scr.S204) { ServiceIssues() }
    screen(Scr.S205) { Summary() }
}

private fun Books.cateringRoot() = Catalogue.categoryId(wedding.id, "catering")

/** Whoever has a contract or a bill in the catering category. Nobody has to be marked by hand. */
internal fun Books.caterers(): List<VendorLine> {
    val root = cateringRoot()
    val ids =
        contracts.filter { it.status.binds && rootOf(it.categoryId)?.id == root }.map { it.vendorId } +
            expenses.filter { rootOf(it.categoryId)?.id == root }.mapNotNull { it.vendorId }
    return ids.distinct().mapNotNull(::vendorLine).filter { it.vendor.kind == VendorKind.VENDOR }
}

/**
 * One meal: how many plates were promised, how many were served, and at what price. An agreement, not an expense: the
 * bill is what counts in the books.
 */
internal class Plates(val line: RegisterLine) {
    val promised = line.count ?: 0
    val served = line.target
    val rate = line.amount ?: Money.ZERO
    val moreRate = Money.parse(line.extra) ?: rate
    val more = ((served ?: 0) - promised).coerceAtLeast(0)
    val base = rate * promised.toLong()
    val extra = moreRate * more.toLong()
    val total = base + extra
}

@Composable internal fun plates(): List<Plates>? = plans()?.list("plates")?.map(::Plates)

@Composable
private fun Board() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S186)
    val k = kitchen() ?: return Loading(Scr.S186)
    val p = plates() ?: return Loading(Scr.S186)
    val line = b.categoryLine(b.cateringRoot())
    val total = (line?.sum?.actual ?: Money.ZERO) + (line?.committed ?: Money.ZERO)
    val n = p.sumOf { it.promised }
    val teams = b.caterers()
    val model = b.wedding.cateringModel
    Page(Scr.S186) {
        block {
            Figure(
                t(R.string.catering_and_hospitality),
                rs(total),
                if (n > 0) t(R.string.average_per_plate, about(p.sumMoney { it.base }.share(1, n.toLong())), p.size)
                else t(R.string.catering_board_note),
                tag = if (n > 0) t(R.string.plates_locked, n) else null,
                tagTone = Tone.GOOD,
            ) {
                Beside(align = Alignment.Top) {
                    StatTile(
                        t(R.string.paid_so_far_),
                        rs(line?.sum?.paid ?: Money.ZERO),
                        Modifier.weight(1f),
                        Tone.GOOD,
                    )
                    StatTile(t(R.string.kitchen_teams), teams.size.toString(), Modifier.weight(1f))
                }
            }
        }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caps(t(R.string.who_cooks))
                Chips {
                    CateringModel.entries.forEach { x ->
                        Chip(
                            t(
                                when (x) {
                                    CateringModel.SELF_MANAGED -> R.string.we_cook_ourselves
                                    CateringModel.FULL_SERVICE -> R.string.full_service_caterer
                                    CateringModel.HYBRID -> R.string.both_together
                                    CateringModel.COMMUNITY -> R.string.community_kitchen
                                }
                            ),
                            model == x,
                            {
                                m.send { w, op ->
                                    m.ledger.changeWedding(
                                        w,
                                        op,
                                        b.wedding.copy(cateringModel = if (model == x) null else x),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
        block { m.Refusal() }
        val own =
            listOf(
                Triple(Sym.ShoppingBasket, R.string.groceries_and_stock, Scr.G01),
                Triple(Sym.SoupKitchen, R.string.cook_and_labour, Scr.C01),
                Triple(Sym.Badge, R.string.helpers_wages_and_attendance, Scr.C02),
                Triple(Sym.PropaneTank, R.string.fuel_vessels_and_rent, Scr.C05),
                Triple(Sym.Schedule, R.string.cooking_schedule, Scr.C06),
                Triple(Sym.Calculate, R.string.true_cost_per_guest, Scr.C08),
            )
        val served =
            listOf(
                Triple(Sym.SoupKitchen, R.string.catering_vendor_and_kitchen_hub, Scr.S187),
                Triple(Sym.Lock, R.string.per_plate_cost_and_headcount_lock, Scr.S191),
                Triple(Sym.Calculate, R.string.catering_bill_and_plate_reconciliation, Scr.S200),
                Triple(Sym.Payments, R.string.catering_advance_and_balance_due, Scr.S201),
            )
        val both =
            listOf(
                Triple(Sym.MenuBook, R.string.ceremony_menu_planner, Scr.S188),
                Triple(Sym.Verified, R.string.dietary_and_religious_food_rules, Scr.S189),
                Triple(Sym.FactCheck, R.string.food_tasting_scorecard, Scr.S190),
                Triple(Sym.Storefront, R.string.live_food_counters_and_stalls, Scr.S192),
                Triple(Sym.LocalBar, R.string.beverage_and_welcome_drinks_plan, Scr.S193),
                Triple(Sym.Cake, R.string.mithai_and_sweet_box_orders, Scr.S194),
                Triple(Sym.Groups, R.string.kitchen_staff_and_service_roster, Scr.S195),
                Triple(Sym.Flatware, R.string.crockery_cutlery_and_chafing, Scr.S196),
                Triple(Sym.TableRestaurant, R.string.vip_and_elder_table_service, Scr.S197),
                Triple(Sym.LunchDining, R.string.vendor_and_crew_meal_tracker, Scr.S198),
                Triple(Sym.Map, R.string.dining_layout_and_buffet_flow, Scr.S202),
                Triple(Sym.WaterDrop, R.string.drinking_water_and_ice_supply, Scr.S203),
                Triple(Sym.ReportProblem, R.string.catering_issue_and_shortage_log, Scr.S204),
                Triple(Sym.VolunteerActivism, R.string.leftover_food_and_donation_plan, Scr.S199),
                Triple(Sym.Recycling, R.string.food_wastage_and_leftover_settlement, Scr.C07),
                Triple(Sym.Summarize, R.string.catering_summary_and_export, Scr.S205),
            )
        val groups = buildList {
            if (model != CateringModel.FULL_SERVICE) add(R.string.own_kitchen to own)
            if (model != CateringModel.SELF_MANAGED && model != CateringModel.COMMUNITY)
                add(R.string.with_a_caterer to served)
            add(R.string.menu_and_service to both)
        }
        for ((title, l) in groups) {
            block(key = "t$title", gap = 8) { SectionTitle(t(title)) }
            rows(l, { it.third }) { (i, x, to) ->
                Line(
                    t(x),
                    if (to == Scr.G01) rs(k.stockValue) else null,
                    icon = i,
                    iconTone = Tone.SOFT,
                    arrow = true,
                    onClick = { go(to) },
                )
            }
        }
    }
}

private val TEAMS =
    ListSpec(
        "kitchens",
        R.string.kitchen_team,
        listOf(
            field(TITLE, R.string.team, true),
            field(DETAIL, R.string.zone_and_equipment),
            field(COUNT, R.string.people),
            field(PERSON, R.string.head_cook),
            field(EXTRA, R.string.fssai_number),
            field(VENDOR, R.string.vendor),
        ),
        listOf(
            ListState("open", R.string.to_check, Tone.WARN),
            ListState("ok", R.string.hygiene_checked, Tone.GOOD, true),
        ),
    )

@Composable
private fun Teams() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S187)
    val v = b.caterers()
    RegisterPage(
        Scr.S187,
        TEAMS,
        t(R.string.kitchen_and_hygiene_hub),
        t(R.string.teams_empty),
        Sym.SoupKitchen,
        head = { l ->
            Head(
                l.size.toString(),
                t(R.string.kitchen_teams),
                t(R.string.teams_note, l.sumOf { it.count ?: 0 }),
                if (l.isNotEmpty())
                    (if (l.all { TEAMS.isDone(it) }) t(R.string.all_checked)
                    else t(R.string.to_check_n, l.count { !TEAMS.isDone(it) }))
                else null,
                if (l.all { TEAMS.isDone(it) }) Tone.GOOD else Tone.WARN,
            )
        },
        after = {
            if (v.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.catering_vendors)) }
                rows(v, { "v" + it.vendor.id }) { x ->
                    Line(
                        x.vendor.name,
                        x.vendor.trade,
                        value = rs(x.value),
                        arrow = true,
                        onClick = { go(Scr.S119, x.vendor.id) },
                    )
                }
            }
        },
    )
}

/** Dishes by ceremony. Locking a menu only says it is agreed; the recipes and numbers can still be corrected. */
@Composable
private fun Menus() =
    WithKitchen(Scr.S188) { b, k ->
        val go = LocalGo.current
        val m = model()
        val p = papers()
        val l = b.ceremonies.filter { it.status != CeremonyStatus.CANCELLED }
        fun locked(c: Ceremony) = p?.flag("menu.locked.${c.id}", false) == true
        val rest = k.dishes.filter { d -> d.ceremonyId == null }
        Page(
            Scr.S188,
            bottom = { MainButton(t(R.string.recipes_and_ingredients), { go(Scr.C04) }, icon = Sym.RestaurantMenu) },
        ) {
            block {
                Figure(
                    t(R.string.ceremony_menus),
                    k.dishes.size.toString(),
                    t(R.string.menus_note),
                    unit = t(R.string.dishes),
                )
            }
            block { m.Refusal() }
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
                rows(l, { it.id }) { c ->
                    val d = k.dishes.filter { it.ceremonyId == c.id }
                    val on = locked(c)
                    val names = d.take(4).map { it.label() }.joinToString(", ")
                    Line(
                        c.label() + " · " + t(R.string.items_n, d.size),
                        names.ifBlank { t(R.string.no_dishes) } + if (d.size > 4) " …" else "",
                        plainSub = true,
                        tag = if (d.isEmpty()) null else t(if (on) R.string.locked else R.string.open_),
                        tagTone = if (on) Tone.GOOD else Tone.WARN,
                        onClick = { go(Scr.C04, "y:${c.id}") },
                        trailing =
                            if (d.isEmpty()) null
                            else
                                ({
                                    RoundButton(
                                        if (on) Sym.LockOpen else Sym.Lock,
                                        t(if (on) R.string.unlock else R.string.lock_menu),
                                        {
                                            m.send { w, op ->
                                                m.registry.save(
                                                    w,
                                                    op,
                                                    Setting(w, "menu.locked.${c.id}", if (on) "0" else "1"),
                                                )
                                            }
                                        },
                                        edge = false,
                                    )
                                }),
                    )
                }
            if (rest.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.whole_wedding)) }
                rows(rest, { it.id }) { d ->
                    Line(
                        d.label(),
                        listOf(d.meal.label(), d.diet.label()).joinToString(" · "),
                        onClick = { go(Scr.C04, "d:${d.id}") },
                    )
                }
            }
            val diets = k.dishes.groupBy { it.diet }
            if (diets.size > 1) {
                block(gap = 8) { SectionTitle(t(R.string.by_diet)) }
                block {
                    Rows(
                        *diets
                            .toList()
                            .sortedBy { it.first }
                            .map { (d, x) -> @Composable { Fact(d.label(), x.size.toString()) } }
                            .toTypedArray()
                    )
                }
            }
        }
    }

@Composable
private fun Zones() {
    val g = guests()
    val d = g?.diets().orEmpty().filterValues { it > 0 }
    val go = LocalGo.current
    RegisterPage(
        Scr.S189,
        ZONES,
        t(R.string.dietary_and_kitchen_rules),
        t(R.string.zones_empty),
        Sym.Verified,
        head = { l ->
            Head(
                l.size.toString(),
                t(R.string.prep_zones),
                t(R.string.zones_note),
                if (l.isNotEmpty() && l.all { ZONES.isDone(it) }) t(R.string.all_separated) else null,
                Tone.GOOD,
            )
        },
        before = {
            if (d.isNotEmpty())
                block {
                    Rows(
                        *d.toList()
                            .sortedWith(
                                compareByDescending<kotlin.Pair<Diet?, Int>> { it.second }
                                    .thenBy { it.first?.ordinal ?: 99 }
                            )
                            .map { (x, n) ->
                                @Composable {
                                    Line(
                                        x?.label() ?: t(R.string.not_asked_yet),
                                        value = n.toString(),
                                        valueTone = if (x == null) Tone.WARN else Tone.PLAIN,
                                        onClick = { go(Scr.S157) },
                                    )
                                }
                            }
                            .toTypedArray()
                    )
                }
            if (!g?.allergies.isNullOrEmpty())
                block {
                    Note(
                        t(R.string.allergies_n, g!!.allergies.size),
                        Sym.Warning,
                        Tone.WARN,
                        action = { SmallButton(t(R.string.open), { go(Scr.S157) }) },
                    )
                }
        },
    )
}

/** "4.8": out of five, with one decimal. */
private fun score(x: String): BigDecimal? = Qty.parseNumber(x)?.takeIf { it <= BigDecimal(5) }

private val TASTING =
    ListSpec(
        "tasting",
        R.string.tasted_dish,
        listOf(
            field(TITLE, R.string.dish, true),
            field(MEASURE, R.string.score_out_of_five, true),
            field(PERSON, R.string.tasted_by),
            field(DETAIL, R.string.what_to_change),
            field(VENDOR, R.string.vendor),
        ),
        listOf(ListState("ok", R.string.approved, Tone.GOOD, true), ListState("change", R.string.change_it, Tone.WARN)),
    )

@Composable
private fun Tasting() =
    RegisterPage(
        Scr.S190,
        TASTING,
        t(R.string.tasting_panel_average),
        t(R.string.tasting_empty),
        Sym.FactCheck,
        head = { l ->
            val s = l.mapNotNull { score(it.measure) }
            Head(
                if (s.isEmpty()) "—"
                else s.reduce { a, x -> a + x }.divide(BigDecimal(s.size), 1, RoundingMode.HALF_UP).toPlainString(),
                t(R.string.of_five),
                t(R.string.tasting_note, l.size, l.count { it.state == "change" }),
            )
        },
        value = { x -> score(x.measure)?.toPlainString() ?: "—" },
        without = setOf(MEASURE),
    )

@Composable
private fun PlateSheet(b: Books, old: RegisterLine?, id: String, m: ScreenModel, onClose: () -> Unit) {
    val f =
        rememberForm(id) {
            mapOf(
                "title" to (old?.title ?: ""),
                "y" to (old?.ceremonyId ?: ""),
                "v" to (old?.vendorId ?: b.caterers().singleOrNull()?.vendor?.id ?: ""),
                "n" to (old?.count?.toString() ?: ""),
                "rate" to Form.text(old?.amount),
                "more" to (old?.extra ?: ""),
                "served" to (old?.target?.toString() ?: ""),
            )
        }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val name = b.ceremony(f.or("y"))?.let { it.label() }.orEmpty()
    Sheet(t(R.string.meal_and_plates), onClose) {
        ClosedNote()
        f.Pick(
            "y",
            t(R.string.ceremony),
            b.ceremonies.map { Option(it.id, it.label(), dayMonth(it.date)) },
            none = t(R.string.whole_wedding),
        )
        f.Text("title", t(R.string.meal), hint = name.ifBlank { t(R.string.dinner) })
        f.Pick(
            "v",
            t(R.string.vendor),
            b.vendors.filter { !it.archived && it.kind == VendorKind.VENDOR }.map { Option(it.id, it.name, it.trade) },
            none = t(R.string.none),
        )
        Beside(align = Alignment.Top) {
            f.NumberBox("n", t(R.string.guaranteed_plates), Modifier.weight(1f))
            f.MoneyBox("rate", t(R.string.price_per_plate), Modifier.weight(1f))
        }
        Beside(align = Alignment.Top) {
            f.MoneyBox("more", t(R.string.price_of_extra_plates), Modifier.weight(1f), hint = f["rate"].ifBlank { "0" })
            f.NumberBox("served", t(R.string.plates_served), Modifier.weight(1f), hint = "—", last = true)
        }
        f.OtherIssues("n", "rate", "more", "served", "title")
        MainButton(
            t(R.string.save),
            {
                val n = f.int("n")
                val rate = f.money("rate")
                f.issues =
                    listOfNotNull(
                        if (n == null) Issue(Problem.NOT_A_NUMBER, "n") else null,
                        if (rate == null) Issue(Problem.NOT_A_NUMBER, "rate") else null,
                        if (f["more"].isNotBlank() && f.money("more") == null) Issue(Problem.NOT_A_NUMBER, "more")
                        else null,
                        if (f["served"].isNotBlank() && f.int("served") == null) Issue(Problem.NOT_A_NUMBER, "served")
                        else null,
                    )
                if (f.issues.isEmpty())
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            onClose()
                        },
                    ) { w, op ->
                        m.registry.savePlates(
                            w,
                            op,
                            (old ?: RegisterLine(id, w, b.wedding.mode.defaultSide, "plates", "")).copy(
                                title = f["title"].trim().ifBlank { name },
                                ceremonyId = f.or("y"),
                                vendorId = f.or("v"),
                                count = n,
                                amount = rate,
                                extra = f["more"].trim(),
                                target = f.int("served"),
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
                t(R.string.delete),
                { m.send(f, { onClose() }) { w, op -> m.registry.remove(w, "$op:x", old) } },
                tone = Tone.SOFT,
            )
    }
}

@Composable
private fun HeadcountLock() {
    val m = model()
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S191)
    val l = plates() ?: return Loading(Scr.S191)
    val g = guests()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val n = l.sumOf { it.promised }
    val sum = l.sumMoney { it.base }
    Page(Scr.S191, bottom = { MainButton(t(R.string.meal_and_plates), { open = newId() }, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.guaranteed_headcount),
                n.toString(),
                t(R.string.headcount_note),
                unit = t(R.string.plates),
                tag = if (n > 0) t(R.string.average_amount, about(sum.share(1, n.toLong()))) else null,
            )
        }
        if (l.isEmpty()) block { Empty(Sym.Lock, t(R.string.no_plates), t(R.string.no_plates_note), actionIcon = null) }
        else
            rows(l, { it.line.id }) { x ->
                val yes = g?.byCeremony?.find { it.ceremony.id == x.line.ceremonyId }?.attending
                Line(
                    x.line.title,
                    listOfNotNull(
                            b.ceremony(x.line.ceremonyId)?.label()?.takeIf { it != x.line.title },
                            t(R.string.plates_n, x.promised),
                            yes?.let { t(R.string.coming_n, it) },
                        )
                        .joinToString(" · "),
                    value = rs(x.rate),
                    tag = if (yes != null && yes > x.promised) t(R.string.too_few_plates) else rs(x.base),
                    tagTone = if (yes != null && yes > x.promised) Tone.BAD else Tone.SOFT,
                    plainTag = true,
                    onClick = { open = x.line.id },
                )
            }
        if (l.isNotEmpty())
            block {
                Rows(
                    { Line(t(R.string.together), value = rs(sum)) },
                    { Line(t(R.string.compare_with_the_bill), arrow = true, onClick = { go(Scr.S200) }) },
                )
            }
    }
    open?.let { id -> PlateSheet(b, l.find { it.line.id == id }?.line, id, m) { open = null } }
}

private val COUNTERS =
    ListSpec(
        "counters",
        R.string.stall,
        listOf(
            field(TITLE, R.string.what_is_served, true),
            field(DETAIL, R.string.place),
            field(COUNT, R.string.cooks),
            field(EXTRA, R.string.power_and_water),
            field(CEREMONY, R.string.ceremony),
            field(VENDOR, R.string.vendor),
        ),
        listOf(ListState("open", R.string.safety_check, Tone.WARN), ListState("ok", R.string.cleared, Tone.GOOD, true)),
    )

@Composable
private fun Counters() =
    RegisterPage(
        Scr.S192,
        COUNTERS,
        t(R.string.live_stations),
        t(R.string.counters_empty),
        Sym.Storefront,
        head = { l ->
            Head(
                l.size.toString(),
                t(R.string.active_stalls),
                t(R.string.counters_note),
                l.count { !COUNTERS.isDone(it) }.takeIf { it > 0 }?.let { t(R.string.to_check_n, it) },
                Tone.WARN,
            )
        },
    )

private val DRINKS =
    ListSpec(
        "drinks",
        R.string.beverage,
        listOf(
            field(TITLE, R.string.what_is_served, true),
            field(DETAIL, R.string.place),
            field(COUNT, R.string.servings),
            field(AMOUNT, R.string.cost),
            field(CEREMONY, R.string.ceremony),
            field(VENDOR, R.string.vendor),
        ),
        category = "treats",
    )

@Composable
private fun Drinks() =
    RegisterPage(
        Scr.S193,
        DRINKS,
        t(R.string.beverage_and_mocktail_bars),
        t(R.string.drinks_empty),
        Sym.LocalBar,
        head = { l ->
            Head(rs(l.sumMoney { it.amount ?: Money.ZERO }), null, t(R.string.drinks_note, l.sumOf { it.count ?: 0 }))
        },
        value = { x -> x.amount?.let { rs(it) } },
    )

private val BOXES =
    ListSpec(
        "sweetboxes",
        R.string.sweet_box,
        listOf(
            field(TITLE, R.string.what_is_in_it, true),
            field(COUNT, R.string.boxes, true),
            field(AMOUNT, R.string.cost_of_all),
            field(DETAIL, R.string.for_whom_and_shelf_life),
            field(DATE, R.string.pick_up_on),
            field(VENDOR, R.string.vendor),
        ),
        listOf(
            ListState("ordered", R.string.ordered, Tone.WARN),
            ListState("ready", R.string.ready, Tone.INFO),
            ListState("given", R.string.handed_out, Tone.GOOD, true),
        ),
        category = "treats",
    )

@Composable
private fun SweetBoxes() =
    RegisterPage(
        Scr.S194,
        BOXES,
        t(R.string.bhaji_and_sweet_boxes),
        t(R.string.boxes_empty),
        Sym.Cake,
        head = { l ->
            Head(
                l.sumOf { it.count ?: 0 }.toString(),
                t(R.string.boxes),
                t(R.string.boxes_note, rs(l.sumMoney { it.amount ?: Money.ZERO })),
            )
        },
    )

private val ROSTER =
    ListSpec(
        "roster",
        R.string.service_team,
        listOf(
            field(TITLE, R.string.team, true),
            field(COUNT, R.string.people, true),
            field(DETAIL, R.string.task),
            field(TIME, R.string.from_time),
            field(PERSON, R.string.captain),
            field(CEREMONY, R.string.ceremony),
            field(VENDOR, R.string.vendor),
        ),
        listOf(
            ListState("planned", R.string.planned, Tone.SOFT),
            ListState("briefed", R.string.briefed, Tone.GOOD),
            ListState("here", R.string.on_site, Tone.GOOD, true),
        ),
    )

@Composable
private fun Roster() {
    val k = kitchen()
    val go = LocalGo.current
    val own = k?.workers.orEmpty().filter { !it.archived }.sumOf { it.headcount }
    RegisterPage(
        Scr.S195,
        ROSTER,
        t(R.string.hospitality_crew_roster),
        t(R.string.roster_empty),
        Sym.Badge,
        head = { l -> Head(l.sumOf { it.count ?: 0 }.toString(), t(R.string.staff_assigned), t(R.string.roster_note)) },
        value = { it.count?.toString() },
        without = setOf(COUNT),
        after = {
            if (own > 0)
                block {
                    Rows({
                        Line(
                            t(R.string.own_helpers),
                            t(R.string.helpers_wages_and_attendance),
                            value = own.toString(),
                            arrow = true,
                            onClick = { go(Scr.C02) },
                        )
                    })
                }
        },
    )
}

private val CROCKERY =
    ListSpec(
        "crockery",
        R.string.serviceware,
        listOf(
            field(TITLE, R.string.what_is_it, true),
            field(COUNT, R.string.pieces, true),
            field(TARGET, R.string.given_back),
            field(DETAIL, R.string.note),
            field(VENDOR, R.string.vendor),
        ),
    )

@Composable
private fun Crockery() =
    RegisterPage(
        Scr.S196,
        CROCKERY,
        t(R.string.serviceware_inventory),
        t(R.string.crockery_empty),
        Sym.Flatware,
        head = { l ->
            val open = l.filter { it.target != null }.sumOf { (it.count ?: 0) - (it.target ?: 0) }
            Head(
                Format.group(l.sumOf { it.count ?: 0 }.toLong()),
                t(R.string.pieces),
                t(R.string.crockery_note),
                if (open > 0) t(R.string.missing_pieces, open) else null,
                Tone.WARN,
            )
        },
        value = { x -> (x.target?.let { "$it / " } ?: "") + (x.count ?: 0) },
        without = setOf(COUNT),
    )

private val VIP =
    ListSpec(
        "viptables",
        R.string.vip_table,
        listOf(
            field(TITLE, R.string.tables, true),
            field(COUNT, R.string.seats, true),
            field(PERSON, R.string.captain),
            field(DETAIL, R.string.care_and_food),
            field(CEREMONY, R.string.ceremony),
        ),
        listOf(
            ListState("planned", R.string.planned, Tone.SOFT),
            ListState("briefed", R.string.briefed, Tone.GOOD, true),
        ),
    )

@Composable
private fun VipTables() {
    val g = guests()
    val go = LocalGo.current
    val need = g?.vip.orEmpty().sumOf { it.seats }
    RegisterPage(
        Scr.S197,
        VIP,
        t(R.string.sit_down_plated_service),
        t(R.string.vip_empty),
        Sym.TableRestaurant,
        head = { l ->
            val seats = l.sumOf { it.count ?: 0 }
            Head(
                l.size.toString(),
                t(R.string.vip_tables),
                t(R.string.vip_note, seats, need),
                if (need > seats) t(R.string.seats_missing_n, need - seats) else null,
                Tone.WARN,
            )
        },
        value = { x -> x.count?.let { t(R.string.seats_n, it) } },
        without = setOf(COUNT),
        after = {
            block {
                Rows({
                    Line(t(R.string.vips_and_elders), value = need.toString(), arrow = true, onClick = { go(Scr.S158) })
                })
            }
        },
    )
}

/** Meals for the people who work there. They are never part of the guests' plates. */
@Composable
private fun CrewPacks() {
    val m = model()
    val p = papers()
    val f = rememberForm("pack") { mapOf("price" to (p?.setting("crew.pack") ?: "")) }
    val price = f.money("price")
    RegisterPage(
        Scr.S198,
        CREW,
        t(R.string.crew_meal_allocation),
        t(R.string.crew_empty),
        Sym.LunchDining,
        head = { l ->
            val n = l.sumOf { it.count ?: 0 }
            Head(n.toString(), t(R.string.meal_packs), t(R.string.crew_packs_note), price?.let { rs(it * n.toLong()) })
        },
        value = { it.count?.toString() },
        without = setOf(COUNT),
        after = {
            block {
                Panel(gap = 12.dp) {
                    f.MoneyBox("price", t(R.string.price_per_pack), hint = t(R.string.not_known), last = true)
                    if (f.isTouched)
                        SmallButton(
                            t(R.string.remember_this),
                            { m.send(f) { w, op -> m.registry.save(w, op, Setting(w, "crew.pack", f["price"])) } },
                        )
                }
            }
        },
    )
}

private val RESCUE =
    ListSpec(
        "rescue",
        R.string.food_pickup,
        listOf(
            field(TITLE, R.string.who_takes_it, true),
            field(PERSON, R.string.contact_person),
            field(PHONE, R.string.phone),
            field(DATE, R.string.date),
            field(TIME, R.string.pickup_time, true),
            field(COUNT, R.string.containers),
            field(DETAIL, R.string.note),
        ),
        listOf(
            ListState("asked", R.string.asked, Tone.WARN),
            ListState("booked", R.string.booked, Tone.GOOD),
            ListState("taken", R.string.collected, Tone.GOOD, true),
        ),
    )

@Composable
private fun Rescue() {
    val go = LocalGo.current
    RegisterPage(
        Scr.S199,
        RESCUE,
        t(R.string.zero_waste_food_rescue),
        t(R.string.rescue_empty),
        Sym.VolunteerActivism,
        head = { l ->
            Head(
                l.firstOrNull { !RESCUE.isDone(it) }?.time?.let { clock(it) } ?: "—",
                t(R.string.pickup),
                t(R.string.rescue_note),
                if (l.any { it.state == "booked" }) t(R.string.booked) else null,
                Tone.GOOD,
            )
        },
        value = { x -> x.time?.let { clock(it) } },
        without = setOf(TIME),
        after = {
            block { Note(t(R.string.food_safety_note), Sym.Info, Tone.INFO) }
            block {
                Rows(
                    { Line(t(R.string.food_wastage_and_leftover_settlement), arrow = true, onClick = { go(Scr.C07) }) },
                    { Line(t(R.string.leftovers), arrow = true, onClick = { go(Scr.G26) }) },
                )
            }
        },
    )
}

/** The caterer's bill against what was agreed and served. */
@Composable
private fun Reconcile() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S200)
    val l = plates() ?: return Loading(Scr.S200)
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val crew = plans()?.list(CREW.name).orEmpty().sumOf { it.count ?: 0 }
    val pack = papers()?.setting("crew.pack")?.let(Money::parse)
    val served = l.sumOf { it.served ?: 0 }
    val base = l.sumMoney { it.base }
    val extra = l.sumMoney { it.extra }
    val more = l.sumOf { it.more }
    val crewCost = pack?.times(crew.toLong()) ?: Money.ZERO
    val should = base + extra + crewCost
    val v = l.mapNotNull { it.line.vendorId }.distinct().mapNotNull(b::vendorLine)
    val billed = v.sumMoney { it.billed }
    val paid = v.sumMoney { it.paid }
    val diff = billed - should
    val open_ = l.any { it.served == null }
    Page(
        Scr.S200,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.meal_and_plates), { open = newId() }, it, Sym.Add, Kind.OUTLINE) },
                { MainButton(t(R.string.catering_balance), { go(Scr.S201) }, it, Sym.Payments) },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.plate_count_audit),
                served.toString(),
                t(R.string.reconcile_note, l.sumOf { it.promised }, more, rs(extra)),
                unit = t(R.string.served),
                tag = if (l.isEmpty()) null else t(if (open_) R.string.still_to_count else R.string.counted_),
                tagTone = if (open_) Tone.WARN else Tone.GOOD,
            )
        }
        if (l.isEmpty())
            block { Empty(Sym.Calculate, t(R.string.no_plates), t(R.string.no_plates_note), actionIcon = null) }
        else {
            rows(l, { it.line.id }) { x ->
                Line(
                    x.line.title,
                    t(R.string.plates_and_rate, x.promised, rs(x.rate)) +
                        if (x.more > 0) " + ${x.more} × " + rs(x.moreRate) else "",
                    value = rs(x.total),
                    tag = x.served?.let { t(R.string.served_n, it) } ?: t(R.string.count_plates),
                    tagTone = if (x.served == null) Tone.WARN else Tone.GOOD,
                    plainTag = true,
                    onClick = { open = x.line.id },
                )
            }
            block {
                Rows(
                    { Line(t(R.string.base_contract), value = rs(base)) },
                    { Line(t(R.string.extra_plates_n, more), value = rs(extra)) },
                    if (crew > 0 && pack != null) ({ Line(t(R.string.crew_packs_n, crew), value = rs(crewCost)) })
                    else null,
                    { Line(t(R.string.should_cost), value = rs(should)) },
                    { Line(t(R.string.billed_so_far), value = rs(billed)) },
                    { Line(t(R.string.paid), value = rs(paid), valueTone = Tone.GOOD) },
                    {
                        Line(
                            t(R.string.net_balance_payable),
                            value = rs((maxOf(should, billed) - paid).orZeroIfNegative()),
                            valueTone = Tone.BAD,
                        )
                    },
                )
            }
            if (billed.isPositive && !open_ && !diff.isZero)
                block {
                    Note(
                        t(
                            if (diff.isNegative) R.string.bill_is_lower else R.string.bill_is_higher,
                            rs(if (diff.isNegative) -diff else diff),
                        ),
                        Sym.Warning,
                        if (diff.isNegative) Tone.INFO else Tone.BAD,
                    )
                }
        }
    }
    open?.let { id -> PlateSheet(b, l.find { it.line.id == id }?.line, id, m) { open = null } }
}

@Composable
private fun Balance() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S201)
    val l = b.caterers().sortedByDescending { it.due.paise }
    val due = l.sumMoney { it.due }
    val paid = l.sumMoney { it.paid }
    Page(
        Scr.S201,
        bottom = {
            MainButton(
                t(R.string.record_payment),
                { go(Scr.S092, l.firstOrNull { it.due.isPositive }?.let { "v:${it.vendor.id}" }) },
                icon = Sym.Payments,
                enabled = l.any { it.due.isPositive },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.catering_balance_due),
                rs(due),
                t(R.string.balance_note, rs(paid)),
                tone = if (due.isPositive) Tone.PLAIN else Tone.GOOD,
            )
        }
        if (l.isEmpty())
            block {
                Empty(Sym.Payments, t(R.string.no_caterers), t(R.string.no_caterers_note), t(R.string.add_vendor)) {
                    go(Scr.S118)
                }
            }
        else
            rows(l, { it.vendor.id }) { x ->
                val next = b.dues.firstOrNull { it.vendor?.id == x.vendor.id }
                Line(
                    x.vendor.name,
                    listOfNotNull(
                            t(R.string.paid_amount, rs(x.paid)),
                            next?.on?.let { t(R.string.due_on, dayMonth(it)) },
                        )
                        .joinToString(" · "),
                    value = rs(x.due),
                    valueTone =
                        if (next?.isOverdue(b.today) == true) Tone.BAD
                        else if (x.due.isPositive) Tone.WARN else Tone.GOOD,
                    onClick = { go(Scr.S119, x.vendor.id) },
                )
            }
        block {
            Rows(
                { Line(t(R.string.cook_and_labour), arrow = true, onClick = { go(Scr.C03) }) },
                {
                    Line(
                        t(R.string.suppliers),
                        value = rs(b.suppliers.sumMoney { it.billDue }),
                        arrow = true,
                        onClick = { go(Scr.G12) },
                    )
                },
            )
        }
    }
}

private val ISLANDS =
    ListSpec(
        "islands",
        R.string.buffet_island,
        listOf(
            field(TITLE, R.string.what_is_served, true),
            field(DETAIL, R.string.place_and_width),
            field(EXTRA, R.string.queue_and_access),
            field(CEREMONY, R.string.ceremony),
        ),
        listOf(ListState("open", R.string.to_check, Tone.WARN), ListState("ok", R.string.approved, Tone.GOOD, true)),
    )

@Composable
private fun Buffet() =
    RegisterPage(
        Scr.S202,
        ISLANDS,
        t(R.string.buffet_throughput),
        t(R.string.islands_empty),
        Sym.Map,
        head = { l -> Head(l.size.toString(), t(R.string.islands), t(R.string.islands_note)) },
    )

private val WATER =
    ListSpec(
        "water",
        R.string.water_or_ice,
        listOf(
            field(TITLE, R.string.what_is_it, true),
            field(COUNT, R.string.quantity, true),
            field(MEASURE, R.string.unit),
            field(DETAIL, R.string.place),
            field(DATE, R.string.date),
            field(TIME, R.string.time),
            field(VENDOR, R.string.vendor),
        ),
        listOf(ListState("ordered", R.string.ordered, Tone.WARN), ListState("here", R.string.arrived, Tone.GOOD, true)),
    )

@Composable
private fun WaterAndIce() {
    val b = books()
    val n = b?.wedding?.guestsExpected
    RegisterPage(
        Scr.S203,
        WATER,
        t(R.string.potable_water_and_ice),
        t(R.string.water_empty),
        Sym.WaterDrop,
        head = { l ->
            Head(
                "${l.count { WATER.isDone(it) }}/${l.size}",
                t(R.string.arrived),
                if (n != null) t(R.string.water_need, n, Format.group(n * 15L / 10)) else t(R.string.water_note),
            )
        },
        value = { x -> "${x.count ?: 0} ${x.measure}".trim() },
        without = setOf(COUNT, MEASURE),
    )
}

@Composable
private fun ServiceIssues() {
    val b = books() ?: return Loading(Scr.S204)
    val ids = b.caterers().map { it.vendor.id }
    RegisterPage(
        Scr.S204,
        ISSUES,
        t(R.string.service_incident_log),
        t(R.string.service_issues_empty),
        Sym.ReportProblem,
        head = { l ->
            val c = l.sumMoney { it.amount ?: Money.ZERO }
            Head(
                l.count { ISSUES.isDone(it) }.toString() + "/" + l.size,
                t(R.string.resolved),
                if (c.isPositive) t(R.string.credits_of, rs(c)) else t(R.string.service_issues_note),
            )
        },
        mine = { it.templateKey == "catering" || it.vendorId in ids },
        preset = { it.copy(templateKey = "catering", vendorId = ids.singleOrNull(), date = b.today) },
        sort = compareBy({ ISSUES.isDone(it) }, { -it.createdAt }),
    )
}

@Composable
private fun Summary() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S205)
    val p = plans() ?: return Loading(Scr.S205)
    val k = kitchen()
    val line = b.categoryLine(b.cateringRoot())
    val total = line?.sum?.actual ?: Money.ZERO
    val zones = p.list(ZONES.name)
    val served = b.ceremonies.sumOf { it.guestsServed ?: 0 }
    val ids = b.caterers().map { it.vendor.id }
    val credits =
        p.list(ISSUES.name)
            .filter { it.templateKey == "catering" || it.vendorId in ids }
            .sumMoney { it.amount ?: Money.ZERO }
    val rescue = p.list(RESCUE.name)
    Page(Scr.S205, bottom = { MainButton(t(R.string.export), { go(Scr.S284, "catering") }, icon = Sym.Download) }) {
        block {
            Figure(
                t(R.string.final_catering_ledger),
                rs(total),
                t(
                    R.string.catering_summary_note,
                    served,
                    p.list(CREW.name).sumOf { it.count ?: 0 },
                    p.list(BOXES.name).sumOf { it.count ?: 0 },
                ),
                tag = line?.cap?.let { t(R.string.left_amount, rs(it - total)) },
                tagTone = if (line?.isOver == true) Tone.BAD else Tone.GOOD,
            )
        }
        block {
            Rows(
                *b.byChild(b.cateringRoot())
                    .toList()
                    .sortedByDescending { it.second.actual.paise }
                    .map { (c, s) ->
                        @Composable {
                            Line(
                                c.label(),
                                if (s.due.isPositive) t(R.string.due_amount, rs(s.due)) else null,
                                value = rs(s.actual),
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
                        t(R.string.dietary_zones_verified),
                        value = "${zones.count { ZONES.isDone(it) }} / ${zones.size}",
                        onClick = { go(Scr.S189) },
                    )
                },
                {
                    Line(
                        t(R.string.incident_credits_agreed),
                        value = rs(-credits),
                        valueTone = if (credits.isPositive) Tone.GOOD else Tone.PLAIN,
                        onClick = { go(Scr.S204) },
                    )
                },
                {
                    Line(
                        t(R.string.food_rescue),
                        tag = rescue.firstOrNull()?.let { x -> t(RESCUE.state(x)!!.label) } ?: t(R.string.not_planned),
                        tagTone = if (rescue.isEmpty()) Tone.SOFT else Tone.GOOD,
                        onClick = { go(Scr.S199) },
                    )
                },
                { Line(t(R.string.left_in_store), value = rs(k?.stockValue), onClick = { go(Scr.G26) }) },
                { Line(t(R.string.true_cost_per_guest), arrow = true, onClick = { go(Scr.C08) }) },
            )
        }
    }
}
