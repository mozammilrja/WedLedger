package com.wedledger.feature.events

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.Sum
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.time.temporal.ChronoUnit

fun Screens.events() {
    screen(Scr.S041) { EventsHome() }
    screen(Scr.S042) { CeremonyList() }
    screen(Scr.S043) { a -> CeremonyForm(Scr.S043, a) }
    screen(Scr.S045) { a -> CeremonyForm(Scr.S045, a) }
    screen(Scr.S044) { WithCeremony(Scr.S044, it) { b, c -> Detail(b, c) } }
    screen(Scr.S046) { WithCeremony(Scr.S046, it) { b, c -> RunSheet(b, c) } }
    screen(Scr.S047) { WithCeremony(Scr.S047, it) { b, c -> BudgetSplit(b, c) } }
    screen(Scr.S048) { WithCeremony(Scr.S048, it) { b, c -> Bills(b, c) } }
    screen(Scr.S049) { WithCeremony(Scr.S049, it) { b, c -> Checklist(b, c) } }
    screen(Scr.S050) { WithCeremony(Scr.S050, it) { b, c -> Vendors(b, c) } }
    screen(Scr.S051) { WithCeremony(Scr.S051, it) { b, c -> Guests(b, c) } }
    screen(Scr.S052) { WithCeremony(Scr.S052, it) { b, c -> Tasks(b, c) } }
    screen(Scr.S053) { WithCeremony(Scr.S053, it) { b, c -> Venue(b, c) } }
    screen(Scr.S054) { WithCeremony(Scr.S054, it) { b, c -> Materials(b, c) } }
    screen(Scr.S055) { WithCeremony(Scr.S055, it) { b, c -> Papers(b, c) } }
    screen(Scr.S056) { WithCeremony(Scr.S056, it) { b, c -> Gallery(b, c) } }
    screen(Scr.S057) { WithCeremony(Scr.S057, it) { b, c -> PaymentStatus(b, c) } }
    screen(Scr.S058) { WithCeremony(Scr.S058, it) { b, c -> Complete(b, c) } }
    screen(Scr.S060) { WithCeremony(Scr.S060, it) { b, c -> Report(b, c) } }
    screen(Scr.TIMELINE) { MasterTimeline() }
}

/** The ceremony a screen is about. Opened without one, for example from a search, it takes the next ceremony. */
@Composable
private fun WithCeremony(scr: Scr, id: String?, content: @Composable (Books, Ceremony) -> Unit) {
    val b = books() ?: return Loading(scr)
    val go = LocalGo.current
    val c =
        b.ceremony(id)
            ?: b.ceremonies.firstOrNull {
                it.status == CeremonyStatus.PLANNED && (it.date == null || it.date!! >= b.today)
            }
            ?: b.ceremonies.lastOrNull()
    if (c == null)
        Page(scr) {
            block {
                Empty(
                    Sym.Event,
                    t(R.string.no_ceremonies_yet),
                    t(R.string.no_ceremonies_note),
                    t(R.string.add_ceremony),
                ) {
                    go(Scr.S043)
                }
            }
        }
    else content(b, c)
}

@Composable
private fun EventsHome() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S041)
    val p = plans()
    val next =
        b.ceremonies.firstOrNull { it.date != null && it.date!! >= b.today && it.status == CeremonyStatus.PLANNED }
    val tasks = p?.top.orEmpty().filter { it.ceremonyId != null }
    Page(Scr.S041, back = null, brand = true) {
        block {
            Heading(
                t(R.string.ceremonies_n, b.ceremonies.count { it.status != CeremonyStatus.CANCELLED }),
                t(R.string.events_and_ceremonies),
            ) {
                SmallButton(t(R.string.add), { go(Scr.S043) }, kind = Kind.PRIMARY, icon = Sym.Add)
            }
        }
        if (b.ceremonies.isEmpty())
            block {
                Empty(
                    Sym.Celebration,
                    t(R.string.no_ceremonies_yet),
                    t(R.string.no_ceremonies_note),
                    t(R.string.choose_wedding_traditions),
                    Sym.Tune,
                ) {
                    go(Scr.S341)
                }
            }
        else {
            block {
                Panel {
                    Stats(
                        Triple(
                            t(R.string.next_up),
                            next?.date?.let { t(R.string.days_n, ChronoUnit.DAYS.between(b.today, it)) } ?: "—",
                            Tone.PLAIN,
                        ),
                        Triple(
                            t(R.string.allocated),
                            rs(b.ceremonies.sumMoney { it.budget ?: Money.ZERO }),
                            Tone.PLAIN,
                        ),
                        Triple(t(R.string.tasks_done), "${tasks.count { it.doneAt != null }}/${tasks.size}", Tone.GOOD),
                        rule = false,
                    )
                }
            }
            block(gap = 8) {
                SectionTitle(t(R.string.upcoming_sequence), t(R.string.all_n, b.ceremonies.size), { go(Scr.S042) })
            }
            rows(
                b.ceremonies.filter { it.status == CeremonyStatus.PLANNED }.ifEmpty { b.ceremonies }.take(8),
                { it.id },
            ) { c ->
                Line(c.label(), facts(c, budget = true), arrow = true, onClick = { go(Scr.S044, c.id) })
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.shared_timeline),
                            t(R.string.shared_timeline_note),
                            icon = Sym.CalendarMonth,
                            plainSub = true,
                            arrow = true,
                            onClick = { go(Scr.TIMELINE) },
                        )
                    },
                    {
                        Line(
                            t(R.string.ceremony_templates),
                            t(R.string.templates_note),
                            icon = Sym.Tune,
                            plainSub = true,
                            arrow = true,
                            onClick = { go(Scr.S059) },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun facts(c: Ceremony, budget: Boolean = false, guests: Boolean = false) =
    listOfNotNull(
            c.date?.let { dayMonth(it) } ?: t(R.string.date_open),
            c.startTime?.takeIf { !guests }?.let { clock(it) },
            c.guestsExpected?.takeIf { guests }?.let { t(R.string.guests_n, it) },
            c.budget?.takeIf { budget || guests }?.let { rs(it) },
        )
        .joinToString(" · ")

@Composable
private fun CeremonyList() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S042)
    val all = b.ceremonies
    fun move(i: Int, d: Int) {
        val l = all.map { it.id }.toMutableList()
        val x = l.removeAt(i)
        l.add(i + d, x)
        m.send { w, op -> m.registry.orderCeremonies(w, op, l) }
    }
    Page(Scr.S042) {
        block {
            Heading(t(R.string.all_ceremonies), t(R.string.dynamic_sequence)) {
                SmallButton(t(R.string.templates), { go(Scr.S059) })
            }
        }
        block { ClosedNote() }
        cards(all, { it.id }) { c ->
            val i = all.indexOf(c)
            val free = c.date == null
            Panel(onClick = { go(Scr.S044, c.id) }) {
                Beside {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Txt("${i + 1}. ${c.label()}", Wl.type.labelL)
                        Small(facts(c, guests = true))
                    }
                    State(b, c)
                    // Ceremonies with a date are ordered by it; only those without one can be moved by hand.
                    if (free)
                        Column {
                            RoundButton(
                                Sym.KeyboardArrowUp,
                                t(R.string.move_up),
                                { if (i > 0) move(i, -1) },
                                edge = false,
                            )
                            RoundButton(
                                Sym.KeyboardArrowDown,
                                t(R.string.move_down),
                                { if (i < all.lastIndex) move(i, 1) },
                                edge = false,
                            )
                        }
                }
            }
        }
        block { MainButton(t(R.string.add_ceremony), { go(Scr.S043) }, icon = Sym.Add) }
    }
}

@Composable
private fun State(b: Books, c: Ceremony) =
    when {
        c.status == CeremonyStatus.DONE -> Tag(t(R.string.done), Tone.GOOD)
        c.status == CeremonyStatus.CANCELLED -> Tag(t(R.string.cancelled))
        c.date == null || c.venue.isBlank() -> Tag(t(R.string.draft))
        b.expenses.any { it.ceremonyId == c.id && b.due(it).isPositive } -> Tag(t(R.string.dues), Tone.WARN)
        else -> Tag(t(R.string.fixed), Tone.GOOD)
    }

@Composable
private fun CeremonyForm(scr: Scr, id: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(scr)
    val old = b.ceremony(id)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm(id) {
            mapOf(
                "id" to (old?.id ?: newId()),
                "name" to (old?.name ?: ""),
                "nameHi" to (old?.nameHi ?: ""),
                "date" to ((old?.date ?: b.wedding.startDate.takeIf { old == null })?.toString() ?: ""),
                "start" to (old?.startTime?.toString() ?: ""),
                "end" to (old?.endTime?.toString() ?: ""),
                "venue" to (old?.venue ?: b.wedding.venue),
                "address" to (old?.address ?: ""),
                "guests" to (old?.guestsExpected?.toString() ?: ""),
                "capacity" to (old?.capacity?.toString() ?: ""),
                "budget" to Form.text(old?.budget),
                "side" to (old?.side ?: b.wedding.mode.defaultSide).name,
                "note" to (old?.note ?: ""),
            )
        }
    val remove =
        rememberAsk(t(R.string.remove_ceremony), t(R.string.remove_ceremony_note), t(R.string.delete), true) {
            m.send(onDone = { go.tab(Tab.EVENTS) }) { w, op -> m.registry.removeCeremony(w, op, old!!.id) }
        }
    Page(
        scr,
        state = null,
        bottom = {
            MainButton(
                t(if (old == null) R.string.create_ceremony else R.string.update_ceremony),
                {
                    if (f["budget"].isNotBlank() && f.money("budget") == null)
                        f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "budget"))
                    else
                        m.send(
                            f,
                            { x ->
                                shell.say(saved)
                                if (old == null) go.instead(Scr.S044, x) else go.back()
                            },
                        ) { w, op ->
                            m.registry.saveCeremony(
                                w,
                                op,
                                (old ?: Ceremony(f["id"], w, b.wedding.mode.defaultSide, "")).copy(
                                    name = f["name"],
                                    nameHi = f["nameHi"].trim(),
                                    date = f.date("date"),
                                    startTime = f.time("start"),
                                    endTime = f.time("end"),
                                    venue = f["venue"].trim(),
                                    address = f["address"].trim(),
                                    guestsExpected = f.int("guests"),
                                    capacity = f.int("capacity"),
                                    budget = f.or("budget")?.let { f.money("budget") },
                                    side = f.enum("side", b.wedding.mode.defaultSide),
                                    note = f["note"].trim(),
                                ),
                            )
                        }
                },
                busy = m.busy,
            )
        },
    ) {
        block {
            Heading(
                t(if (old == null) R.string.add_ceremony else R.string.edit_ceremony),
                t(if (old == null) R.string.custom_ceremony else R.string.modify_ceremony),
            )
        }
        block { ClosedNote() }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                f.Text("name", t(R.string.ceremony_name), hint = t(R.string.ceremony_name_hint))
                f.Text("nameHi", t(R.string.name_in_hindi), hint = t(R.string.optional))
                f.Date("date", t(R.string.date), optional = true)
                Beside(align = Alignment.Top) {
                    f.Time("start", t(R.string.start_time), Modifier.weight(1f))
                    f.Time("end", t(R.string.end_time), Modifier.weight(1f))
                }
                f.Text("venue", t(R.string.venue))
                f.Text("address", t(R.string.address), hint = t(R.string.optional))
                Beside(align = Alignment.Top) {
                    f.NumberBox("guests", t(R.string.expected_guests), Modifier.weight(1f), "—")
                    f.NumberBox("capacity", t(R.string.capacity), Modifier.weight(1f), "—")
                }
                f.MoneyBox("budget", t(R.string.allocated_budget_inr), hint = t(R.string.not_set))
                if (b.wedding.mode == Mode.BOTH)
                    f.Pick(
                        "side",
                        t(R.string.family_side),
                        listOf(Side.SHARED, Side.GROOM, Side.BRIDE).map { Option(it.name, it.label()) },
                    )
                f.Text("note", t(R.string.note), lines = 2, last = true)
                f.OtherIssues(
                    "name",
                    "nameHi",
                    "date",
                    "start",
                    "end",
                    "venue",
                    "address",
                    "guests",
                    "capacity",
                    "budget",
                    "side",
                    "note",
                )
            }
        }
        if (old != null) {
            block { m.Refusal() }
            block { LinkText(t(R.string.remove_ceremony), remove) }
        }
    }
}

@Composable
private fun Detail(b: Books, c: Ceremony) {
    val go = LocalGo.current
    val s = b.ceremonyLine(c.id)?.sum ?: Sum()
    val g = guests()
    val p = plans()
    val n = g?.byCeremony?.find { it.ceremony.id == c.id }
    val vendors = vendorsOf(b, c).size
    val papers = papers()
    Page(Scr.S044) {
        block {
            Panel {
                Beside(gap = 0.dp) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                        Caps(
                            listOfNotNull(
                                    c.date?.let { day(it) } ?: t(R.string.date_open),
                                    c.startTime?.let { clock(it) },
                                )
                                .joinToString(" · ")
                        )
                        Txt(c.label(), Wl.type.displayM)
                        if (c.venue.isNotBlank()) Txt(c.venue, Wl.type.body, Wl.color.soft)
                    }
                    SmallButton(t(R.string.edit), { go(Scr.S045, c.id) })
                }
                Stats(
                    Triple(t(R.string.budget), rs(c.budget), Tone.PLAIN),
                    Triple(
                        t(R.string.spent),
                        rs(s.actual),
                        if (c.budget != null && s.actual > c.budget!!) Tone.BAD else Tone.PLAIN,
                    ),
                    Triple(
                        t(R.string.guests),
                        (n?.invited?.takeIf { it > 0 } ?: c.guestsExpected)?.toString() ?: "—",
                        Tone.PLAIN,
                    ),
                )
            }
        }
        block {
            val tiles =
                listOf(
                    Triple(Sym.Schedule, t(R.string.run_sheet), Scr.S046),
                    Triple(Sym.PieChart, t(R.string.budget_split), Scr.S047),
                    Triple(Sym.Storefront, t(R.string.vendors_count, vendors), Scr.S050),
                    Triple(Sym.Group, t(R.string.guests_count, n?.invited ?: 0), Scr.S051),
                    Triple(Sym.Checklist, t(R.string.checklist), Scr.S049),
                    Triple(
                        Sym.FactCheck,
                        t(R.string.tasks_count, p?.top?.count { it.ceremonyId == c.id } ?: 0),
                        Scr.S052,
                    ),
                    Triple(Sym.LocationOn, t(R.string.venue), Scr.S053),
                    Triple(Sym.Inventory2, t(R.string.materials), Scr.S054),
                    Triple(
                        Sym.Description,
                        t(
                            R.string.documents_count,
                            papers?.of("ceremony", c.id)?.count { it.kind != DocKind.PHOTO } ?: 0,
                        ),
                        Scr.S055,
                    ),
                    Triple(Sym.PhotoLibrary, t(R.string.gallery), Scr.S056),
                    Triple(Sym.ReceiptLong, t(R.string.expenses), Scr.S048),
                    Triple(Sym.Payments, t(R.string.payments), Scr.S057),
                )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tiles.chunked(2).forEach { r ->
                    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                        r.forEach { (icon, name, to) ->
                            Panel(
                                Modifier.weight(1f).fillMaxHeight(),
                                { go(to, c.id) },
                                padding = PaddingValues(12.dp),
                            ) {
                                Icon(icon, 18.dp, Wl.color.primary)
                                Txt(name, Wl.type.label)
                            }
                        }
                    }
                }
            }
        }
        block {
            if (c.status == CeremonyStatus.PLANNED)
                MainButton(
                    t(R.string.mark_ceremony_complete),
                    { go(Scr.S058, c.id) },
                    icon = Sym.TaskAlt,
                    kind = Kind.OUTLINE,
                )
            else
                MainButton(
                    t(R.string.ceremony_financial_report),
                    { go(Scr.S060, c.id) },
                    icon = Sym.Summarize,
                    kind = Kind.OUTLINE,
                )
        }
    }
}

@Composable
private fun RunSheet(b: Books, c: Ceremony) {
    val m = model()
    val p = plans() ?: return Loading(Scr.S046)
    val edit = rememberRegister(RUN, m) { it.copy(ceremonyId = c.id, date = c.date) }
    val l =
        p.list(RUN.name)
            .filter { it.ceremonyId == c.id }
            .sortedWith(
                compareBy(
                    {
                        it.time?.let { x -> if (x.hour < 4) x.toSecondOfDay() + 86_400 else x.toSecondOfDay() }
                            ?: Int.MAX_VALUE
                    },
                    { it.position },
                )
            )
    Page(Scr.S046, bottom = { MainButton(t(R.string.cue), edit::add, icon = Sym.Add) }) {
        block { Heading(t(R.string.ceremony_schedule), t(R.string.run_sheet_of, c.label() + " · " + dayMonth(c.date))) }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Schedule,
                    t(R.string.no_cues_yet),
                    t(R.string.no_cues_note),
                    t(R.string.cue),
                    onAction = edit::add,
                )
            }
        else
            rows(l, { it.id }) { x ->
                val s = RUN.state(x)!!
                Line(
                    x.title,
                    listOf(x.person, x.detail).filter { it.isNotBlank() }.joinToString(" · "),
                    plainSub = true,
                    tag = if (s.key == "planned") null else t(s.label),
                    tagTone = s.tone,
                    onClick = { edit.open(x) },
                    leading = {
                        Small(
                            clock(x.time),
                            if (x == l.first { !RUN.isDone(it) || it == l.last() }) Wl.color.primary else Wl.color.soft,
                            Modifier.width(72.dp),
                        )
                    },
                )
            }
    }
}

@Composable
private fun BudgetSplit(b: Books, c: Ceremony) {
    val go = LocalGo.current
    val s = b.ceremonyLine(c.id)?.sum ?: Sum()
    val by =
        b.expenses
            .filter { it.ceremonyId == c.id }
            .groupBy { b.category(it.categoryId) }
            .mapValues { (_, l) -> l.sumMoney(b::net) }
            .toList()
            .sortedByDescending { it.second }
    val used = c.budget?.let(s.actual::basisPointsOf)
    Page(Scr.S047, bottom = { MainButton(t(R.string.add_expense), { go(Scr.S081, "y:${c.id}") }, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.budget_named, c.label()),
                rs(s.actual),
                unit = c.budget?.let { t(R.string.of_amount, rs(it)) },
                tone = if ((used ?: 0) > 10_000) Tone.BAD else Tone.PLAIN,
            ) {
                Meter((used ?: 0) / 10_000f to Tone.BAD)
                if (c.budget == null) LinkText(t(R.string.set_a_budget), { go(Scr.S045, c.id) })
            }
        }
        if (by.isEmpty()) block { Note(t(R.string.no_expenses_for_ceremony)) }
        else rows(by, { it.first?.id ?: "-" }) { (k, v) -> Line(k.label(), value = rs(v)) }
    }
}

@Composable
private fun Bills(b: Books, c: Ceremony) {
    val go = LocalGo.current
    val l = b.expenses.filter { it.ceremonyId == c.id }
    Page(Scr.S048, bottom = { MainButton(t(R.string.add_expense), { go(Scr.S081, "y:${c.id}") }, icon = Sym.Add) }) {
        block {
            Heading(
                t(R.string.ceremony_expenses),
                c.label(),
                if (l.isEmpty()) null else t(R.string.total_amount, rs(l.sumMoney(b::net))),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.ReceiptLong,
                    t(R.string.no_expenses_yet),
                    t(R.string.no_expenses_for_ceremony),
                    actionIcon = null,
                )
            }
        else
            rows(l, { it.id }) { e ->
                val due = b.due(e)
                val how = b.paymentsFor(e).firstOrNull()?.first?.method
                Line(
                    e.title,
                    listOfNotNull(
                            dayMonth(e.date),
                            how?.label(),
                            if (due.isPositive) t(R.string.due_amount, rs(due)) else t(R.string.paid),
                        )
                        .joinToString(" · "),
                    value = rs(b.net(e)),
                    valueTone = if (due.isPositive) Tone.BAD else Tone.PLAIN,
                    onClick = { go(Scr.S082, e.id) },
                )
            }
    }
}

@Composable
private fun Checklist(b: Books, c: Ceremony) {
    val m = model()
    val p = plans() ?: return Loading(Scr.S049)
    val edit = rememberRegister(CHECK, m) { it.copy(ceremonyId = c.id) }
    val l = p.list(CHECK.name).filter { it.ceremonyId == c.id }.sortedBy { it.done }
    Page(Scr.S049, bottom = { MainButton(t(R.string.checklist_item), edit::add, icon = Sym.Add) }) {
        block {
            Heading(
                t(R.string.ceremony_checklist),
                c.label(),
                if (l.isEmpty()) null else t(R.string.done_of, l.count { it.done }, l.size),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Checklist,
                    t(R.string.checklist_empty),
                    t(R.string.checklist_empty_note),
                    t(R.string.checklist_item),
                    onAction = edit::add,
                )
            }
        else rows(l, { it.id }) { x -> RegisterRow(CHECK, x, m) { edit.open(x) } }
    }
}

private fun vendorsOf(b: Books, c: Ceremony) =
    b.vendors.filter { v ->
        !v.archived &&
            (b.contracts.any { it.vendorId == v.id && it.ceremonyId == c.id } ||
                b.expenses.any { it.vendorId == v.id && it.ceremonyId == c.id } ||
                b.milestones.any { it.vendorId == v.id && it.ceremonyId == c.id })
    }

@Composable
private fun Vendors(b: Books, c: Ceremony) {
    val go = LocalGo.current
    val l = vendorsOf(b, c)
    Page(
        Scr.S050,
        bottom = {
            MainButton(t(R.string.vendor_directory), { go(Scr.S117) }, icon = Sym.Storefront, kind = Kind.OUTLINE)
        },
    ) {
        block { Heading(t(R.string.ceremony_vendors), c.label()) }
        if (l.isEmpty())
            block {
                Empty(Sym.Storefront, t(R.string.no_vendors_here), t(R.string.no_vendors_here_note), actionIcon = null)
            }
        else
            rows(l, { it.id }) { v ->
                val x = b.vendorLine(v.id)!!
                Line(
                    v.name,
                    listOf(v.trade, rs(x.value)).filter { it.isNotBlank() }.joinToString(" · "),
                    plainSub = true,
                    tag =
                        t(
                            if (x.due.isPositive) R.string.due
                            else if (x.paid.isPositive) R.string.paid else R.string.booked
                        ),
                    tagTone = if (x.due.isPositive) Tone.WARN else Tone.GOOD,
                    onClick = { go(Scr.S119, v.id) },
                )
            }
    }
}

@Composable
private fun Guests(b: Books, c: Ceremony) {
    val go = LocalGo.current
    val g = guests() ?: return Loading(Scr.S051)
    val n = g.byCeremony.find { it.ceremony.id == c.id }
    val inv = g.invites.filter { it.ceremonyId == c.id }
    val jain =
        inv.filter { it.rsvp == Rsvp.YES }
            .sumOf { i -> g.household(i.householdId)?.let { h -> g.people(h).count { it.diet == Diet.JAIN } } ?: 0 }
    Page(
        Scr.S051,
        bottom = { MainButton(t(R.string.add_guest_or_household), { go(Scr.S143, c.id) }, icon = Sym.PersonAdd) },
    ) {
        block { Heading(t(R.string.ceremony_guests), c.label()) }
        block {
            Panel {
                Stats(
                    Triple(t(R.string.invited), (n?.invited ?: 0).toString(), Tone.PLAIN),
                    Triple(t(R.string.confirmed), (n?.attending ?: 0).toString(), Tone.GOOD),
                    Triple(t(R.string.jain_meals), jain.toString(), Tone.PLAIN),
                    rule = false,
                )
            }
        }
        val sides = inv.groupBy { g.household(it.householdId)?.side }.toList().filter { it.first != null }
        if (sides.isEmpty())
            block { Empty(Sym.Group, t(R.string.nobody_invited), t(R.string.nobody_invited_note), actionIcon = null) }
        else
            rows(sides, { it.first!!.name }) { (s, l) ->
                val all = l.sumOf { it.seats }
                val yes = l.filter { it.rsvp == Rsvp.YES }.sumOf { it.attending ?: it.seats }
                Line(
                    s!!.label(),
                    t(R.string.invited_confirmed, all, yes),
                    plainSub = true,
                    value = "${yes * 100 / all.coerceAtLeast(1)}%",
                    onClick = { go(Scr.S142, "s:${s.name}") },
                )
            }
        if (c.capacity != null)
            block {
                val over = (n?.invited ?: 0) - c.capacity!!
                Note(
                    if (over > 0) t(R.string.over_capacity, over, c.capacity!!)
                    else t(R.string.within_capacity, c.capacity!!),
                    if (over > 0) Sym.Warning else Sym.CheckCircle,
                    if (over > 0) Tone.WARN else Tone.GOOD,
                )
            }
    }
}

@Composable
private fun Tasks(b: Books, c: Ceremony) {
    val go = LocalGo.current
    val p = plans() ?: return Loading(Scr.S052)
    val l = p.top.filter { it.ceremonyId == c.id }
    Page(Scr.S052, bottom = { MainButton(t(R.string.add_task), { go(Scr.S258, "y:${c.id}") }, icon = Sym.Add) }) {
        block { Heading(t(R.string.ceremony_tasks), t(R.string.team_assignments)) }
        if (l.isEmpty())
            block { Empty(Sym.FactCheck, t(R.string.no_tasks_yet), t(R.string.no_tasks_note), actionIcon = null) }
        else
            rows(l, { it.id }) { x ->
                val late = x.doneAt == null && x.dueOn != null && x.dueOn!! < p.today
                Line(
                    x.title,
                    listOfNotNull(
                            b.member(x.memberId)?.name,
                            if (x.doneAt != null) t(R.string.done)
                            else x.dueOn?.let { t(R.string.due_on, dayMonth(it)) },
                        )
                        .joinToString(" · "),
                    tag = t(if (x.doneAt != null) R.string.done else if (late) R.string.overdue else R.string.open_),
                    tagTone = if (x.doneAt != null) Tone.GOOD else if (late) Tone.BAD else Tone.WARN,
                    onClick = { go(Scr.S259, x.id) },
                )
            }
    }
}

@Composable
private fun Venue(b: Books, c: Ceremony) {
    val go = LocalGo.current
    val call = LocalActions.current
    val v = vendorsOf(b, c).find { it.trade.contains("venue", true) || it.trade.contains("वेन्यू") }
    Page(
        Scr.S053,
        bottom = {
            MainButton(t(R.string.edit_ceremony), { go(Scr.S045, c.id) }, icon = Sym.Edit, kind = Kind.OUTLINE)
        },
    ) {
        block {
            Panel {
                Caps(t(R.string.venue_assignment))
                Txt(c.venue.ifBlank { t(R.string.venue_open) }, Wl.type.displayM)
                if (c.address.isNotBlank()) Txt(c.address, Wl.type.body, Wl.color.soft)
            }
        }
        block {
            Rows(
                { Fact(t(R.string.capacity), c.capacity?.let { t(R.string.seats_n, it) }) },
                {
                    Fact(
                        t(R.string.access_window),
                        if (c.startTime == null) null
                        else clock(c.startTime) + (c.endTime?.let { " – " + clock(it) } ?: ""),
                    )
                },
                { Fact(t(R.string.site_manager), v?.contact) },
                if (v != null && v.phone.isNotBlank())
                    ({ Line(v.phone, v.name, icon = Sym.Call, plainSub = true, onClick = { call.dial(v.phone) }) })
                else null,
            )
        }
        if (c.address.isNotBlank())
            block {
                MainButton(t(R.string.show_on_map), { call.map(c.address) }, icon = Sym.OpenInNew, kind = Kind.QUIET)
            }
    }
}

val MATERIAL =
    ListSpec(
        "materials",
        R.string.material,
        listOf(
            field(Field.What.TITLE, R.string.material, true),
            field(Field.What.MEASURE, R.string.quantity),
            field(Field.What.AMOUNT, R.string.cost),
            field(Field.What.PERSON, R.string.responsible),
            field(Field.What.CEREMONY, R.string.ceremony),
            field(Field.What.VENDOR, R.string.vendor),
        ),
        listOf(
            ListState("needed", R.string.needed, Tone.SOFT),
            ListState("ordered", R.string.ordered, Tone.SOFT),
            ListState("packing", R.string.packing, Tone.WARN),
            ListState("ready", R.string.ready, Tone.GOOD, true),
        ),
        category = "ceremony",
    )

@Composable
private fun Materials(b: Books, c: Ceremony) {
    val m = model()
    val p = plans() ?: return Loading(Scr.S054)
    val edit = rememberRegister(MATERIAL, m) { it.copy(ceremonyId = c.id) }
    val l = p.list(MATERIAL.name).filter { it.ceremonyId == c.id }
    Page(Scr.S054, bottom = { MainButton(t(R.string.material), edit::add, icon = Sym.Add) }) {
        block {
            Heading(
                t(R.string.ceremony_materials),
                t(R.string.ritual_and_event_supplies),
                if (l.isEmpty()) null else t(R.string.ready_of, l.count { MATERIAL.isDone(it) }, l.size),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Inventory2,
                    t(R.string.no_materials_yet),
                    t(R.string.no_materials_note),
                    t(R.string.material),
                    onAction = edit::add,
                )
            }
        else
            rows(l, { it.id }) { x ->
                val s = MATERIAL.state(x)!!
                Line(
                    x.title,
                    listOfNotNull(x.measure.ifBlank { null }, x.amount?.let { rs(it) }).joinToString(" · "),
                    tag = t(s.label),
                    tagTone = s.tone,
                    onClick = { edit.open(x) },
                )
            }
    }
}

@Composable
private fun Papers(b: Books, c: Ceremony) {
    val go = LocalGo.current
    val a = LocalActions.current
    val l = papers()?.of("ceremony", c.id).orEmpty().filter { it.kind != DocKind.PHOTO }
    val add = a.pickDocument("ceremony", c.id, DocKind.OTHER)
    Page(Scr.S055, bottom = { MainButton(t(R.string.add_document), add, icon = Sym.UploadFile) }) {
        block { Heading(t(R.string.ceremony_documents), t(R.string.permits_and_contracts)) }
        if (l.isEmpty())
            block {
                Empty(Sym.Description, t(R.string.no_documents_yet), t(R.string.no_documents_note), actionIcon = null)
            }
        else rows(l, { it.id }) { d -> DocumentLine(d) { go(Scr.S279, d.id) } }
    }
}

@Composable
private fun Gallery(b: Books, c: Ceremony) {
    val a = LocalActions.current
    val go = LocalGo.current
    val l = papers()?.of("ceremony", c.id).orEmpty().filter { it.kind == DocKind.PHOTO }
    val add = a.pickPhotos("ceremony", c.id)
    val groups = l.groupBy { it.folder }
    Page(Scr.S056) {
        block {
            Heading(
                t(R.string.ceremony_gallery),
                t(R.string.visual_references),
                if (l.isEmpty()) null else t(R.string.photos_n, l.size),
            )
        }
        val tiles = ArrayList<@Composable (Modifier) -> Unit>()
        for ((name, x) in groups) tiles.add { mod ->
            Panel(mod, { go(Scr.S279, "f:ceremony:${c.id}") }, padding = PaddingValues(8.dp)) {
                a.Thumbnail(x.first(), Modifier.fillMaxWidth().aspectRatio(1.2f))
                Txt(name.ifBlank { t(R.string.photos) }, Wl.type.label)
                Small(t(R.string.files_n, x.size))
            }
        }
        tiles.add { mod ->
            Box(mod, Alignment.Center) {
                DashedAction(t(R.string.add_media), add, Modifier.fillMaxHeight(), Sym.PhotoLibrary)
            }
        }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tiles.chunked(2).forEach { r ->
                    Row(Modifier.height(IntrinsicSize.Min).heightIn(min = 120.dp), Arrangement.spacedBy(8.dp)) {
                        r.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
                        if (r.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentStatus(b: Books, c: Ceremony) {
    val go = LocalGo.current
    val e = b.expenses.filter { it.ceremonyId == c.id }
    val s = b.ceremonyLine(c.id)?.sum ?: Sum()
    val how =
        e.flatMap(b::paymentsFor)
            .groupBy { it.first.method }
            .mapValues { (_, l) -> l.sumMoney { it.second } }
            .toList()
            .sortedByDescending { it.second }
    Page(Scr.S057) {
        block { Figure(t(R.string.payment_status), rs(s.paid), t(R.string.paid_of_due, rs(s.actual), rs(s.due))) }
        block {
            Rows(
                *(how.map { (m, v) -> @Composable { Line(m.label(), value = rs(v)) } } +
                        @Composable {
                            Line(
                                t(R.string.still_due),
                                value = rs(s.due),
                                valueTone = if (s.due.isPositive) Tone.BAD else Tone.GOOD,
                            )
                        })
                    .toTypedArray()
            )
        }
        val open = e.filter { b.due(it).isPositive }
        if (open.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.open_bills)) }
            rows(open, { it.id }) { x ->
                Line(
                    x.title,
                    dayMonth(x.dueOn ?: x.date),
                    value = rs(b.due(x)),
                    valueTone = Tone.BAD,
                    onClick = { go(Scr.S092, "e:${x.id}") },
                )
            }
        }
    }
}

@Composable
private fun Complete(b: Books, c: Ceremony) {
    val go = LocalGo.current
    val m = model()
    val v = vendorsOf(b, c)
    val paid = v.count { !b.vendorLine(it.id)!!.due.isPositive }
    val p = plans()
    val list = p?.list(CHECK.name).orEmpty().filter { it.ceremonyId == c.id }
    val open = b.expenses.filter { it.ceremonyId == c.id && b.due(it).isPositive }
    val f = rememberForm(c.id) { mapOf("served" to (c.guestsServed?.toString() ?: "")) }
    Page(
        Scr.S058,
        state = null,
        bottom = {
            MainButton(
                t(R.string.confirm_and_generate_report),
                {
                    m.send(f, { go.instead(Scr.S060, c.id) }) { w, op ->
                        m.registry.saveCeremony(
                            w,
                            op,
                            c.copy(status = CeremonyStatus.DONE, guestsServed = f.int("served")),
                        )
                    }
                },
                busy = m.busy,
            )
        },
    ) {
        block {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(64.dp).let { it }, Alignment.Center) { Icon(Sym.TaskAlt, 48.dp, Wl.color.good) }
                Heading(t(R.string.mark_ceremony_complete), t(R.string.wrap_up_sign_off), t(R.string.complete_note))
            }
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.vendor_dues_settled),
                        value = "$paid / ${v.size}",
                        valueTone = if (paid == v.size) Tone.GOOD else Tone.WARN,
                    )
                },
                {
                    Line(
                        t(R.string.checklist_completed),
                        value = if (list.isEmpty()) "—" else "${list.count { it.done } * 100 / list.size}%",
                        valueTone = if (list.all { it.done }) Tone.GOOD else Tone.WARN,
                    )
                },
            )
        }
        block { f.NumberBox("served", t(R.string.guests_really_served), hint = "—", last = true) }
        if (open.isNotEmpty())
            block { Note(t(R.string.open_bills_stay, open.size, rs(open.sumMoney(b::due))), Sym.Info, Tone.WARN) }
        block { f.OtherIssues("served") }
    }
}

@Composable
private fun Report(b: Books, c: Ceremony) {
    val s = b.ceremonyLine(c.id)?.sum ?: Sum()
    val diff = c.budget?.let { s.actual - it }
    val people = c.guestsServed ?: c.guestsExpected
    val e = b.expenses.filter { it.ceremonyId == c.id }
    val go = LocalGo.current
    Page(
        Scr.S060,
        bottom = {
            MainButton(t(R.string.export_report), { go(Scr.S274, c.id) }, icon = Sym.Share, kind = Kind.OUTLINE)
        },
    ) {
        block {
            Figure(
                t(R.string.ceremony_audit),
                if (diff == null) rs(s.actual) else rs(diff, plus = true),
                listOfNotNull(
                        c.budget?.let { t(R.string.planned_amount, rs(it)) },
                        t(R.string.actual_amount, rs(s.actual)),
                        people?.let { n -> s.actual.per(n.toLong())?.let { t(R.string.per_guest_amount, about(it)) } },
                    )
                    .joinToString(" · "),
                tag =
                    if (diff == null) null else t(if (diff.isPositive) R.string.over_budget else R.string.under_budget),
                tagTone = if (diff?.isPositive == true) Tone.BAD else Tone.GOOD,
                tone = if (diff == null) Tone.PLAIN else if (diff.isPositive) Tone.BAD else Tone.GOOD,
            )
        }
        val sides = e.groupBy { it.side }.toList()
        block {
            Rows(
                *(sides.map { (x, l) -> @Composable { Line(x.label(), value = rs(l.sumMoney(b::net))) } } +
                        @Composable { Line(t(R.string.paid), value = rs(s.paid)) } +
                        @Composable {
                            Line(
                                t(R.string.still_due),
                                value = rs(s.due),
                                valueTone = if (s.due.isPositive) Tone.BAD else Tone.GOOD,
                            )
                        } +
                        @Composable {
                            Line(
                                t(R.string.bills_with_document),
                                value = "${e.count { it.documentId != null }} / ${e.size}",
                            )
                        })
                    .toTypedArray()
            )
        }
    }
}

/**
 * SUP-T01: all cues of all ceremonies on one line of time. Two things at once for the same person or in the same place
 * are pointed out.
 */
@Composable
private fun MasterTimeline() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.TIMELINE)
    val p = plans() ?: return Loading(Scr.TIMELINE)
    val all = b.ceremonies.filter { it.status != CeremonyStatus.CANCELLED }
    val clash = clashes(all, p.list(RUN.name))
    val days = all.mapNotNull { it.date }.distinct().sorted()
    Page(
        Scr.TIMELINE,
        bottom = {
            MainButton(
                t(R.string.open_universal_financial_settlement),
                { go(Scr.S400) },
                icon = Sym.AccountBalanceWallet,
            )
        },
    ) {
        block {
            Figure(
                t(R.string.master_schedule_and_alerts),
                t(R.string.days_count, days.size),
                t(R.string.timeline_note),
                unit = t(R.string.clashes_n, clash.size),
                tag = t(if (clash.isEmpty()) R.string.no_clashes else R.string.check),
                tagTone = if (clash.isEmpty()) Tone.GOOD else Tone.WARN,
            )
        }
        if (clash.isNotEmpty())
            rows(clash, { it.first + it.second }) { (x, y) ->
                Line(x, y, plainSub = true, icon = Sym.Warning, iconTone = Tone.WARN)
            }
        if (all.isEmpty())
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
        for ((i, d) in (days + listOfNotNull(null.takeIf { all.any { it.date == null } })).withIndex()) {
            block(gap = 8) { SectionTitle(t(R.string.day_number, i + 1, day(d))) }
            rows(all.filter { it.date == d }, { "t" + it.id }) { c ->
                val n = p.list(RUN.name).count { it.ceremonyId == c.id }
                Line(
                    c.label(),
                    listOfNotNull(
                            c.startTime?.let { clock(it) + (c.endTime?.let { e -> " – " + clock(e) } ?: "") },
                            c.venue.ifBlank { null },
                            t(R.string.cues_n, n),
                        )
                        .joinToString(" · "),
                    tag =
                        t(
                            if (c.status == CeremonyStatus.DONE) R.string.done
                            else if (n > 0) R.string.ready else R.string.planned
                        ),
                    tagTone = if (n > 0) Tone.GOOD else Tone.SOFT,
                    onClick = { go(Scr.S046, c.id) },
                )
            }
        }
        if (all.any { it.date == null }) {
            block(gap = 8) { SectionTitle(t(R.string.date_open)) }
            rows(all.filter { it.date == null }, { "t" + it.id }) { c ->
                Line(c.label(), c.venue, onClick = { go(Scr.S045, c.id) })
            }
        }
    }
}

/** Ceremonies that overlap on one day in one place, and people with two cues at the same minute. */
internal fun clashes(all: List<Ceremony>, cues: List<RegisterLine>): List<Pair<String, String>> {
    val out = ArrayList<Pair<String, String>>()
    val timed = all.filter { it.date != null && it.startTime != null }
    fun end(c: Ceremony) =
        (c.endTime?.toSecondOfDay() ?: (c.startTime!!.toSecondOfDay() + 3600)).let {
            if (it <= c.startTime!!.toSecondOfDay()) it + 86_400 else it
        }
    for (i in timed.indices) for (j in i + 1 until timed.size) {
        val a = timed[i]
        val b = timed[j]
        if (
            a.date == b.date &&
                a.venue.isNotBlank() &&
                a.venue.equals(b.venue, true) &&
                a.startTime!!.toSecondOfDay() < end(b) &&
                b.startTime!!.toSecondOfDay() < end(a)
        )
            out += "${a.name} / ${b.name}" to a.venue
    }
    val day = all.associate { it.id to it.date }
    cues
        .filter { it.person.isNotBlank() && it.time != null }
        .groupBy { Triple(day[it.ceremonyId] ?: it.date, it.time, it.person.trim().lowercase()) }
        .values
        .filter { it.size > 1 }
        .forEach { l -> out += l.joinToString(" / ") { it.title } to l.first().person }
    return out
}
