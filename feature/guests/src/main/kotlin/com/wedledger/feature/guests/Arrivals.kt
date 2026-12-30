package com.wedledger.feature.guests

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wedledger.core.camera.CodeScanner
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.time.Instant
import java.time.ZoneId

internal fun Screens.arrivals() {
    screen(Scr.S156) { Seating(it) }
    screen(Scr.S158) { Outstation(it) }
    screen(Scr.S159) { Hampers() }
    screen(Scr.S160) { Gate() }
}

@Composable
private fun Seating(id: String?) {
    val go = LocalGo.current
    val m = model()
    val g = guests() ?: return Loading(Scr.S156)
    var c by rememberSaveable { mutableStateOf(id ?: g.ceremonies.lastOrNull()?.id.orEmpty()) }
    val l = g.tables(c)
    val free = g.invites.filter { it.ceremonyId == c && it.tableId == null && it.rsvp == Rsvp.YES }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var edit by rememberSaveable { mutableStateOf<String?>(null) }
    val word = t(R.string.table)
    Page(
        Scr.S156,
        bottom = { MainButton(t(R.string.add_table), { edit = newId() }, icon = Sym.Add, enabled = c.isNotBlank()) },
    ) {
        block {
            Figure(
                g.ceremony(c)?.let { t(R.string.seating_of, it.label()) } ?: t(R.string.seating_and_tables),
                "${l.sumOf { it.taken }}/${l.sumOf { it.table.seats }}",
                t(R.string.seating_note, free.sumOf { it.attending ?: it.seats }),
                unit = t(R.string.seats_taken),
            )
        }
        block {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                g.ceremonies.forEach { y -> Chip(y.label(), c == y.id, { c = y.id }) }
            }
        }
        block { m.Refusal() }
        if (l.isEmpty())
            block { Empty(Sym.TableRestaurant, t(R.string.no_tables), t(R.string.no_tables_note), actionIcon = null) }
        else
            rows(l, { it.table.id }) { x ->
                Line(
                    listOf(x.table.name, x.table.zone).filter { it.isNotBlank() }.joinToString(" · "),
                    t(R.string.taken_of_seats, x.taken, x.table.seats) +
                        x.families.take(3).joinToString("") { " · " + it.name },
                    tag = if (x.free <= 0) t(R.string.full) else t(R.string.open_seats, x.free),
                    tagTone = if (x.free <= 0) Tone.GOOD else Tone.WARN,
                    onClick = { open = x.table.id },
                )
            }
        if (free.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.without_a_table)) }
            rows(free, { it.id }) { i ->
                Line(g.household(i.householdId)?.name.orEmpty(), t(R.string.seats_n, i.attending ?: i.seats))
            }
        }
    }
    open?.let { x ->
        val y = l.find { it.table.id == x } ?: return@let
        val here = g.invites.filter { it.tableId == x }
        Sheet(y.table.name, { open = null }) {
            Txt(t(R.string.taken_of_seats, y.taken, y.table.seats), Wl.type.body, Wl.color.soft)
            here.forEach { i ->
                Beside(gap = 0.dp) {
                    Txt(
                        "${g.household(i.householdId)?.name} (${i.attending ?: i.seats})",
                        Wl.type.labelL,
                        modifier = Modifier.weight(1f),
                    )
                    RoundButton(
                        Sym.Close,
                        t(R.string.take_away_from_table),
                        { m.send { w, op -> m.registry.seat(w, op, i.id, null) } },
                        edge = false,
                    )
                }
            }
            val fit = free.filter { (it.attending ?: it.seats) <= y.free }.take(6)
            if (fit.isNotEmpty()) {
                Caps(t(R.string.put_here))
                Chips {
                    fit.forEach { i ->
                        Chip(
                            "${g.household(i.householdId)?.name} (${i.attending ?: i.seats})",
                            false,
                            { m.send { w, op -> m.registry.seat(w, op, i.id, x) } },
                            icon = Sym.Add,
                        )
                    }
                }
            }
            m.Refusal()
            Row {
                LinkText(
                    t(R.string.edit),
                    {
                        edit = x
                        open = null
                    },
                )
                LinkText(
                    t(R.string.delete),
                    { m.send(onDone = { open = null }) { w, op -> m.registry.remove(w, op, y.table) } },
                    tone = Tone.SOFT,
                )
            }
        }
    }
    edit?.let { x ->
        val old = l.find { it.table.id == x }?.table
        val f =
            rememberForm(x) {
                mapOf(
                    "name" to (old?.name ?: "$word %02d".format(java.util.Locale.ROOT, l.size + 1)),
                    "zone" to (old?.zone ?: ""),
                    "seats" to (old?.seats ?: 10).toString(),
                )
            }
        Sheet(t(if (old == null) R.string.add_table else R.string.edit), { edit = null }) {
            Beside(align = Alignment.Top) {
                f.Text("name", t(R.string.name), Modifier.weight(1.4f))
                f.NumberBox("seats", t(R.string.seats), Modifier.weight(1f))
            }
            f.Text("zone", t(R.string.where_it_stands), hint = t(R.string.zone_hint), last = true)
            f.OtherIssues("name", "seats")
            MainButton(
                t(R.string.save),
                {
                    m.send(f, { edit = null }) { w, op ->
                        m.registry.save(
                            w,
                            op,
                            SeatingTable(
                                x,
                                w,
                                old?.ceremonyId ?: c,
                                f["name"].trim(),
                                f["zone"].trim(),
                                f.int("seats") ?: 0,
                                old?.position ?: l.size,
                            ),
                        )
                    }
                },
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
}

@Composable
private fun Outstation(id: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S158)
    val g = guests() ?: return Loading(Scr.S158)
    val th = things() ?: return Loading(Scr.S158)
    val l = g.outstation
    val trips = th.trips.filter { it.kind == TripKind.PICKUP && it.status != TripStatus.CANCELLED }
    var open by rememberSaveable { mutableStateOf(id) }
    val none = l.filter { h -> trips.none { it.householdId == h.id } }
    Page(
        Scr.S158,
        bottom = {
            MainButton(t(R.string.pickup_roster), { go(Scr.S211) }, icon = Sym.DirectionsCar, kind = Kind.OUTLINE)
        },
    ) {
        block {
            Figure(
                t(R.string.flight_and_rail_arrivals),
                l.size.toString(),
                t(
                    R.string.outstation_note,
                    l.sumOf { g.attending(it).takeIf { n -> n > 0 } ?: it.seats },
                    trips.count { it.vehicleId != null },
                ),
                unit = t(R.string.families),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.FlightLand,
                    t(R.string.nobody_from_outside),
                    t(R.string.nobody_from_outside_note),
                    t(R.string.guest_directory_and_search),
                    null,
                ) {
                    go(Scr.S142)
                }
            }
        rows(trips.filter { it.householdId != null }, { it.id }) { x ->
            val car = th.vehicle(x.vehicleId)
            Line(
                listOf(x.reference, g.household(x.householdId)?.let { "${it.name} (${x.people})" })
                    .filter { !it.isNullOrBlank() }
                    .joinToString(" · "),
                listOfNotNull(
                        x.fromPlace.ifBlank { null },
                        x.date?.let { dayMonth(it) },
                        x.time?.let { clock(it) },
                        car?.name,
                    )
                    .joinToString(" · "),
                tag = t(if (car != null) R.string.driver_set else R.string.needs_a_car),
                tagTone = if (car != null) Tone.GOOD else Tone.WARN,
                onClick = { open = x.householdId },
            )
        }
        if (none.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.arrival_unknown)) }
            rows(none, { it.id }) { h ->
                Line("${h.name} (${h.seats})", h.city, arrow = true, onClick = { open = h.id })
            }
        }
    }
    open?.let { h ->
        g.household(h)?.let {
            ArrivalSheet(b.wedding, it, trips.find { x -> x.householdId == h }, th, m) { open = null }
        }
    }
}

@Composable
private fun ArrivalSheet(
    w0: Wedding,
    h: Household,
    old: Trip?,
    th: com.wedledger.core.data.Things,
    m: ScreenModel,
    onClose: () -> Unit,
) {
    val f =
        rememberForm(h.id) {
            mapOf(
                "id" to (old?.id ?: newId()),
                "ref" to (old?.reference ?: ""),
                "from" to (old?.fromPlace ?: ""),
                "to" to (old?.toPlace ?: ""),
                "date" to ((old?.date ?: w0.startDate)?.toString() ?: ""),
                "time" to (old?.time?.toString() ?: ""),
                "n" to (old?.people ?: h.seats).toString(),
                "car" to (old?.vehicleId ?: ""),
            )
        }
    Sheet(t(R.string.arrival_of, h.name), onClose) {
        Beside(align = Alignment.Top) {
            f.Text(
                "ref",
                t(R.string.flight_or_train),
                Modifier.weight(1.4f),
                hint = "6E-214",
                caps = androidx.compose.ui.text.input.KeyboardCapitalization.Characters,
            )
            f.NumberBox("n", t(R.string.people), Modifier.weight(1f))
        }
        f.Text("from", t(R.string.airport_or_station))
        f.Text("to", t(R.string.taken_to), hint = t(R.string.hotel))
        Beside(align = Alignment.Top) {
            f.Date("date", t(R.string.date), Modifier.weight(1f))
            f.Time("time", t(R.string.time), Modifier.weight(1f))
        }
        f.Pick(
            "car",
            t(R.string.vehicle),
            th.vehicles.map {
                Option(
                    it.id,
                    it.name,
                    listOf(it.driver, t(R.string.seats_n, it.seats)).filter { x -> x.isNotBlank() }.joinToString(" · "),
                )
            },
            none = t(R.string.not_arranged_yet),
        )
        f.OtherIssues("n", "ref")
        MainButton(
            t(R.string.save),
            {
                m.send(f, { onClose() }) { w, op ->
                    m.registry.save(
                        w,
                        op,
                        (old ?: Trip(f["id"], w, h.side, TripKind.PICKUP, householdId = h.id)).copy(
                            vehicleId = f.or("car"),
                            reference = f["ref"].trim(),
                            fromPlace = f["from"].trim(),
                            toPlace = f["to"].trim(),
                            date = f.date("date"),
                            time = f.time("time"),
                            people = f.int("n") ?: 0,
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

@Composable
private fun Hampers() {
    val m = model()
    val g = guests() ?: return Loading(Scr.S159)
    val f = rememberForm("hamper") { emptyMap() }
    val l = g.households.filter { it.hamper.isNotBlank() }
    val kinds = l.groupBy { it.hamper }.toList()
    val none = g.outstation.filter { it.hamper.isBlank() }
    var pick by rememberSaveable { mutableStateOf(false) }
    Page(Scr.S159, bottom = { MainButton(t(R.string.plan_hampers), { pick = true }, icon = Sym.CardGiftcard) }) {
        block {
            Figure(
                t(R.string.room_kits_and_favors),
                "${l.count { it.hamperPlaced }}/${l.size}",
                t(R.string.hampers_note),
                unit = t(R.string.handed_over),
            )
        }
        if (l.isEmpty())
            block { Empty(Sym.CardGiftcard, t(R.string.no_hampers), t(R.string.no_hampers_note), actionIcon = null) }
        for ((k, x) in kinds) {
            block(key = "h$k", gap = 8) { SectionTitle("$k (${x.count { it.hamperPlaced }} / ${x.size})") }
            rows(x, { it.id }) { h ->
                CheckLine(
                    h.name,
                    h.hamperPlaced,
                    { on -> m.send { w, op -> m.registry.saveHousehold(w, op, h.copy(hamperPlaced = on)) } },
                    h.city,
                )
            }
        }
    }
    if (pick)
        Sheet(t(R.string.plan_hampers), { pick = false }) {
            f.Text("kind", t(R.string.what_is_in_it), hint = t(R.string.hamper_hint))
            Txt(t(R.string.hampers_for, none.size, g.vip.count { it.hamper.isBlank() }), Wl.type.body, Wl.color.soft)
            f.OtherIssues("kind")
            fun give(to: List<Household>) {
                if (f["kind"].isBlank()) f.issues = listOf(Issue(Problem.REQUIRED, "kind"))
                else
                    m.send(f, { pick = false }) { w, op ->
                        m.registry.saveAll(w, op, to.map { it.copy(hamper = f["kind"].trim()) })
                    }
            }
            MainButton(t(R.string.for_outstation), { give(none) }, enabled = none.isNotEmpty(), busy = m.busy)
            MainButton(
                t(R.string.for_vip),
                { give(g.vip.filter { it.hamper.isBlank() }) },
                kind = Kind.OUTLINE,
                enabled = g.vip.any { it.hamper.isBlank() },
                busy = m.busy,
            )
            MainButton(
                t(R.string.for_every_family),
                { give(g.households.filter { it.hamper.isBlank() }) },
                kind = Kind.OUTLINE,
                busy = m.busy,
            )
        }
}

/**
 * The gate: scan a pass or find the family by name. Somebody whose whole family is in already is told so and not
 * counted twice.
 */
@Composable
private fun Gate() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S160)
    val g = guests() ?: return Loading(Scr.S160)
    var c by rememberSaveable {
        mutableStateOf(
            (b.ceremonies.firstOrNull { it.date == b.today }
                    ?: b.ceremonies.firstOrNull { it.date != null && it.date!! >= b.today }
                    ?: b.ceremonies.lastOrNull())
                ?.id
                .orEmpty()
        )
    }
    val inv = g.invites.filter { it.ceremonyId == c }
    val f = rememberForm("gate") { emptyMap() }
    val q = f["q"].trim()
    var scan by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    val unknown = t(R.string.pass_unknown)
    val notHere = t(R.string.not_invited_here)
    val x = g.byCeremony.find { it.ceremony.id == c }
    val hits =
        if (q.length < 2) emptyList()
        else
            inv.filter { i ->
                    g.household(i.householdId)?.let {
                        it.name.contains(q, true) || code(it).contains(q, true) || it.phone.contains(q)
                    } == true
                }
                .take(20)
    val inside = inv.filter { it.arrived > 0 }.sortedByDescending { it.arrivedAt }
    fun let(i: Invite) = m.send { w, op ->
        m.registry.checkIn(w, op, i.id, ((i.attending ?: i.seats) - i.arrived).coerceAtLeast(1))
    }
    Page(
        Scr.S160,
        bottom = {
            MainButton(
                t(if (scan) R.string.stop_scanning else R.string.scan_pass),
                {
                    scan = !scan
                    note = ""
                },
                icon = Sym.QrCodeScanner,
                kind = if (scan) Kind.OUTLINE else Kind.PRIMARY,
            )
        },
    ) {
        block {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                g.ceremonies.forEach { y -> Chip(y.label(), c == y.id, { c = y.id }) }
            }
        }
        if (scan)
            block {
                CodeScanner(Modifier.fillMaxWidth().height(260.dp)) { text ->
                    val h = readPass(text, b.wedding.id)
                    val i = inv.find { it.householdId == h }
                    note = if (h == null) unknown else if (i == null) notHere else ""
                    if (i != null) {
                        scan = false
                        let(i)
                    }
                }
            }
        block {
            Panel {
                Caps(t(R.string.gate_reception), Modifier.align(Alignment.CenterHorizontally))
                if (!scan) {
                    val ink = if (Wl.color.dark) Wl.color.text else Wl.color.onInverse
                    Column(
                        Modifier.align(Alignment.CenterHorizontally)
                            .width(160.dp)
                            .heightIn(min = 160.dp)
                            .clip(Radius.tile)
                            .background(if (Wl.color.dark) Wl.color.surface else Wl.color.inverse)
                            .border(1.dp, Wl.color.outline, Radius.tile)
                            .clickable(role = Role.Button) {
                                scan = true
                                note = ""
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Sym.QrCodeScanner, 48.dp, ink)
                        Caps(t(R.string.scan_pass), color = ink)
                    }
                }
                Txt(
                    "${x?.arrived ?: 0} / ${x?.attending ?: 0} · ${t(R.string.checked_in)}",
                    Wl.type.headlineS,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Txt(t(R.string.gate_note), Wl.type.body, Wl.color.soft)
            }
        }
        if (note.isNotBlank()) block { Note(note, Sym.Error, Tone.BAD) }
        block { m.Refusal() }
        block(gap = 12) { f.Text("q", null, hint = t(R.string.search_household_city_or_side), last = true) }
        if (hits.isNotEmpty())
            rows(hits, { "h" + it.id }) { i ->
                val h = g.household(i.householdId)!!
                val all = i.arrived >= (i.attending ?: i.seats)
                Line(
                    "${h.name} (${i.attending ?: i.seats})",
                    code(h) + " · " + i.rsvp.label(),
                    tag = if (i.arrived > 0) t(R.string.inside_n, i.arrived) else null,
                    tagTone = Tone.GOOD,
                    trailing =
                        if (all) null else ({ SmallButton(t(R.string.let_in), { let(i) }, kind = Kind.PRIMARY) }),
                )
            }
        if (inside.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.checked_in)) }
            rows(inside, { it.id }) { i ->
                val h = g.household(i.householdId)!!
                val table = g.tables(c).find { it.table.id == i.tableId }?.table?.name
                Line(
                    "${h.name} · ${t(R.string.seats_n, i.arrived)}",
                    listOfNotNull(
                            table,
                            i.arrivedAt?.let {
                                clock(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime())
                            },
                        )
                        .joinToString(" · "),
                    tag = t(R.string.verified),
                    tagTone = Tone.GOOD,
                    onClick = { go(Scr.S144, h.id) },
                )
            }
        }
    }
}
