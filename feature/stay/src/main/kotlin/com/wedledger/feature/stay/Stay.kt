package com.wedledger.feature.stay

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
import com.wedledger.core.data.Things
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import com.wedledger.core.ui.Field.What.*
import java.time.LocalDate

fun Screens.stay() {
    travel()
    screen(Scr.S206) { Board() }
    screen(Scr.S207) { if (it?.startsWith("h:") == true) HotelRooms(it.drop(2)) else Hotels() }
    screen(Scr.S208) { Assignments(it) }
    screen(Scr.S209) { ExtraHours() }
    screen(Scr.S210) { WelcomeKits() }
    screen(Scr.S218) { DepositsAndCheckout() }
    screen(Scr.S219) { LostAndFound() }
    screen(Scr.S220) { Summary() }
}

@Composable
internal fun WithStays(scr: Scr, content: @Composable (Books, Things, GuestBook) -> Unit) {
    val b = books() ?: return Loading(scr)
    val x = things() ?: return Loading(scr)
    val g = guests() ?: return Loading(scr)
    content(b, x, g)
}

internal fun Books.stayLine() = categoryLine(Catalogue.categoryId(wedding.id, "stay"))

internal fun Books.travelLine() = categoryLine(Catalogue.categoryId(wedding.id, "transport"))

internal val Stay.live
    get() = status != StayStatus.CANCELLED

internal fun Things.hotelOf(s: Stay) = rooms.find { it.id == s.roomId }?.let { r -> hotels.find { it.id == r.hotelId } }

internal fun Things.room(id: String?) = rooms.find { it.id == id }

/** Beds that are free on every night between the two days. */
internal fun Things.free(r: Room, from: LocalDate, to: LocalDate, except: String? = null) =
    r.capacity -
        stays
            .filter { it.live && it.roomId == r.id && it.id != except && it.from < to && from < it.to }
            .sumOf { it.people }

/** Families from elsewhere who haven't declined and have no room yet. */
internal fun Things.withoutRoom(g: GuestBook) =
    g.outstation.filter { h ->
        g.invites(h).isNotEmpty() && g.answer(h) != Rsvp.NO && stays.none { it.live && it.householdId == h.id }
    }

@Composable
internal fun StayStatus.label() =
    t(
        when (this) {
            StayStatus.PLANNED -> R.string.expected
            StayStatus.CHECKED_IN -> R.string.checked_in
            StayStatus.CHECKED_OUT -> R.string.left_
            StayStatus.CANCELLED -> R.string.cancelled
        }
    )

internal val StayStatus.tone
    get() =
        when (this) {
            StayStatus.PLANNED -> Tone.SOFT
            StayStatus.CHECKED_IN -> Tone.GOOD
            StayStatus.CHECKED_OUT -> Tone.INFO
            StayStatus.CANCELLED -> Tone.BAD
        }

@Composable
private fun Board() =
    WithStays(Scr.S206) { b, x, g ->
        val go = LocalGo.current
        val s = b.stayLine()
        val v = b.travelLine()
        val sum = listOfNotNull(s, v).sumMoney { it.sum.actual + it.committed }
        val taken = x.rooms.count { r -> x.stays.any { it.live && it.roomId == r.id } }
        val today =
            x.trips
                .filter { it.kind == TripKind.PICKUP && it.date == b.today && it.status != TripStatus.CANCELLED }
                .sumOf { it.people }
        val open = x.withoutRoom(g)
        val noCar =
            x.trips.count {
                (it.kind == TripKind.PICKUP || it.kind == TripKind.DROP) &&
                    it.vehicleId == null &&
                    it.status == TripStatus.PLANNED
            }
        Page(Scr.S206) {
            block {
                Figure(
                    t(R.string.stay_and_fleet_spend),
                    rs(sum),
                    t(R.string.stay_board_note, x.rooms.size, x.hotels.size, x.vehicles.size),
                )
            }
            block {
                Beside(gap = 12.dp, align = Alignment.Top) {
                    Panel(Modifier.weight(1f)) {
                        Caps(t(R.string.rooms_assigned))
                        Txt("$taken / ${x.rooms.size}", Wl.type.headlineS)
                    }
                    Panel(Modifier.weight(1f)) {
                        Caps(t(R.string.arrivals_today))
                        Txt(t(R.string.guests_n, today), Wl.type.headlineS)
                    }
                }
            }
            if (open.isNotEmpty() || noCar > 0)
                block {
                    Note(
                        listOfNotNull(
                                open.size.takeIf { it > 0 }?.let { t(R.string.families_without_room_n, it) },
                                noCar.takeIf { it > 0 }?.let { t(R.string.trips_without_car_n, it) },
                            )
                            .joinToString(" · "),
                        Sym.Warning,
                        Tone.WARN,
                        action = {
                            SmallButton(t(R.string.open), { go(if (open.isNotEmpty()) Scr.S208 else Scr.S211) })
                        },
                    )
                }
            val menu =
                listOf(
                    R.string.rooms to
                        listOf(
                            Triple(Sym.Hotel, R.string.hotel_block_and_room_inventory, Scr.S207),
                            Triple(Sym.Bed, R.string.guest_room_assignment_list, Scr.S208),
                            Triple(Sym.Schedule, R.string.early_check_in_and_late_checkout, Scr.S209),
                            Triple(Sym.CardGiftcard, R.string.room_welcome_kit_and_minibar_rules, Scr.S210),
                            Triple(Sym.KeyOff, R.string.hotel_security_deposit_and_checkout, Scr.S218),
                        ),
                    R.string.travel to
                        listOf(
                            Triple(Sym.LocalTaxi, R.string.airport_and_station_pickup_roster, Scr.S211),
                            Triple(Sym.DirectionsCar, R.string.wedding_fleet_and_driver_dispatch, Scr.S212),
                            Triple(Sym.Celebration, R.string.baraat_or_procession_vehicles, Scr.S213),
                            Triple(Sym.DepartureBoard, R.string.shuttle_loop_schedule, Scr.S214),
                            Triple(Sym.LocalParking, R.string.parking_and_valet_passes, Scr.S215),
                            Triple(Sym.LocalGasStation, R.string.fuel_toll_and_driver_allowance, Scr.S216),
                            Triple(Sym.FlightLand, R.string.outstation_travel_reimbursements, Scr.S217),
                        ),
                    R.string.more to
                        listOf(
                            Triple(Sym.Luggage, R.string.lost_and_found_luggage_desk, Scr.S219),
                            Triple(Sym.Summarize, R.string.stay_and_fleet_summary_and_export, Scr.S220),
                        ),
                )
            for ((title, l) in menu) {
                block(key = "m$title", gap = 8) { SectionTitle(t(title)) }
                rows(l, { it.third }) { (i, n, to) ->
                    Line(t(n), icon = i, iconTone = Tone.SOFT, arrow = true, onClick = { go(to) })
                }
            }
        }
    }

@Composable
private fun Hotels() =
    WithStays(Scr.S207) { b, x, _ ->
        val go = LocalGo.current
        val m = model()
        var edit by rememberSaveable { mutableStateOf<String?>(null) }
        fun taken(r: Room) = x.stays.any { it.live && it.roomId == r.id }
        val free = x.rooms.count { !taken(it) }
        Page(
            Scr.S207,
            bottom = {
                ButtonPair(
                    { MainButton(t(R.string.add_hotel), { edit = newId() }, it, Sym.Add, Kind.OUTLINE) },
                    {
                        MainButton(
                            t(R.string.assign_rooms),
                            { go(Scr.S208) },
                            it,
                            Sym.Bed,
                            enabled = x.rooms.isNotEmpty(),
                        )
                    },
                )
            },
        ) {
            block {
                Heading(
                    t(R.string.hotel_block_and_room_inventory),
                    note = t(R.string.hotels_note, x.rooms.size, free),
                    small = true,
                )
            }
            if (x.hotels.isEmpty())
                block { Empty(Sym.Hotel, t(R.string.no_hotels), t(R.string.no_hotels_note), actionIcon = null) }
            else
                cards(x.hotels.sortedBy { it.name }, { it.id }) { h ->
                    val r = x.roomsOf(h)
                    val rates = r.mapNotNull { it.rate }.distinct().sortedBy { it.paise }
                    Panel(onClick = { go(Scr.S207, "h:${h.id}") }) {
                        Beside {
                            Txt(h.name, Wl.type.labelL, modifier = Modifier.weight(1f))
                            Tag(
                                t(R.string.taken_of, r.count(::taken), r.size),
                                if (r.isNotEmpty() && r.all(::taken)) Tone.GOOD else Tone.WARN,
                            )
                        }
                        Txt(
                            r.groupBy { it.kind.ifBlank { null } }
                                .map { (k, l) -> "${l.size} " + (k ?: t(R.string.rooms)) }
                                .joinToString(" · ")
                                .ifBlank { t(R.string.no_rooms_yet) },
                            Wl.type.body,
                            Wl.color.soft,
                        )
                        if (rates.isNotEmpty())
                            Txt(
                                if (rates.size == 1) t(R.string.per_night, rs(rates.first()))
                                else t(R.string.per_night, rs(rates.first()) + "–" + rs(rates.last())),
                                Wl.type.mono,
                            )
                    }
                }
        }
        edit?.let { id -> HotelSheet(b, null, id, m) { edit = null } }
    }

@Composable
private fun HotelSheet(b: Books, old: Hotel?, id: String, m: ScreenModel, onClose: () -> Unit) {
    val go = LocalGo.current
    val f =
        rememberForm(id) {
            mapOf(
                "name" to (old?.name ?: ""),
                "address" to (old?.address ?: ""),
                "phone" to (old?.phone ?: ""),
                "vendor" to (old?.vendorId ?: ""),
                "in" to (old?.checkIn?.toString() ?: "12:00"),
                "out" to (old?.checkOut?.toString() ?: "11:00"),
                "rules" to (old?.rules ?: ""),
            )
        }
    Sheet(t(if (old == null) R.string.add_hotel else R.string.edit), onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            f.Text("name", t(R.string.name), hint = t(R.string.hotel_hint))
            f.Text("address", t(R.string.address))
            f.Phone("phone", t(R.string.phone))
            Beside(align = Alignment.Top) {
                f.Time("in", t(R.string.check_in_from), Modifier.weight(1f))
                f.Time("out", t(R.string.check_out_until), Modifier.weight(1f))
            }
            f.Pick(
                "vendor",
                t(R.string.bills_come_from),
                b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                none = t(R.string.not_chosen),
                addText = t(R.string.add_vendor),
                onAdd = { go(Scr.S118) },
            )
            f.Text("rules", t(R.string.who_pays_what), hint = t(R.string.hotel_rules_hint), lines = 2, last = true)
            f.OtherIssues("name")
        }
        MainButton(
            t(R.string.save),
            {
                m.send(
                    f,
                    {
                        onClose()
                        if (old == null) go(Scr.S207, "h:$id")
                    },
                ) { w, op ->
                    m.registry.save(
                        w,
                        op,
                        (old ?: Hotel(id, w, b.wedding.mode.defaultSide, "")).copy(
                            name = f["name"].trim(),
                            address = f["address"].trim(),
                            phone = f["phone"].trim(),
                            vendorId = f.or("vendor"),
                            checkIn = f.time("in"),
                            checkOut = f.time("out"),
                            rules = f["rules"].trim(),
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
                {
                    m.send(
                        f,
                        {
                            onClose()
                            go.back()
                        },
                    ) { w, op ->
                        m.registry.remove(w, "$op:x", old)
                    }
                },
                tone = Tone.SOFT,
            )
        f.issues.filter { it.problem == Problem.STILL_IN_USE }.forEach { Note(it.sentence(), Sym.Error, Tone.BAD) }
    }
}

@Composable
private fun HotelRooms(id: String) =
    WithStays(Scr.S207) { b, x, g ->
        val go = LocalGo.current
        val m = model()
        val a = LocalActions.current
        val h = x.hotels.find { it.id == id }
        var edit by rememberSaveable { mutableStateOf(false) }
        var add by rememberSaveable { mutableStateOf(false) }
        var room by rememberSaveable { mutableStateOf<String?>(null) }
        if (h == null)
            Page(Scr.S207) {
                block { Empty(Sym.Hotel, t(R.string.no_hotels), t(R.string.no_hotels_note), actionIcon = null) }
            }
        else {
            val r = x.roomsOf(h)
            val nights = r.sumMoney { q ->
                if (q.rate != null && q.from != null && q.to != null)
                    q.rate!! * java.time.temporal.ChronoUnit.DAYS.between(q.from, q.to).coerceAtLeast(0)
                else Money.ZERO
            }
            val billed = h.vendorId?.let(b::vendorLine)
            Page(
                Scr.S207,
                bottom = {
                    ButtonPair(
                        { MainButton(t(R.string.edit), { edit = true }, it, Sym.Edit, Kind.OUTLINE) },
                        { MainButton(t(R.string.add_rooms), { add = true }, it, Sym.Add) },
                    )
                },
            ) {
                block {
                    Figure(
                        h.name,
                        r.size.toString(),
                        listOf(
                                h.address,
                                h.checkIn?.let { t(R.string.in_from, clock(it)) },
                                h.checkOut?.let { t(R.string.out_by, clock(it)) },
                            )
                            .filter { !it.isNullOrBlank() }
                            .joinToString(" · "),
                        unit = t(R.string.rooms),
                    )
                }
                block {
                    Rows(
                        if (h.phone.isNotBlank())
                            ({
                                Line(
                                    h.phone,
                                    t(R.string.call),
                                    icon = Sym.Call,
                                    plainSub = true,
                                    arrow = true,
                                    onClick = { a.dial(h.phone) },
                                )
                            })
                        else null,
                        if (h.address.isNotBlank())
                            ({
                                Line(
                                    t(R.string.show_on_map),
                                    icon = Sym.Map,
                                    arrow = true,
                                    onClick = { a.map(h.address) },
                                )
                            })
                        else null,
                        if (nights.isPositive)
                            ({
                                Line(
                                    t(R.string.rooms_should_cost),
                                    t(R.string.rate_times_nights),
                                    plainSub = true,
                                    value = rs(nights),
                                )
                            })
                        else null,
                        billed?.let { v ->
                            {
                                Line(
                                    t(R.string.billed_so_far),
                                    if (v.billDue.isPositive) t(R.string.due_amount, rs(v.billDue)) else null,
                                    value = rs(v.billed),
                                    arrow = true,
                                    onClick = { go(Scr.S119, v.vendor.id) },
                                )
                            }
                        },
                        {
                            Line(
                                t(R.string.enter_the_hotels_bill),
                                icon = Sym.ReceiptLong,
                                arrow = true,
                                onClick = {
                                    go(
                                        Scr.S081,
                                        h.vendorId?.let { "v:$it" }
                                            ?: "c:" + Catalogue.categoryId(b.wedding.id, "stay"),
                                    )
                                },
                            )
                        },
                    )
                }
                if (r.isEmpty())
                    block { Empty(Sym.Bed, t(R.string.no_rooms_yet), t(R.string.no_rooms_note), actionIcon = null) }
                else
                    rows(r, { it.id }) { q ->
                        val s = x.staysIn(q)
                        Line(
                            q.number + if (q.kind.isNotBlank()) " · " + q.kind else "",
                            s.joinToString { g.household(it.householdId)?.name.orEmpty() }.ifBlank { t(R.string.free) },
                            plainSub = true,
                            value = q.rate?.let { rs(it) },
                            tag =
                                t(
                                    R.string.beds_n_of,
                                    s.maxOfOrNull { a1 ->
                                        s.filter { it.from < a1.to && a1.from < it.to }.sumOf { it.people }
                                    } ?: 0,
                                    q.capacity,
                                ),
                            tagTone = if (s.isEmpty()) Tone.SOFT else Tone.GOOD,
                            onClick = { room = q.id },
                        )
                    }
            }
            if (edit) HotelSheet(b, h, h.id, m) { edit = false }
            if (add) RoomsSheet(b, h, r, m) { add = false }
            room?.let { q -> r.find { it.id == q }?.let { RoomSheet(it, m) { room = null } } }
        }
    }

@Composable
private fun RoomsSheet(b: Books, h: Hotel, have: List<Room>, m: ScreenModel, onClose: () -> Unit) {
    val f =
        rememberForm("rooms${h.id}${have.size}") {
            mapOf(
                "cap" to "2",
                "from" to (b.wedding.startDate?.minusDays(1)?.toString() ?: ""),
                "to" to (b.wedding.endDate ?: b.wedding.startDate)?.plusDays(1)?.toString().orEmpty(),
            )
        }
    val all = roomNumbers(f["no"])
    val new = all.orEmpty().filter { n -> have.none { it.number.equals(n, true) } }
    Sheet(t(R.string.add_rooms), onClose) {
        ClosedNote()
        f.Text("no", t(R.string.room_numbers), hint = "101-112, 204", caps = KeyboardCapitalization.Characters)
        if (all != null) Txt(t(R.string.rooms_new_n, new.size), Wl.type.label, Wl.color.soft)
        Beside(align = Alignment.Top) {
            f.Text("kind", t(R.string.kind), Modifier.weight(1.4f), hint = t(R.string.room_kind_hint))
            f.NumberBox("cap", t(R.string.beds), Modifier.weight(1f))
        }
        f.MoneyBox("rate", t(R.string.price_per_night), hint = t(R.string.not_known))
        Beside(align = Alignment.Top) {
            f.Date("from", t(R.string.from_), Modifier.weight(1f), true)
            f.Date("to", t(R.string.until), Modifier.weight(1f), true)
        }
        f.OtherIssues("no", "rate", "capacity")
        MainButton(
            t(R.string.save),
            {
                val rate = f.or("rate")?.let { f.money("rate") }
                f.issues =
                    listOfNotNull(
                        if (all == null) Issue(Problem.NOT_A_NUMBER, "no")
                        else if (new.isEmpty()) Issue(Problem.DUPLICATE, "no") else null,
                        if (f["rate"].isNotBlank() && rate == null) Issue(Problem.NOT_A_NUMBER, "rate") else null,
                    )
                if (f.issues.isEmpty())
                    m.send(f, { onClose() }) { w, op ->
                        m.registry.saveAll(
                            w,
                            op,
                            new.mapIndexed { i, n ->
                                Room(
                                    newId(),
                                    w,
                                    h.id,
                                    n,
                                    f["kind"].trim(),
                                    f.int("cap") ?: 0,
                                    rate,
                                    f.date("from"),
                                    f.date("to"),
                                    have.size + i,
                                )
                            },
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
private fun RoomSheet(r: Room, m: ScreenModel, onClose: () -> Unit) {
    val f =
        rememberForm(r.id) {
            mapOf(
                "no" to r.number,
                "kind" to r.kind,
                "cap" to r.capacity.toString(),
                "rate" to Form.text(r.rate),
                "from" to (r.from?.toString() ?: ""),
                "to" to (r.to?.toString() ?: ""),
            )
        }
    Sheet(r.number, onClose) {
        ClosedNote()
        Beside(align = Alignment.Top) {
            f.Text("no", t(R.string.number), Modifier.weight(1f))
            f.NumberBox("cap", t(R.string.beds), Modifier.weight(1f))
        }
        f.Text("kind", t(R.string.kind), hint = t(R.string.room_kind_hint))
        f.MoneyBox("rate", t(R.string.price_per_night), hint = t(R.string.not_known))
        Beside(align = Alignment.Top) {
            f.Date("from", t(R.string.from_), Modifier.weight(1f), true)
            f.Date("to", t(R.string.until), Modifier.weight(1f), true)
        }
        f.OtherIssues("number", "capacity", "rate")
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
                            r.copy(
                                number = f["no"].trim(),
                                kind = f["kind"].trim(),
                                capacity = f.int("cap") ?: 0,
                                rate = rate,
                                from = f.date("from"),
                                to = f.date("to"),
                            ),
                        )
                    }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
        LinkText(
            t(R.string.delete),
            { m.send(f, { onClose() }) { w, op -> m.registry.remove(w, "$op:x", r) } },
            tone = Tone.SOFT,
        )
    }
}

/** [arg]: a family to find a room for. */
@Composable
private fun Assignments(arg: String?) =
    WithStays(Scr.S208) { b, x, g ->
        val go = LocalGo.current
        val m = model()
        var open by rememberSaveable {
            mutableStateOf(arg?.let { h -> x.stays.find { it.live && it.householdId == h }?.id ?: "new:$h" })
        }
        val l =
            x.stays
                .filter { it.live && g.household(it.householdId) != null }
                .sortedWith(compareBy({ it.status }, { it.from }, { g.household(it.householdId)?.name }))
        val need = x.withoutRoom(g)
        Page(
            Scr.S208,
            bottom = {
                MainButton(t(R.string.assign_a_room), { open = "new:" }, icon = Sym.Bed, enabled = x.rooms.isNotEmpty())
            },
        ) {
            block {
                Heading(
                    t(R.string.guest_room_assignment_list),
                    note = t(R.string.assignments_note, l.map { it.roomId }.distinct().size, need.size),
                    small = true,
                )
            }
            if (x.rooms.isEmpty())
                block {
                    Empty(Sym.Hotel, t(R.string.no_hotels), t(R.string.no_hotels_note), t(R.string.add_hotel)) {
                        go(Scr.S207)
                    }
                }
            if (need.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.still_without_a_room)) }
                rows(need, { "n" + it.id }) { h ->
                    Line(
                        "${h.name} (${h.seats})",
                        listOfNotNull(
                                h.city.ifBlank { null },
                                if (h.wheelchair) t(R.string.wheelchair) else if (h.elder) t(R.string.elders) else null,
                            )
                            .joinToString(" · "),
                        tag = t(R.string.needs_a_room),
                        tagTone = Tone.WARN,
                        onClick = { if (x.rooms.isNotEmpty()) open = "new:${h.id}" },
                    )
                }
            }
            if (l.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.assigned)) }
                rows(l, { it.id }) { s ->
                    val h = g.household(s.householdId)!!
                    Line(
                        "${h.name} (${s.people})",
                        listOfNotNull(x.hotelOf(s)?.name, x.room(s.roomId)?.number, range(s.from, s.to))
                            .joinToString(" · "),
                        tag =
                            if (s.status == StayStatus.PLANNED && s.from == b.today) t(R.string.arrives_today)
                            else s.status.label(),
                        tagTone = if (s.status == StayStatus.PLANNED && s.from <= b.today) Tone.WARN else s.status.tone,
                        onClick = { open = s.id },
                    )
                }
            }
        }
        open?.let { id ->
            val old = x.stays.find { it.id == id }
            StaySheet(b, x, g, old, if (id.startsWith("new:")) id.drop(4).ifBlank { null } else old?.householdId, m) {
                open = null
            }
        }
    }

@Composable
private fun StaySheet(
    b: Books,
    x: Things,
    g: GuestBook,
    old: Stay?,
    family: String?,
    m: ScreenModel,
    onClose: () -> Unit,
) {
    val first = b.wedding.startDate?.minusDays(1) ?: b.today
    val last = (b.wedding.endDate ?: b.wedding.startDate)?.plusDays(1) ?: b.today.plusDays(1)
    val f =
        rememberForm(old?.id ?: "new$family") {
            mapOf(
                "id" to (old?.id ?: newId()),
                "h" to (family ?: ""),
                "room" to (old?.roomId ?: ""),
                "n" to
                    (old?.people ?: g.household(family)?.let { g.attending(it).takeIf { n -> n > 0 } ?: it.seats } ?: 1)
                        .toString(),
                "from" to (old?.from ?: first).toString(),
                "to" to (old?.to ?: last).toString(),
                "in" to (old?.arriveAt?.toString() ?: ""),
                "out" to (old?.leaveAt?.toString() ?: ""),
                "s" to (old?.status ?: StayStatus.PLANNED).name,
                "note" to (old?.note ?: ""),
            )
        }
    val from = f.date("from")
    val to = f.date("to")
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val rooms =
        if (from != null && to != null && from < to)
            x.hotels
                .flatMap { h -> x.roomsOf(h).map { r -> Triple(h, r, x.free(r, from, to, old?.id)) } }
                .filter { it.third > 0 || it.second.id == old?.roomId }
        else emptyList()
    Sheet(t(R.string.assign_a_room), onClose, scroll = false) {
        SheetForm {
            ClosedNote()
            f.Pick(
                "h",
                t(R.string.family),
                g.households.map {
                    Option(
                        it.id,
                        it.name,
                        listOf(it.city, it.seats.toString()).filter { s -> s.isNotBlank() }.joinToString(" · "),
                    )
                },
            ) { h ->
                g.household(h)?.let { f["n"] = it.seats.toString() }
            }
            Beside(align = Alignment.Top) {
                f.Date("from", t(R.string.from_), Modifier.weight(1f))
                f.Date("to", t(R.string.until), Modifier.weight(1f))
            }
            Beside(align = Alignment.Top) {
                f.Pick(
                    "room",
                    t(R.string.room),
                    rooms.map { (h, r, n) ->
                        Option(
                            r.id,
                            r.number + if (r.kind.isNotBlank()) " · ${r.kind}" else "",
                            h.name + " · " + t(R.string.beds_free_n, n),
                        )
                    },
                    Modifier.weight(1.6f),
                )
                f.NumberBox("n", t(R.string.people), Modifier.weight(1f))
            }
            Beside(align = Alignment.Top) {
                f.Time("in", t(R.string.arrives_at), Modifier.weight(1f))
                f.Time("out", t(R.string.leaves_at), Modifier.weight(1f))
            }
            Chips {
                StayStatus.entries
                    .filter { it != StayStatus.CANCELLED }
                    .forEach { s -> Chip(s.label(), f["s"] == s.name, { f["s"] = s.name }) }
            }
            f.Text("note", t(R.string.note), hint = t(R.string.optional), last = true)
            f.OtherIssues("h", "room", "people", "to", "from")
        }
        f.issue("people")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
        MainButton(
            t(R.string.save),
            {
                f.issues =
                    listOfNotNull(
                        if (f["h"].isBlank()) Issue(Problem.REQUIRED, "h") else null,
                        if (f["room"].isBlank()) Issue(Problem.REQUIRED, "room") else null,
                        if (from == null) Issue(Problem.REQUIRED, "from") else null,
                        if (to == null) Issue(Problem.REQUIRED, "to") else null,
                    )
                if (f.issues.isEmpty())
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
                            (old ?: Stay(f["id"], w, "", "", 1, from!!, to!!)).copy(
                                roomId = f["room"],
                                householdId = f["h"],
                                people = f.int("n") ?: 0,
                                from = from!!,
                                to = to!!,
                                arriveAt = f.time("in"),
                                leaveAt = f.time("out"),
                                status = f.enum("s", StayStatus.PLANNED),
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
                t(R.string.room_not_needed),
                {
                    m.send(f, { onClose() }) { w, op ->
                        m.registry.save(w, "$op:x", old.copy(status = StayStatus.CANCELLED))
                    }
                },
                tone = Tone.SOFT,
            )
    }
}

private val SLOTS =
    ListSpec(
        "slots",
        R.string.extra_hours,
        listOf(
            field(TITLE, R.string.room_and_reason, true),
            field(DATE, R.string.date),
            field(TIME, R.string.time),
            field(HOUSEHOLD, R.string.family),
            field(AMOUNT, R.string.extra_charge),
        ),
        listOf(
            ListState("asked", R.string.asked, Tone.WARN),
            ListState("ok", R.string.approved, Tone.GOOD, true),
            ListState("free", R.string.waived, Tone.GOOD, true),
            ListState("no", R.string.declined, Tone.BAD, true),
        ),
        category = "stay",
    )

/** Whoever comes before the hotel's check-in time or stays beyond check-out is found without being entered again. */
@Composable
private fun ExtraHours() =
    WithStays(Scr.S209) { b, x, g ->
        val go = LocalGo.current
        val out =
            x.stays.filter { s ->
                s.live &&
                    g.household(s.householdId) != null &&
                    x.hotelOf(s)?.let { h ->
                        (s.arriveAt != null && h.checkIn != null && s.arriveAt!! < h.checkIn) ||
                            (s.leaveAt != null && h.checkOut != null && s.leaveAt!! > h.checkOut)
                    } == true
            }
        RegisterPage(
            Scr.S209,
            SLOTS,
            t(R.string.extra_slot_surcharge),
            t(R.string.slots_empty),
            Sym.Schedule,
            head = { l ->
                Head(
                    rs(l.filter { it.state != "no" && it.state != "free" }.sumMoney { it.amount ?: Money.ZERO }),
                    null,
                    t(R.string.slots_note, out.size),
                )
            },
            before = {
                if (out.isNotEmpty()) {
                    block(gap = 8) { SectionTitle(t(R.string.outside_hotel_hours)) }
                    rows(out, { "o" + it.id }) { s ->
                        val h = x.hotelOf(s)!!
                        Line(
                            g.household(s.householdId)!!.name,
                            listOfNotNull(x.room(s.roomId)?.number, h.name).joinToString(" · "),
                            plainSub = true,
                            value =
                                listOfNotNull(
                                        s.arriveAt
                                            ?.takeIf { a -> h.checkIn?.let { a < it } == true }
                                            ?.let { t(R.string.in_at, clock(it)) },
                                        s.leaveAt
                                            ?.takeIf { a -> h.checkOut?.let { a > it } == true }
                                            ?.let { t(R.string.out_at, clock(it)) },
                                    )
                                    .joinToString("\n"),
                            valueTone = Tone.WARN,
                            onClick = { go(Scr.S208, s.householdId) },
                        )
                    }
                }
            },
        )
    }

private val KITS =
    ListSpec(
        "kits",
        R.string.welcome_kit,
        listOf(
            field(TITLE, R.string.what_is_in_it, true),
            field(COUNT, R.string.how_many),
            field(DETAIL, R.string.note),
            field(AMOUNT, R.string.cost_of_all),
        ),
        listOf(
            ListState("planned", R.string.planned, Tone.WARN),
            ListState("ready", R.string.ready, Tone.INFO),
            ListState("placed", R.string.placed, Tone.GOOD, true),
        ),
        category = "stay",
    )

@Composable
private fun WelcomeKits() =
    WithStays(Scr.S210) { b, x, g ->
        val m = model()
        val l = x.stays.filter { it.live && g.household(it.householdId) != null }
        var edit by rememberSaveable { mutableStateOf<String?>(null) }
        RegisterPage(
            Scr.S210,
            KITS,
            t(R.string.welcome_kits),
            t(R.string.kits_empty),
            Sym.CardGiftcard,
            title = t(R.string.room_welcome_kit_and_minibar_rules),
            head = { Head("", null, t(R.string.kits_note, l.count { it.kitPlaced }, l.size)) },
            after = {
                if (l.isNotEmpty()) {
                    block(gap = 8) { SectionTitle(t(R.string.kit_in_the_room)) }
                    rows(l, { "s" + it.id }) { s ->
                        CheckLine(
                            g.household(s.householdId)!!.name,
                            s.kitPlaced,
                            { on -> m.send { w, op -> m.registry.save(w, op, s.copy(kitPlaced = on)) } },
                            listOfNotNull(x.hotelOf(s)?.name, x.room(s.roomId)?.number).joinToString(" · "),
                        )
                    }
                }
                if (x.hotels.isNotEmpty()) {
                    block(gap = 8) { SectionTitle(t(R.string.who_pays_what)) }
                    rows(x.hotels, { "h" + it.id }) { h ->
                        Line(
                            h.name,
                            h.rules.ifBlank { t(R.string.no_rules_yet) },
                            plainSub = true,
                            onClick = { edit = h.id },
                        )
                    }
                }
                block { m.Refusal() }
            },
        )
        edit?.let { id -> x.hotels.find { it.id == id }?.let { h -> HotelSheet(b, h, h.id, m) { edit = null } } }
    }

@Composable
private fun DepositsAndCheckout() =
    WithStays(Scr.S218) { b, x, g ->
        val go = LocalGo.current
        val m = model()
        val ids = x.hotels.mapNotNull { it.vendorId }
        val l =
            b.deposits.filter {
                it.deposit.status == EntryStatus.ACTIVE &&
                    (it.deposit.vendorId in ids ||
                        (it.deposit.vendorId == null && x.hotels.any { h -> it.deposit.title.contains(h.name, true) }))
            }
        val due =
            x.stays
                .filter {
                    it.status == StayStatus.CHECKED_IN &&
                        it.to <= b.today.plusDays(1) &&
                        g.household(it.householdId) != null
                }
                .sortedBy { it.to }
        Page(Scr.S218, bottom = { MainButton(t(R.string.open_deposits), { go(Scr.S104) }, icon = Sym.KeyOff) }) {
            block {
                Figure(
                    t(R.string.refundable_deposits_held),
                    rs(l.sumMoney { it.held }),
                    t(R.string.hotel_deposits_note),
                )
            }
            if (l.isEmpty())
                block {
                    Empty(Sym.KeyOff, t(R.string.no_deposits), t(R.string.no_hotel_deposits_note), actionIcon = null)
                }
            else
                rows(l, { it.deposit.id }) { d ->
                    Line(
                        d.deposit.title,
                        listOfNotNull(
                                t(R.string.paid_amount, rs(d.deposit.amount)),
                                d.kept.takeIf { it.isPositive }?.let { t(R.string.kept_amount, rs(it)) },
                                d.deposit.refundDue?.let { t(R.string.refund_due_on, dayMonth(it)) },
                            )
                            .joinToString(" · "),
                        value = rs(d.held),
                        tag = t(if (d.held.isZero) R.string.returned else R.string.open_),
                        tagTone = if (d.held.isZero) Tone.GOOD else Tone.WARN,
                        onClick = { go(Scr.S104) },
                    )
                }
            block(gap = 8) { SectionTitle(t(R.string.leaving_now)) }
            if (due.isEmpty()) block { Note(t(R.string.nobody_leaving)) }
            else
                rows(due, { "o" + it.id }) { s ->
                    Line(
                        g.household(s.householdId)!!.name,
                        listOfNotNull(
                                x.hotelOf(s)?.name,
                                x.room(s.roomId)?.number,
                                dayMonth(s.to),
                                s.leaveAt?.let { clock(it) },
                            )
                            .joinToString(" · "),
                        trailing = {
                            SmallButton(
                                t(R.string.checked_out),
                                { m.send { w, op -> m.registry.save(w, op, s.copy(status = StayStatus.CHECKED_OUT)) } },
                                kind = Kind.OUTLINE,
                            )
                        },
                    )
                }
            block { m.Refusal() }
        }
    }

private val LOST =
    ListSpec(
        "lost",
        R.string.found_item,
        listOf(
            field(TITLE, R.string.what_was_found, true),
            field(DETAIL, R.string.where_found),
            field(PERSON, R.string.belongs_to),
            field(PHONE, R.string.phone),
            field(DATE, R.string.date),
        ),
        listOf(
            ListState("here", R.string.kept_here, Tone.WARN),
            ListState("sent", R.string.on_the_way_back, Tone.INFO),
            ListState("back", R.string.returned, Tone.GOOD, true),
        ),
    )

@Composable
private fun LostAndFound() {
    val b = books()
    RegisterPage(
        Scr.S219,
        LOST,
        t(R.string.lost_and_found),
        t(R.string.lost_empty),
        Sym.Luggage,
        title = t(R.string.lost_and_found_luggage_desk),
        head = { l -> Head("", null, t(R.string.lost_note, l.size, l.count { LOST.isDone(it) })) },
        preset = { it.copy(date = b?.today) },
    )
}

@Composable
private fun Summary() =
    WithStays(Scr.S220) { b, x, _ ->
        val go = LocalGo.current
        val s = b.stayLine()
        val v = b.travelLine()
        val claims =
            plans()?.list(CLAIMS.name).orEmpty().filter { it.expenseId != null }.sumMoney { it.amount ?: Money.ZERO }
        val total = listOfNotNull(s, v).sumMoney { it.sum.actual }
        val due = listOfNotNull(s, v).sumMoney { it.sum.due }
        Page(Scr.S220, bottom = { MainButton(t(R.string.export), { go(Scr.S284, "stay") }, icon = Sym.Download) }) {
            block {
                Figure(
                    t(R.string.final_stay_and_fleet_ledger),
                    rs(total),
                    t(
                        R.string.stay_summary_note,
                        x.rooms.size,
                        x.vehicles.size,
                        x.trips.count { it.kind == TripKind.PICKUP && it.status == TripStatus.DONE },
                    ),
                )
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.hotels_and_rooms),
                            value = rs(s?.sum?.actual ?: Money.ZERO),
                            onClick = s?.let { c -> { go(Scr.S062, c.category.id) } },
                        )
                    },
                    {
                        Line(
                            t(R.string.vehicles_and_trips),
                            value = rs((v?.sum?.actual ?: Money.ZERO) - claims),
                            onClick = v?.let { c -> { go(Scr.S062, c.category.id) } },
                        )
                    },
                    { Line(t(R.string.outstation_travel_claims), value = rs(claims), onClick = { go(Scr.S217) }) },
                    {
                        Line(
                            t(R.string.still_due),
                            value = rs(due),
                            valueTone = if (due.isPositive) Tone.WARN else Tone.GOOD,
                        )
                    },
                )
            }
            val open = listOfNotNull(s, v).sumMoney { it.committed }
            if (open.isPositive) block { Note(t(R.string.agreed_but_not_billed, rs(open)), Sym.Info, Tone.INFO) }
        }
    }
