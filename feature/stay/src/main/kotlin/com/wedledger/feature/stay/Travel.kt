package com.wedledger.feature.stay

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.Things
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import com.wedledger.core.ui.Field.What.*

internal fun Screens.travel() {
    screen(Scr.S211) { Pickups(it) }
    screen(Scr.S212) { Fleet() }
    screen(Scr.S213) { Procession() }
    screen(Scr.S214) { Loops() }
    screen(Scr.S215) { Parking() }
    screen(Scr.S216) { Fuel() }
    screen(Scr.S217) { Claims() }
}

@Composable
internal fun TripStatus.label() =
    t(
        when (this) {
            TripStatus.PLANNED -> R.string.planned
            TripStatus.ON_THE_WAY -> R.string.on_the_way
            TripStatus.DONE -> R.string.done
            TripStatus.CANCELLED -> R.string.cancelled
        }
    )

@Composable
private fun TripKind.label() =
    t(
        when (this) {
            TripKind.PICKUP -> R.string.pickup
            TripKind.DROP -> R.string.drop
            TripKind.SHUTTLE -> R.string.shuttle
            TripKind.PROCESSION -> R.string.procession
            TripKind.LOCAL -> R.string.local_trip
        }
    )

/** Who arrives when, and who fetches them. [arg]: a family. */
@Composable
private fun Pickups(arg: String?) =
    WithStays(Scr.S211) { b, x, g ->
        val m = model()
        val a = LocalActions.current
        var open by rememberSaveable {
            mutableStateOf(
                arg?.let { h ->
                    x.trips.find { it.householdId == h && it.status != TripStatus.CANCELLED }?.id ?: "new:$h"
                }
            )
        }
        val l =
            x.trips
                .filter {
                    (it.kind == TripKind.PICKUP || it.kind == TripKind.DROP || it.kind == TripKind.LOCAL) &&
                        it.status != TripStatus.CANCELLED
                }
                .sortedWith(
                    compareBy({ it.status == TripStatus.DONE }, { it.date ?: java.time.LocalDate.MAX }, { it.time })
                )
        val need = g.outstation.filter { h -> g.answer(h) == Rsvp.YES && l.none { it.householdId == h.id } }
        Page(Scr.S211, bottom = { MainButton(t(R.string.add_trip), { open = "new:" }, icon = Sym.LocalTaxi) }) {
            block {
                Heading(
                    t(R.string.airport_and_station_pickup_roster),
                    note =
                        t(
                            R.string.pickups_roster_note,
                            l.count { it.kind == TripKind.PICKUP },
                            l.count { it.vehicleId == null && it.status == TripStatus.PLANNED },
                        ),
                    small = true,
                )
            }
            if (l.isEmpty())
                block { Empty(Sym.LocalTaxi, t(R.string.no_trips), t(R.string.no_trips_note), actionIcon = null) }
            else
                rows(l, { it.id }) { x2 ->
                    val v = x.vehicle(x2.vehicleId)
                    Line(
                        listOf(x2.fromPlace.ifBlank { x2.title }, x2.reference)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                            .ifBlank { x2.kind.label() } + " (${x2.people})",
                        listOfNotNull(
                                x2.date?.let { dayMonth(it) },
                                x2.time?.let { clock(it) },
                                v?.name,
                                v?.driver?.ifBlank { null },
                                g.household(x2.householdId)?.name,
                            )
                            .joinToString(" · "),
                        tag =
                            if (v == null && x2.status == TripStatus.PLANNED) t(R.string.needs_a_car)
                            else x2.status.label(),
                        tagTone =
                            if (v == null && x2.status == TripStatus.PLANNED) Tone.ACCENT
                            else
                                when (x2.status) {
                                    TripStatus.DONE -> Tone.GOOD
                                    TripStatus.ON_THE_WAY -> Tone.INFO
                                    else -> Tone.SOFT
                                },
                        onClick = { open = x2.id },
                        trailing =
                            if (v != null && v.driverPhone.isNotBlank() && x2.status != TripStatus.DONE)
                                ({
                                    RoundButton(
                                        Sym.Call,
                                        t(R.string.call_the_driver),
                                        { a.dial(v.driverPhone) },
                                        edge = false,
                                    )
                                })
                            else null,
                    )
                }
            if (need.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.no_pickup_yet)) }
                rows(need, { "n" + it.id }) { h ->
                    Line("${h.name} (${h.seats})", h.city, arrow = true, onClick = { open = "new:${h.id}" })
                }
            }
        }
        open?.let { id ->
            val old = x.trips.find { it.id == id }
            TripSheet(b, x, g, old, if (id.startsWith("new:")) id.drop(4).ifBlank { null } else old?.householdId, m) {
                open = null
            }
        }
    }

@Composable
private fun TripSheet(
    b: Books,
    x: Things,
    g: GuestBook,
    old: Trip?,
    family: String?,
    m: ScreenModel,
    onClose: () -> Unit,
) {
    val go = LocalGo.current
    val h = g.household(family)
    val f =
        rememberForm(old?.id ?: "new$family") {
            mapOf(
                "id" to (old?.id ?: newId()),
                "kind" to (old?.kind ?: TripKind.PICKUP).name,
                "h" to (family ?: ""),
                "from" to (old?.fromPlace ?: ""),
                "to" to (old?.toPlace ?: b.wedding.venue),
                "ref" to (old?.reference ?: ""),
                "date" to (old?.date ?: b.wedding.startDate?.minusDays(1))?.toString().orEmpty(),
                "time" to (old?.time?.toString() ?: ""),
                "n" to (old?.people ?: h?.seats ?: 1).toString(),
                "v" to (old?.vehicleId ?: ""),
                "s" to (old?.status ?: TripStatus.PLANNED).name,
                "note" to (old?.note ?: ""),
            )
        }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    /** Vehicles that are out at the same hour can still be chosen, but it is said. */
    val busy =
        f.time("time")
            ?.let { at ->
                x.trips
                    .filter {
                        it.id != old?.id &&
                            it.vehicleId != null &&
                            it.date == f.date("date") &&
                            it.status != TripStatus.CANCELLED &&
                            it.time != null &&
                            kotlin.math.abs(java.time.Duration.between(it.time, at).toMinutes()) < 90
                    }
                    .map { it.vehicleId }
            }
            .orEmpty()
    Sheet(t(if (old == null) R.string.add_trip else R.string.edit), onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            Chips {
                listOf(TripKind.PICKUP, TripKind.DROP, TripKind.LOCAL).forEach { k ->
                    Chip(k.label(), f["kind"] == k.name, { f["kind"] = k.name })
                }
            }
            f.Pick(
                "h",
                t(R.string.family),
                g.households.map { Option(it.id, it.name, it.city) },
                none = t(R.string.nobody_special),
            ) { id ->
                g.household(id)?.let { f["n"] = it.seats.toString() }
            }
            Beside(align = Alignment.Top) {
                f.Text("from", t(R.string.from_place), Modifier.weight(1f), hint = t(R.string.airport_hint))
                f.Text("to", t(R.string.to_place), Modifier.weight(1f))
            }
            Beside(align = Alignment.Top) {
                f.Text(
                    "ref",
                    t(R.string.flight_or_train),
                    Modifier.weight(1.4f),
                    hint = "6E-214",
                    caps = KeyboardCapitalization.Characters,
                )
                f.NumberBox("n", t(R.string.people), Modifier.weight(1f))
            }
            Beside(align = Alignment.Top) {
                f.Date("date", t(R.string.date), Modifier.weight(1f), true)
                f.Time("time", t(R.string.time), Modifier.weight(1f))
            }
            f.Pick(
                "v",
                t(R.string.vehicle),
                x.vehicles.map { v ->
                    Option(
                        v.id,
                        v.name,
                        listOfNotNull(
                                t(R.string.seats_n, v.seats),
                                v.driver.ifBlank { null },
                                if (v.id in busy) t(R.string.out_then) else null,
                            )
                            .joinToString(" · "),
                    )
                },
                none = t(R.string.not_yet),
                addText = t(R.string.add_vehicle),
                onAdd = { go(Scr.S212) },
            )
            if (f.or("v") in busy) Note(t(R.string.vehicle_busy), Sym.Warning, Tone.WARN)
            Chips {
                listOf(TripStatus.PLANNED, TripStatus.ON_THE_WAY, TripStatus.DONE).forEach { s ->
                    Chip(s.label(), f["s"] == s.name, { f["s"] = s.name })
                }
            }
            f.Text("note", t(R.string.note), hint = t(R.string.optional), last = true)
            f.issue("people")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
            f.OtherIssues("people", "vehicle")
        }
        MainButton(
            t(R.string.save),
            {
                m.send(
                    f,
                    {
                        shell.say(saved)
                        onClose()
                    },
                ) { w, op ->
                    m.registry.save(
                        w,
                        op,
                        (old ?: Trip(f["id"], w, h?.side ?: b.wedding.mode.defaultSide, TripKind.PICKUP)).copy(
                            kind = f.enum("kind", TripKind.PICKUP),
                            householdId = f.or("h"),
                            fromPlace = f["from"].trim(),
                            toPlace = f["to"].trim(),
                            reference = f["ref"].trim(),
                            date = f.date("date"),
                            time = f.time("time"),
                            people = f.int("n") ?: 0,
                            vehicleId = f.or("v"),
                            status = f.enum("s", TripStatus.PLANNED),
                            note = f["note"].trim(),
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
private fun Fleet() =
    WithStays(Scr.S212) { b, x, _ ->
        val m = model()
        val a = LocalActions.current
        var open by rememberSaveable { mutableStateOf<String?>(null) }
        fun out(v: Vehicle) =
            x.trips.count {
                it.vehicleId == v.id &&
                    it.date == b.today &&
                    it.status != TripStatus.CANCELLED &&
                    it.status != TripStatus.DONE
            }
        fun next(v: Vehicle) =
            x.trips
                .filter {
                    it.vehicleId == v.id && it.status == TripStatus.PLANNED && it.date != null && it.date!! >= b.today
                }
                .minWithOrNull(compareBy({ it.date }, { it.time }))
        Page(Scr.S212, bottom = { MainButton(t(R.string.add_vehicle), { open = newId() }, icon = Sym.Add) }) {
            block {
                Heading(
                    t(R.string.wedding_fleet_and_driver_dispatch),
                    note = t(R.string.fleet_note, x.vehicles.size, x.vehicles.count { out(it) > 0 }),
                    small = true,
                )
            }
            if (x.vehicles.isEmpty())
                block {
                    Empty(Sym.DirectionsCar, t(R.string.no_vehicles), t(R.string.no_vehicles_note), actionIcon = null)
                }
            else
                rows(x.vehicles.sortedBy { it.name }, { it.id }) { v ->
                    val n = next(v)
                    Line(
                        v.name,
                        listOfNotNull(
                                t(R.string.seats_n, v.seats),
                                v.perDay?.let { rs(it) + " " + t(R.string.per_day) },
                                v.driver.ifBlank { null },
                                v.plate.ifBlank { null },
                                n?.let {
                                    t(
                                        R.string.next_trip,
                                        listOfNotNull(dayMonth(it.date), it.time?.let { c -> clock(c) })
                                            .joinToString(" "),
                                    )
                                },
                            )
                            .joinToString(" · "),
                        tag = if (out(v) > 0) t(R.string.out_today) else t(R.string.standby),
                        tagTone = if (out(v) > 0) Tone.GOOD else Tone.SOFT,
                        onClick = { open = v.id },
                        trailing =
                            if (v.driverPhone.isNotBlank())
                                ({
                                    RoundButton(
                                        Sym.Call,
                                        t(R.string.call_the_driver),
                                        { a.dial(v.driverPhone) },
                                        edge = false,
                                    )
                                })
                            else null,
                    )
                }
        }
        open?.let { id ->
            val old = x.vehicles.find { it.id == id }
            VehicleSheet(b, old, id, m) { open = null }
        }
    }

@Composable
private fun VehicleSheet(b: Books, old: Vehicle?, id: String, m: ScreenModel, onClose: () -> Unit) {
    val go = LocalGo.current
    val f =
        rememberForm(id) {
            mapOf(
                "name" to (old?.name ?: ""),
                "own" to (old?.ownership ?: Ownership.RENTED).name,
                "seats" to (old?.seats ?: 4).toString(),
                "plate" to (old?.plate ?: ""),
                "driver" to (old?.driver ?: ""),
                "phone" to (old?.driverPhone ?: ""),
                "vendor" to (old?.vendorId ?: ""),
                "rate" to Form.text(old?.perDay),
                "note" to (old?.note ?: ""),
            )
        }
    Sheet(t(if (old == null) R.string.add_vehicle else R.string.edit), onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            Beside(align = Alignment.Top) {
                f.Text("name", t(R.string.vehicle), Modifier.weight(1.6f), hint = "Innova Crysta")
                f.NumberBox("seats", t(R.string.seats), Modifier.weight(1f))
            }
            Chips {
                Ownership.entries.forEach { o ->
                    Chip(
                        t(
                            when (o) {
                                Ownership.OWNED -> R.string.own_
                                Ownership.BORROWED -> R.string.borrowed
                                Ownership.RENTED -> R.string.rented
                                Ownership.PROVIDED -> R.string.from_the_venue
                            }
                        ),
                        f["own"] == o.name,
                        { f["own"] = o.name },
                    )
                }
            }
            Beside(align = Alignment.Top) {
                f.Text("driver", t(R.string.driver), Modifier.weight(1f), caps = KeyboardCapitalization.Words)
                f.Phone("phone", t(R.string.phone), Modifier.weight(1f))
            }
            Beside(align = Alignment.Top) {
                f.Text(
                    "plate",
                    t(R.string.number_plate),
                    Modifier.weight(1f),
                    hint = t(R.string.optional),
                    caps = KeyboardCapitalization.Characters,
                )
                if (f["own"] == Ownership.RENTED.name)
                    f.MoneyBox("rate", t(R.string.price_per_day), Modifier.weight(1f), hint = t(R.string.not_known))
            }
            if (f["own"] == Ownership.RENTED.name)
                f.Pick(
                    "vendor",
                    t(R.string.vendor),
                    b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                    none = t(R.string.not_chosen),
                    addText = t(R.string.add_vendor),
                    onAdd = { go(Scr.S118) },
                )
            f.Text("note", t(R.string.note), hint = t(R.string.optional), last = true)
            f.OtherIssues("name", "seats", "rate")
        }
        MainButton(
            t(R.string.save),
            {
                val rate = f.or("rate")?.let { f.money("rate") }
                if (f["rate"].isNotBlank() && rate == null) f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "rate"))
                else
                    m.send(f, { onClose() }) { w, op ->
                        m.registry.save(
                            w,
                            op,
                            (old ?: Vehicle(id, w, b.wedding.mode.defaultSide, "")).copy(
                                name = f["name"].trim(),
                                ownership = f.enum("own", Ownership.RENTED),
                                seats = f.int("seats") ?: 0,
                                plate = f["plate"].trim(),
                                driver = f["driver"].trim(),
                                driverPhone = f["phone"].trim(),
                                vendorId = f.or("vendor"),
                                perDay = rate,
                                note = f["note"].trim(),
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

private val PROCESSION =
    ListSpec(
        "procession",
        R.string.procession_vehicle,
        listOf(
            field(TITLE, R.string.vehicle, true),
            field(TIME, R.string.ready_at),
            field(DETAIL, R.string.place_and_route),
            field(CEREMONY, R.string.ceremony),
            field(VENDOR, R.string.vendor),
            field(AMOUNT, R.string.cost),
        ),
        listOf(
            ListState("planned", R.string.planned, Tone.WARN),
            ListState("booked", R.string.booked, Tone.GOOD, true),
        ),
        category = "transport",
    )

@Composable
private fun Procession() =
    RegisterPage(
        Scr.S213,
        PROCESSION,
        t(R.string.procession_transport_total),
        t(R.string.procession_empty),
        Sym.Celebration,
        head = { l -> Head(rs(l.sumMoney { it.amount ?: Money.ZERO }), null, t(R.string.procession_note)) },
    )

private val LOOPS =
    ListSpec(
        "loops",
        R.string.shuttle_loop,
        listOf(
            field(TITLE, R.string.route, true),
            field(TIME, R.string.first_ride),
            field(EXTRA, R.string.last_ride),
            field(MEASURE, R.string.every_minutes),
            field(DATE, R.string.date),
            field(PERSON, R.string.driver),
            field(CEREMONY, R.string.ceremony),
        ),
        listOf(
            ListState("planned", R.string.planned, Tone.SOFT),
            ListState("runs", R.string.running, Tone.GOOD),
            ListState("over", R.string.done, Tone.INFO, true),
        ),
    )

@Composable
private fun Loops() =
    RegisterPage(
        Scr.S214,
        LOOPS,
        t(R.string.shuttle),
        t(R.string.loops_empty),
        Sym.DepartureBoard,
        title = t(R.string.shuttle_loop_schedule),
        head = { l -> Head("", null, t(R.string.loops_note, l.size, l.count { it.state == "runs" })) },
    )

private val PARKING =
    ListSpec(
        "parking",
        R.string.parking_zone,
        listOf(
            field(TITLE, R.string.zone, true),
            field(COUNT, R.string.passes, true),
            field(DETAIL, R.string.note),
            field(VENDOR, R.string.vendor),
            field(AMOUNT, R.string.cost),
        ),
        listOf(
            ListState("planned", R.string.planned, Tone.WARN),
            ListState("issued", R.string.issued, Tone.GOOD, true),
        ),
        category = "transport",
    )

@Composable
private fun Parking() {
    val g = guests()
    RegisterPage(
        Scr.S215,
        PARKING,
        t(R.string.parking),
        t(R.string.parking_empty),
        Sym.LocalParking,
        title = t(R.string.parking_and_valet_passes),
        head = { l ->
            Head(
                "",
                null,
                t(
                    R.string.parking_note,
                    l.sumOf { it.count ?: 0 },
                    g?.households?.count { h -> g.answer(h) == Rsvp.YES } ?: 0,
                ),
            )
        },
        value = { x -> x.count?.toString() },
        without = setOf(COUNT),
    )
}

private val FUEL =
    ListSpec(
        "fuel",
        R.string.trip_cost,
        listOf(
            field(TITLE, R.string.what_for, true),
            field(AMOUNT, R.string.amount, true),
            field(DATE, R.string.date),
            field(PERSON, R.string.driver),
            field(DETAIL, R.string.note),
        ),
        category = "transport",
    )

@Composable
private fun Fuel() {
    val b = books()
    RegisterPage(
        Scr.S216,
        FUEL,
        t(R.string.fleet_incidentals_logged),
        t(R.string.fuel_empty),
        Sym.LocalGasStation,
        head = { l ->
            val open = l.filter { it.expenseId == null }.sumMoney { it.amount ?: Money.ZERO }
            Head(
                rs(l.sumMoney { it.amount ?: Money.ZERO }),
                null,
                t(R.string.fuel_note),
                if (open.isPositive) t(R.string.not_in_ledger, rs(open)) else null,
                Tone.WARN,
            )
        },
        preset = { it.copy(date = b?.today) },
    )
}

internal val CLAIMS =
    ListSpec(
        "claims",
        R.string.travel_claim,
        listOf(
            field(TITLE, R.string.whose_ticket, true),
            field(AMOUNT, R.string.amount, true),
            field(DETAIL, R.string.route_and_ticket),
            field(HOUSEHOLD, R.string.family),
            field(DATE, R.string.date),
        ),
        listOf(
            ListState("asked", R.string.to_check, Tone.WARN),
            ListState("ok", R.string.approved, Tone.INFO),
            ListState("paid", R.string.paid, Tone.GOOD, true),
        ),
        category = "transport",
    )

@Composable
private fun Claims() {
    val b = books()
    RegisterPage(
        Scr.S217,
        CLAIMS,
        t(R.string.approved_travel_claims),
        t(R.string.claims_empty),
        Sym.FlightLand,
        head = { l ->
            val open = l.filter { it.expenseId == null && it.state != "asked" }.sumMoney { it.amount ?: Money.ZERO }
            Head(
                rs(l.filter { it.state != "asked" }.sumMoney { it.amount ?: Money.ZERO }),
                null,
                t(R.string.claims_note, l.size),
                if (open.isPositive) t(R.string.not_in_ledger, rs(open)) else null,
                Tone.WARN,
            )
        },
        preset = { it.copy(date = b?.today) },
    )
}
