package com.wedledger.feature.guests

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.wedledger.core.data.newId
import com.wedledger.core.data.reading
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun Screens.guests() {
    screen(Scr.S141) { Dashboard() }
    screen(Scr.S142) { Directory(it) }
    screen(Scr.S143) { HouseholdForm(Scr.S143, null, it) }
    screen(Scr.S144) { Profile(it) }
    screen(Scr.S145) { HouseholdForm(Scr.S145, it, null) }
    screen(Scr.S146) { Circles() }
    screen(Scr.S147) { Priority() }
    screen(Scr.S148) { ByCeremony() }
    screen(Scr.S149) { Answers(it) }
    screen(Scr.S150) { FollowUps() }
    screen(Scr.S157) { Diets() }
    screen(Scr.S161) { Heads() }
    screen(Scr.S164) { ImportList(it) }
    screen(Scr.S165) { Summary() }
    invitations()
    arrivals()
}

internal fun code(h: Household) = "HH-%03d".format(java.util.Locale.ROOT, h.number)

@Composable
internal fun Rsvp.label() =
    t(
        when (this) {
            Rsvp.YES -> R.string.coming
            Rsvp.NO -> R.string.not_coming
            Rsvp.MAYBE -> R.string.maybe
            Rsvp.PENDING -> R.string.no_answer
        }
    )

internal fun Rsvp.tone() =
    when (this) {
        Rsvp.YES -> Tone.GOOD
        Rsvp.NO -> Tone.SOFT
        else -> Tone.WARN
    }

@Composable
internal fun Diet?.label() =
    t(
        when (this) {
            Diet.VEG -> R.string.vegetarian
            Diet.NON_VEG -> R.string.non_vegetarian
            Diet.HALAL -> R.string.halal
            Diet.JAIN -> R.string.jain
            Diet.VEGAN -> R.string.vegan
            Diet.EGG -> R.string.with_egg
            Diet.OTHER -> R.string.other
            null -> R.string.not_asked_yet
        }
    )

@Composable
internal fun AgeGroup.label() =
    t(
        when (this) {
            AgeGroup.ADULT -> R.string.adult
            AgeGroup.CHILD -> R.string.child
            AgeGroup.INFANT -> R.string.infant
        }
    )

@Composable
internal fun HouseholdLine(g: GuestBook, h: Household, onClick: () -> Unit) {
    val a = g.answer(h)
    val n = g.attending(h)
    Line(
        "${h.name} (${h.seats})",
        listOfNotNull(h.city.ifBlank { null }, h.circle.ifBlank { null }, h.side.label()).joinToString(" · "),
        tag = if (a == Rsvp.YES) t(R.string.yes_n, n) else a.label(),
        tagTone = a.tone(),
        onClick = onClick,
    )
}

@Composable
private fun NoGuests(go: Go) =
    Empty(
        Sym.Group,
        t(R.string.no_guests_yet),
        t(R.string.no_guests_note),
        t(R.string.add_guest_or_household),
        Sym.PersonAdd,
    ) {
        go(Scr.S143)
    }

@Composable
private fun Dashboard() {
    val go = LocalGo.current
    val g = guests() ?: return Loading(Scr.S141)
    Page(
        Scr.S141,
        bottom = { MainButton(t(R.string.add_guest_or_household), { go(Scr.S143) }, icon = Sym.PersonAdd) },
    ) {
        block {
            Figure(
                t(R.string.guest_overview),
                g.attending.toString(),
                t(
                    R.string.invited_note,
                    g.invited,
                    g.households.count { g.invites(it).isNotEmpty() },
                    g.waiting.sumOf { it.seats },
                ),
                unit = t(R.string.confirmed),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tag(t(R.string.answered_share, share(g.answeredBp)), Tone.GOOD)
                    Tag(t(R.string.vip_n, g.vip.sumOf { it.seats }))
                }
            }
        }
        if (g.households.isEmpty()) block { NoGuests(go) }
        rows(
            listOf(
                Triple(
                    Triple(Sym.Group, R.string.guest_directory_and_search, Scr.S142),
                    R.string.households_n,
                    g.households.size,
                ),
                Triple(
                    Triple(Sym.EventSeat, R.string.ceremony_wise_allocation, Scr.S148),
                    R.string.ceremonies_n,
                    g.ceremonies.size,
                ),
                Triple(
                    Triple(Sym.MarkEmailRead, R.string.rsvp_tracking_and_follow_ups, Scr.S149),
                    R.string.waiting_n,
                    g.waiting.sumOf { it.seats },
                ),
                Triple(
                    Triple(Sym.Mail, R.string.invitations, Scr.S151),
                    R.string.households_n,
                    g.households.count { g.sent(it).isNotEmpty() },
                ),
                Triple(Triple(Sym.TableRestaurant, R.string.seating_and_tables, Scr.S156), null, 0),
                Triple(Triple(Sym.Restaurant, R.string.dietary_needs, Scr.S157), null, 0),
                Triple(Triple(Sym.Star, R.string.vip_and_elder_priority_list, Scr.S147), null, 0),
                Triple(Triple(Sym.Groups, R.string.circles_and_sides, Scr.S146), null, 0),
                Triple(Triple(Sym.ChildCare, R.string.adults_and_children, Scr.S161), null, 0),
                Triple(Triple(Sym.FlightLand, R.string.outstation_arrivals, Scr.S158), null, 0),
                Triple(Triple(Sym.CardGiftcard, R.string.welcome_hampers, Scr.S159), null, 0),
                Triple(Triple(Sym.QrCodeScanner, R.string.check_in_at_the_gate, Scr.S160), null, 0),
                Triple(Triple(Sym.Favorite, R.string.thank_you_notes, Scr.S162), null, 0),
                Triple(Triple(Sym.PhotoLibrary, R.string.photo_sharing, Scr.S163), null, 0),
                Triple(Triple(Sym.UploadFile, R.string.import_a_guest_list, Scr.S164), null, 0),
                Triple(Triple(Sym.Summarize, R.string.guest_summary, Scr.S165), null, 0),
            ),
            { it.first.third },
        ) { (x, sub, n) ->
            Line(
                t(x.second),
                sub?.let { t(it, n) },
                icon = x.first,
                iconTone = Tone.SOFT,
                arrow = true,
                onClick = { go(x.third) },
            )
        }
    }
}

/** [arg]: s: a side, r: an answer, c: a circle. */
@Composable
private fun Directory(arg: String?) {
    val go = LocalGo.current
    val g = guests() ?: return Loading(Scr.S142)
    val f =
        rememberForm("find") {
            mapOf(
                "side" to (arg?.takeIf { it.startsWith("s:") }?.drop(2) ?: ""),
                "r" to (arg?.takeIf { it.startsWith("r:") }?.drop(2) ?: ""),
            )
        }
    val circle = arg?.takeIf { it.startsWith("c:") }?.drop(2)
    val q = f["q"].trim()
    val l =
        remember(g, q, f["side"], f["r"], circle) {
            g.households.filter { h ->
                (circle == null || h.circle == circle) &&
                    (f["side"].isBlank() || h.side.name == f["side"]) &&
                    (f["r"].isBlank() || g.answer(h).name == f["r"]) &&
                    (q.isEmpty() ||
                        listOf(h.name, h.city, h.circle, h.phone, code(h)).any { it.contains(q, true) } ||
                        g.people(h).any { it.name.contains(q, true) })
            }
        }
    val sides = g.households.map { it.side }.distinct()
    Page(
        Scr.S142,
        bottom = { MainButton(t(R.string.add_guest_or_household), { go(Scr.S143) }, icon = Sym.PersonAdd) },
    ) {
        block(gap = 12) {
            f.Text(
                "q",
                null,
                hint = t(R.string.search_household_city_or_side),
                caps = KeyboardCapitalization.None,
                last = true,
            )
        }
        block {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                Chip(
                    t(R.string.all_count, g.households.size),
                    f["side"].isBlank() && f["r"].isBlank(),
                    {
                        f["side"] = ""
                        f["r"] = ""
                    },
                )
                if (sides.size > 1)
                    sides.forEach { s ->
                        Chip(s.label(), f["side"] == s.name, { f["side"] = if (f["side"] == s.name) "" else s.name })
                    }
                Rsvp.entries.forEach { r ->
                    Chip(r.label(), f["r"] == r.name, { f["r"] = if (f["r"] == r.name) "" else r.name })
                }
            }
        }
        if (circle != null) block { Tag(circle) }
        if (g.doubles.isNotEmpty() && q.isEmpty())
            block {
                Note(
                    t(R.string.doubles_found, g.doubles.size),
                    Sym.ContentCopy,
                    Tone.WARN,
                    action = { SmallButton(t(R.string.check), { go(Scr.S164, "doubles") }) },
                )
            }
        if (g.households.isEmpty()) block { NoGuests(go) }
        else if (l.isEmpty())
            block {
                Empty(
                    Sym.SearchOff,
                    t(R.string.no_matches),
                    t(R.string.no_matches_note),
                    t(R.string.clear_filters),
                    Sym.Close,
                ) {
                    f["q"] = ""
                    f["side"] = ""
                    f["r"] = ""
                }
            }
        else rows(l, { it.id }) { HouseholdLine(g, it) { go(Scr.S144, it.id) } }
    }
}

/** [ceremony]: opened from a ceremony, the family is invited to that one. */
@Composable
private fun HouseholdForm(scr: Scr, id: String?, ceremony: String?) {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(scr)
    val g = guests() ?: return Loading(scr)
    val old = g.household(id)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val people = old?.let(g::people).orEmpty()
    val asked = old?.let(g::invites).orEmpty()
    val f =
        rememberForm(id ?: ceremony) {
            mapOf(
                "id" to (old?.id ?: newId()),
                "name" to (old?.name ?: ""),
                "seats" to (old?.seats ?: 2).toString(),
                "side" to (old?.side ?: b.wedding.mode.defaultSide).name,
                "phone" to (old?.phone ?: ""),
                "city" to (old?.city ?: ""),
                "address" to (old?.address ?: ""),
                "circle" to (old?.circle ?: ""),
                "vip" to if (old?.vip == true) "1" else "0",
                "elder" to if (old?.elder == true) "1" else "0",
                "chair" to if (old?.wheelchair == true) "1" else "0",
                "away" to if (old?.outstation == true) "1" else "0",
                "note" to (old?.note ?: ""),
                "n" to people.size.toString(),
            ) +
                g.ceremonies.associate { c ->
                    "y:${c.id}" to
                        if (
                            if (old == null) ceremony == null || ceremony == c.id
                            else asked.any { it.ceremonyId == c.id }
                        )
                            "1"
                        else "0"
                } +
                people.flatMapIndexed { i, p ->
                    listOf(
                        "p$i" to p.name,
                        "a$i" to p.age.name,
                        "d$i" to (p.diet?.name ?: ""),
                        "x$i" to p.allergy,
                        "o$i" to if (p.plusOne) "1" else "0",
                    )
                }
        }
    var more by rememberSaveable { mutableStateOf(old != null) }
    val n = f.int("n") ?: 0
    val seats = f.int("seats") ?: 1
    val circles = g.households.map { it.circle }.filter { it.isNotBlank() }.distinct()
    Page(
        scr,
        bottom = {
            MainButton(
                t(if (old == null) R.string.save_household else R.string.save_changes),
                {
                    m.send(
                        f,
                        { x ->
                            shell.say(saved)
                            if (old == null) go.instead(Scr.S144, x) else go.back()
                        },
                    ) { w, op ->
                        m.registry.saveHousehold(
                            w,
                            op,
                            (old ?: Household(f["id"], w, b.wedding.mode.defaultSide, 0, "")).copy(
                                side = f.enum("side", b.wedding.mode.defaultSide),
                                name = f["name"],
                                seats = f.int("seats") ?: 0,
                                phone = f["phone"].trim(),
                                city = f["city"].trim(),
                                address = f["address"].trim(),
                                circle = f["circle"].trim(),
                                vip = f.flag("vip"),
                                elder = f.flag("elder"),
                                wheelchair = f.flag("chair"),
                                outstation = f.flag("away"),
                                note = f["note"].trim(),
                            ),
                            (0 until n).map {
                                Guest(
                                    newId(),
                                    w,
                                    f["id"],
                                    f["p$it"].trim(),
                                    f.enum("a$it", AgeGroup.ADULT),
                                    Diet.entries.find { d -> d.name == f["d$it"] },
                                    f["x$it"].trim(),
                                    f.flag("o$it"),
                                )
                            },
                            g.ceremonies.filter { f.flag("y:${it.id}") }.map { it.id }.toSet(),
                        )
                    }
                },
                icon = Sym.Save,
                busy = m.busy,
            )
        },
    ) {
        block { ClosedNote() }
        block {
            Panel(gap = 12.dp) {
                Caps(if (old == null) t(R.string.new_household) else t(R.string.update_named, code(old)))
                f.Text("name", t(R.string.primary_guest_family_name), caps = KeyboardCapitalization.Words)
                Beside(align = Alignment.Top) {
                    f.NumberBox("seats", t(R.string.seats), Modifier.weight(1f))
                    if (b.wedding.mode == Mode.BOTH)
                        f.Pick(
                            "side",
                            t(R.string.family_side),
                            listOf(Side.GROOM, Side.BRIDE, Side.SHARED).map {
                                Option(it.name, if (it == Side.SHARED) t(R.string.mutual) else it.label())
                            },
                            Modifier.weight(1f),
                        )
                }
                f.Phone("phone", t(R.string.whatsapp_phone))
                f.Text("city", t(R.string.city), hint = t(R.string.optional), caps = KeyboardCapitalization.Words)
            }
        }
        if (g.ceremonies.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.invited_to)) }
            rows(g.ceremonies, { it.id }) { c ->
                SwitchLine(
                    c.label(),
                    f.flag("y:${c.id}"),
                    { f["y:${c.id}"] = it },
                    dayMonth(c.date).takeIf { c.date != null },
                )
            }
        }
        if (!more) block { LinkText(t(R.string.more_details), { more = true }) }
        else {
            block {
                Rows(
                    { f.Toggle("vip", t(R.string.vip)) },
                    { f.Toggle("elder", t(R.string.elder_priority)) },
                    { f.Toggle("chair", t(R.string.wheelchair)) },
                    { f.Toggle("away", t(R.string.comes_from_outside), t(R.string.comes_from_outside_note)) },
                )
            }
            block {
                Panel(gap = 12.dp) {
                    f.Text("circle", t(R.string.circle), hint = t(R.string.circle_hint))
                    if (circles.isNotEmpty())
                        Chips { circles.take(8).forEach { c -> Chip(c, f["circle"] == c, { f["circle"] = c }) } }
                    f.Text("address", t(R.string.address), lines = 2, hint = t(R.string.optional))
                    f.Text("note", t(R.string.note), lines = 2)
                }
            }
            block(gap = 8) { SectionTitle(t(R.string.people_by_name)) }
            block { Txt(t(R.string.people_note), Wl.type.label, Wl.color.soft) }
            for (i in 0 until n) block(key = "p$i", gap = 8) {
                Panel(gap = 8.dp, padding = PaddingValues(12.dp)) {
                    f.Text("p$i", null, hint = t(R.string.person_n, i + 1), caps = KeyboardCapitalization.Words)
                    Beside(align = Alignment.Top) {
                        f.Pick("a$i", null, AgeGroup.entries.map { Option(it.name, it.label()) }, Modifier.weight(1f))
                        f.Pick(
                            "d$i",
                            null,
                            Diet.entries.map { Option(it.name, it.label()) },
                            Modifier.weight(1f),
                            none = t(R.string.not_asked_yet),
                        )
                    }
                    f.Text("x$i", null, hint = t(R.string.allergy_hint))
                    Chips { Chip(t(R.string.plus_one), f.flag("o$i"), { f["o$i"] = !f.flag("o$i") }) }
                }
            }
            block {
                Row {
                    if (n < seats) LinkText(t(R.string.add_a_person), { f["n"] = (n + 1).toString() })
                    if (n > 0) LinkText(t(R.string.one_less), { f["n"] = (n - 1).toString() }, tone = Tone.SOFT)
                }
            }
        }
        block { f.OtherIssues("name", "seats", "phone") }
        if (old != null)
            block {
                val ask =
                    rememberAsk(t(R.string.remove_household), old.name, t(R.string.delete), true) {
                        m.send(null, { go(Scr.S142) }) { w, op -> m.registry.remove(w, op, old) }
                    }
                LinkText(t(R.string.remove_household), ask, tone = Tone.SOFT)
            }
    }
}

@Composable
private fun Profile(id: String?) {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S144)
    val g = guests() ?: return Loading(Scr.S144)
    val th = things()
    val h = g.household(id) ?: g.households.firstOrNull() ?: return Page(Scr.S144) { block { NoGuests(go) } }
    val inv = g.invites(h)
    val r = g.answer(h)
    val stay = th?.stays?.firstOrNull { it.householdId == h.id && it.status != StayStatus.CANCELLED }
    val room = stay?.let { s -> th.rooms.find { it.id == s.roomId } }
    val trip = th?.trips?.firstOrNull { it.householdId == h.id && it.status != TripStatus.CANCELLED }
    val people = g.people(h)
    val gifts = b.gifts.filter { it.householdId == h.id }
    var ask by rememberSaveable { mutableStateOf<String?>(null) }
    Page(Scr.S144, bottom = { MainButton(t(R.string.edit_guest_details), { go(Scr.S145, h.id) }, icon = Sym.Edit) }) {
        block {
            Panel {
                Beside(gap = 0.dp) {
                    Caps(code(h) + " · " + h.side.label(), Modifier.weight(1f))
                    Tag(r.label(), r.tone())
                }
                Txt(h.name, Wl.type.headlineS)
                Txt(
                    listOfNotNull(
                            h.city.ifBlank { null },
                            t(R.string.seats_n, h.seats),
                            room?.let { t(R.string.room_n, it.number) },
                            h.circle.ifBlank { null },
                        )
                        .joinToString(" · "),
                    Wl.type.body,
                    Wl.color.soft,
                )
                if (h.vip || h.elder || h.wheelchair)
                    Chips {
                        if (h.vip) Tag(t(R.string.vip), Tone.WARN)
                        if (h.elder) Tag(t(R.string.elder_priority))
                        if (h.wheelchair) Tag(t(R.string.wheelchair), Tone.INFO)
                    }
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.invited_ceremonies) + " " + inv.size + " / " + g.ceremonies.size) }
        if (inv.isEmpty()) block { Note(t(R.string.not_invited_yet)) }
        else
            rows(inv, { it.id }) { i ->
                Line(
                    g.ceremony(i.ceremonyId).label(),
                    if (i.rsvp == Rsvp.YES) t(R.string.people_of_seats, i.attending ?: i.seats, i.seats)
                    else t(R.string.seats_n, i.seats),
                    plainSub = true,
                    tag = i.rsvp.label(),
                    tagTone = i.rsvp.tone(),
                    onClick = { ask = i.id },
                )
            }
        block {
            Rows(
                {
                    Fact(
                        t(R.string.room),
                        room?.let { x ->
                            x.number + (th.hotels.find { it.id == x.hotelId }?.let { " · " + it.name } ?: "")
                        },
                        mono = false,
                        onClick = { go(Scr.S208, h.id) },
                    )
                },
                {
                    Fact(
                        t(R.string.pickup),
                        trip?.let { dayMonth(it.date) + (it.time?.let { x -> " " + clock(x) } ?: "") },
                        mono = false,
                        onClick = { go(Scr.S158, h.id) },
                    )
                },
                if (gifts.isNotEmpty()) ({ Fact(t(R.string.gifts), gifts.size.toString(), onClick = { go(Scr.S222) }) })
                else null,
                if (h.note.isNotBlank()) ({ Fact(t(R.string.note), h.note, mono = false) }) else null,
            )
        }
        if (people.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.people)) }
            rows(people, { "p" + it.id }) { p ->
                Line(
                    p.name.ifBlank { p.age.label() },
                    listOfNotNull(
                            p.age.label(),
                            p.diet?.let { it.label() },
                            if (p.plusOne) t(R.string.plus_one) else null,
                        )
                        .joinToString(" · "),
                    plainSub = true,
                    tag = p.allergy.ifBlank { null },
                    tagTone = Tone.WARN,
                )
            }
        }
        if (h.phone.isNotBlank())
            block {
                Rows(
                    {
                        Line(
                            h.phone,
                            t(R.string.call),
                            icon = Sym.Call,
                            plainSub = true,
                            arrow = true,
                            onClick = { a.dial(h.phone) },
                        )
                    },
                    {
                        Line(
                            "WhatsApp",
                            t(R.string.write_a_message),
                            icon = Sym.Send,
                            plainSub = true,
                            arrow = true,
                            onClick = { a.whatsApp(h.phone, "") },
                        )
                    },
                    {
                        Line(t(R.string.entry_pass), icon = Sym.QrCode2, arrow = true, onClick = { go(Scr.S155, h.id) })
                    },
                )
            }
    }
    ask?.let { x -> inv.find { it.id == x }?.let { AnswerSheet(g, it, m) { ask = null } } }
}

@Composable
internal fun AnswerSheet(g: GuestBook, i: Invite, m: ScreenModel, onClose: () -> Unit) {
    val h = g.household(i.householdId)
    val f = rememberForm(i.id) { mapOf("r" to i.rsvp.name, "n" to (i.attending ?: i.seats).toString()) }
    val yes = f["r"] == Rsvp.YES.name
    Sheet("${h?.name.orEmpty()} · ${g.ceremony(i.ceremonyId).label()}", onClose) {
        Chips { Rsvp.entries.forEach { r -> Chip(r.label(), f["r"] == r.name, { f["r"] = r.name }) } }
        if (yes)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val n = f.int("n") ?: i.seats
                RoundButton(
                    Sym.Remove,
                    t(R.string.decrease),
                    felt(HapticFeedbackType.SegmentTick) { if (n > 1) f["n"] = (n - 1).toString() },
                )
                Txt(t(R.string.people_of_seats, n, i.seats), Wl.type.title)
                RoundButton(
                    Sym.Add,
                    t(R.string.increase),
                    felt(HapticFeedbackType.SegmentTick) { if (n < i.seats) f["n"] = (n + 1).toString() },
                )
            }
        f.OtherIssues()
        MainButton(
            t(R.string.save),
            {
                m.send(f, { onClose() }) { w, op ->
                    m.registry.answer(w, op, i.id, f.enum("r", Rsvp.PENDING), f.int("n"))
                }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
    }
}

@Composable
private fun Circles() {
    val go = LocalGo.current
    val g = guests() ?: return Loading(Scr.S146)
    val sides = g.households.groupBy { it.side }.toList()
    val circles =
        g.households
            .filter { it.circle.isNotBlank() }
            .groupBy { it.circle }
            .toList()
            .sortedByDescending { x -> x.second.sumOf { it.seats } }
    Page(Scr.S146) {
        block {
            Figure(
                t(R.string.circles_and_sides),
                (circles.size + sides.size).toString(),
                t(R.string.circles_note),
                unit = t(R.string.guest_groups),
            )
        }
        if (g.households.isEmpty()) block { NoGuests(go) }
        rows(sides, { it.first.name }) { (s, l) ->
            Line(
                s.label(),
                t(R.string.households_guests, l.size, l.sumOf { it.seats }),
                value = l.sumOf { it.seats }.toString(),
                onClick = { go(Scr.S142, "s:${s.name}") },
            )
        }
        if (circles.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.circles)) }
            rows(circles, { "c" + it.first }) { (c, l) ->
                Line(
                    c,
                    t(R.string.households_guests, l.size, l.sumOf { it.seats }),
                    value = l.sumOf { it.seats }.toString(),
                    onClick = { go(Scr.S142, "c:$c") },
                )
            }
        }
    }
}

@Composable
private fun Priority() {
    val go = LocalGo.current
    val g = guests() ?: return Loading(Scr.S147)
    val th = things()
    val l = g.vip
    Page(Scr.S147) {
        block {
            Figure(
                t(R.string.hospitality_priority),
                l.sumOf { it.seats }.toString(),
                t(R.string.ground_floor_suites_front_row_seating_and_dedicated_escorts),
                unit = t(R.string.vip_and_elders),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Star,
                    t(R.string.no_vip),
                    t(R.string.no_vip_note),
                    t(R.string.guest_directory_and_search),
                    null,
                ) {
                    go(Scr.S142)
                }
            }
        else
            rows(l, { it.id }) { h ->
                val s = th?.stays?.firstOrNull { it.householdId == h.id && it.status != StayStatus.CANCELLED }
                val room = s?.let { x -> th.rooms.find { it.id == x.roomId } }
                val car = th?.trips?.any { it.householdId == h.id && it.vehicleId != null } == true
                Line(
                    "${h.name} (${h.seats})",
                    listOfNotNull(
                            room?.let { t(R.string.room_n, it.number) },
                            if (h.wheelchair) t(R.string.wheelchair) else null,
                            if (car) t(R.string.car_arranged) else null,
                        )
                        .joinToString(" · ")
                        .ifBlank { h.city },
                    tag = if (h.vip) t(R.string.vip) else t(R.string.elder_priority),
                    tagTone = if (h.vip) Tone.WARN else Tone.SOFT,
                    onClick = { go(Scr.S144, h.id) },
                )
            }
    }
}

@Composable
private fun ByCeremony() {
    val go = LocalGo.current
    val g = guests() ?: return Loading(Scr.S148)
    Page(Scr.S148) {
        block {
            Figure(
                t(R.string.capacity_vs_invites),
                g.ceremonies.size.toString(),
                t(R.string.control_per_event_headcount_and_intimate_vs_grand_invite),
                unit = t(R.string.ceremonies),
            )
        }
        if (g.ceremonies.isEmpty())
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
            rows(g.byCeremony, { it.ceremony.id }) { x ->
                val c = x.ceremony
                val over = c.capacity != null && x.invited > c.capacity!!
                Line(
                    c.label(),
                    listOfNotNull(c.capacity?.let { t(R.string.cap_n, it) }, c.venue.ifBlank { null })
                        .joinToString(" · "),
                    value = "${x.invited}" + (c.capacity?.let { " / $it" } ?: ""),
                    valueTone = if (over) Tone.BAD else Tone.PLAIN,
                    tag = if (over) t(R.string.too_many) else null,
                    tagTone = Tone.BAD,
                    onClick = { go(Scr.S051, c.id) },
                )
            }
    }
}

@Composable
private fun Answers(id: String?) {
    val go = LocalGo.current
    val m = model()
    val g = guests() ?: return Loading(Scr.S149)
    var c by rememberSaveable { mutableStateOf(id.orEmpty()) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val x = g.byCeremony.find { it.ceremony.id == c }
    val yes = x?.attending ?: g.attending
    val wait = x?.waiting ?: g.waiting.sumOf { it.seats }
    val no = x?.declined ?: g.declined.sumOf { it.seats }
    val inv =
        g.invites
            .filter { c.isBlank() || it.ceremonyId == c }
            .filter { it.rsvp == Rsvp.PENDING || it.rsvp == Rsvp.MAYBE }
    Page(
        Scr.S149,
        bottom = { MainButton(t(R.string.pending_rsvp_follow_ups), { go(Scr.S150) }, icon = Sym.NotificationsActive) },
    ) {
        block {
            Figure(
                t(R.string.response_breakdown),
                share(
                    if (x == null) g.answeredBp
                    else if (x.invited == 0) null else ((x.invited - x.waiting) * 10_000L / x.invited).toInt()
                ),
                t(R.string.answers_note, yes, no, wait),
                unit = t(R.string.replied),
            )
        }
        block {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                Chip(t(R.string.whole_wedding), c.isBlank(), { c = "" })
                g.ceremonies.forEach { y -> Chip(y.label(), c == y.id, { c = y.id }) }
            }
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.attending_confirmed),
                        tag = yes.toString(),
                        tagTone = Tone.GOOD,
                        onClick = { go(Scr.S142, "r:YES") },
                    )
                },
                {
                    Line(
                        t(R.string.awaiting_response),
                        tag = wait.toString(),
                        tagTone = Tone.WARN,
                        onClick = { go(Scr.S142, "r:PENDING") },
                    )
                },
                { Line(t(R.string.unable_to_attend), tag = no.toString(), onClick = { go(Scr.S142, "r:NO") }) },
            )
        }
        if (inv.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.enter_answers)) }
            rows(inv.sortedBy { g.household(it.householdId)?.name }, { it.id }) { i ->
                Line(
                    g.household(i.householdId)?.name.orEmpty(),
                    g.ceremony(i.ceremonyId).label() + " · " + i.seats,
                    arrow = true,
                    onClick = { open = i.id },
                )
            }
        }
    }
    open?.let { x -> g.invites.find { it.id == x }?.let { AnswerSheet(g, it, m) { open = null } } }
}

@Composable
private fun FollowUps() {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S150)
    val g = guests() ?: return Loading(Scr.S150)
    val l = g.waiting
    val lock = b.ceremonies.firstOrNull { it.date != null && it.date!! >= b.today }?.date?.minusDays(5)
    val text = t(R.string.rsvp_reminder_text, b.wedding.title)
    Page(
        Scr.S150,
        bottom = { MainButton(t(R.string.back_to_guests), { go(Scr.S141) }, icon = Sym.DoneAll, kind = Kind.OUTLINE) },
    ) {
        block {
            Figure(
                t(R.string.reminder_queue),
                l.size.toString(),
                listOfNotNull(
                        t(R.string.seats_pending, l.sumOf { it.seats }),
                        lock?.let { t(R.string.kitchen_needs_numbers_by, dayMonth(it)) },
                    )
                    .joinToString(" · "),
                unit = t(R.string.households),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.CheckCircle,
                    t(R.string.everybody_answered),
                    t(R.string.everybody_answered_note),
                    actionIcon = null,
                )
            }
        else
            rows(l, { it.id }) { h ->
                val last = g.invites(h).mapNotNull { it.remindedOn }.maxOrNull()
                Line(
                    "${h.name} (${h.seats})",
                    listOfNotNull(
                            if (last != null) t(R.string.reminded_on, dayMonth(last)) else t(R.string.not_reminded),
                            h.city.ifBlank { null },
                        )
                        .joinToString(" · "),
                    onClick = { go(Scr.S144, h.id) },
                    trailing = {
                        SmallButton(
                            t(R.string.remind),
                            {
                                if (h.phone.isNotBlank()) a.whatsApp(h.phone, text) else a.share(text)
                                m.send { w, op -> m.registry.reminded(w, op, h.id) }
                            },
                            kind = if (last == null) Kind.PRIMARY else Kind.QUIET,
                        )
                    },
                )
            }
    }
}

@Composable
private fun Diets() {
    val go = LocalGo.current
    val g = guests() ?: return Loading(Scr.S157)
    val d = remember(g) { g.diets() }
    val sum = d.values.sum()
    val known =
        d.filterKeys { it != null }
            .toList()
            .sortedWith(compareByDescending<kotlin.Pair<Diet?, Int>> { it.second }.thenBy { it.first?.ordinal })
    Page(Scr.S157) {
        block { Figure(t(R.string.catering_counts), sum.toString(), t(R.string.diets_note), unit = t(R.string.plates)) }
        if (sum == 0)
            block {
                Empty(
                    Sym.Restaurant,
                    t(R.string.nobody_confirmed),
                    t(R.string.nobody_confirmed_note),
                    t(R.string.rsvp_tracking_and_follow_ups),
                    null,
                ) {
                    go(Scr.S149)
                }
            }
        else {
            rows(known, { it.first!!.name }) { (k, n) -> Line(k.label(), value = n.toString()) }
            block {
                Rows({
                    Line(
                        t(R.string.not_asked_yet),
                        t(R.string.not_guessed),
                        plainSub = true,
                        tag = (d[null] ?: 0).toString(),
                        tagTone = if ((d[null] ?: 0) > 0) Tone.WARN else Tone.GOOD,
                        onClick = { go(Scr.S142) },
                    )
                })
            }
        }
        if (g.allergies.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.allergies_n, g.allergies.size)) }
            rows(g.allergies, { it.second.id }) { (h, p) ->
                Line(
                    p.name.ifBlank { h.name },
                    h.name,
                    tag = p.allergy,
                    tagTone = Tone.WARN,
                    onClick = { go(Scr.S144, h.id) },
                )
            }
        }
    }
}

@Composable
private fun Heads() {
    val g = guests() ?: return Loading(Scr.S161)
    val a = remember(g) { g.ages() }
    val sum = a.values.sum()
    Page(Scr.S161) {
        block {
            Figure(
                t(R.string.age_and_plate_split),
                sum.toString(),
                t(R.string.heads_note, g.plusOnes),
                unit = t(R.string.total_guests),
            )
        }
        block {
            Rows(
                { Line(t(R.string.adults_full_plate), value = (a[AgeGroup.ADULT] ?: 0).toString()) },
                { Line(t(R.string.children_half_plate), value = (a[AgeGroup.CHILD] ?: 0).toString()) },
                { Line(t(R.string.infants_no_plate), value = (a[AgeGroup.INFANT] ?: 0).toString()) },
                { Line(t(R.string.plus_ones), value = g.plusOnes.toString()) },
            )
        }
        block { Fact(t(R.string.plates_to_order), plates(a).toString()) }
        block { Note(t(R.string.unnamed_are_adults)) }
    }
}

/** A child counts half, an infant not at all; half plates are rounded up. */
internal fun plates(a: Map<AgeGroup, Int>) = (a[AgeGroup.ADULT] ?: 0) + ((a[AgeGroup.CHILD] ?: 0) + 1) / 2

/**
 * Reads a guest list from a CSV file. Which column means what is guessed from the headings and can be changed before
 * anything is taken over.
 */
@Composable
private fun ImportList(arg: String?) {
    val go = LocalGo.current
    val scan = papers()?.scan(arg?.removePrefix("s:"))
    val m = model()
    val c = LocalContext.current
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S164)
    val g = guests() ?: return Loading(Scr.S164)
    val shell = LocalShell.current
    var text by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(scan?.id) {
        if (scan != null && text.isEmpty() && scan.status != ScanStatus.POSTED)
            text = Csv.of(scan.reading.items.map { listOf(it.name, it.qty, it.rate) })
    }
    val table = remember(text) { Csv.read(text) }
    var done by rememberSaveable { mutableStateOf<Int?>(null) }
    val f =
        rememberForm(text.hashCode()) {
            Csv.guess(table.firstOrNull().orEmpty()).mapValues { it.value.toString() } +
                mapOf("head" to if (Csv.hasHeading(table)) "1" else "0", "side" to b.wedding.mode.defaultSide.name)
        }
    val rows =
        remember(table, f["head"], f["name"], f["phone"], f["seats"], f["city"], f["circle"]) {
            Csv.households(
                table.drop(if (f.flag("head")) 1 else 0),
                f::int,
                b.wedding.id,
                f.enum("side", b.wedding.mode.defaultSide),
            )
        }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
            if (u != null)
                m.run {
                    text =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                    c.contentResolver.openInputStream(u)!!.use { i ->
                                        i.readNBytesUpTo(4_000_000).toString(Charsets.UTF_8).removePrefix("\uFEFF")
                                    }
                                }
                                .getOrDefault("")
                        }
                }
        }
    val columns =
        table.firstOrNull().orEmpty().mapIndexed { i, h ->
            Option(
                i.toString(),
                if (f.flag("head")) h.ifBlank { t(R.string.column_n, i + 1) } else t(R.string.column_n, i + 1),
                table.getOrNull(1)?.getOrNull(i),
            )
        }
    Page(
        Scr.S164,
        bottom = {
            if (rows.isEmpty())
                MainButton(
                    t(R.string.choose_csv_file),
                    {
                        a.leavingForPicker()
                        pick.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel"))
                    },
                    icon = Sym.UploadFile,
                )
            else
                MainButton(
                    t(R.string.import_n_households, rows.size),
                    {
                        m.send(
                            null,
                            { n ->
                                done = n.toIntOrNull()
                                text = ""
                            },
                        ) { w, op ->
                            m.registry.importHouseholds(w, op, rows, g.ceremonies.map { it.id }.toSet(), scan?.id)
                        }
                    },
                    icon = Sym.Check,
                    busy = m.busy,
                )
        },
    ) {
        block {
            Panel {
                Caps(t(R.string.bulk_spreadsheet_import))
                Txt(t(if (table.isEmpty()) R.string.import_title else R.string.map_csv_columns), Wl.type.headlineS)
                Txt(t(R.string.import_note), Wl.type.body, Wl.color.soft)
            }
        }
        done?.let { n -> block { Note(t(R.string.imported_n, n), Sym.CheckCircle, Tone.GOOD) } }
        block { m.Refusal() }
        if (scan != null && table.isNotEmpty())
            block { Note(t(R.string.from_the_scanned_list), Sym.DocumentScanner, Tone.WARN) }
        if (table.isNotEmpty()) {
            block {
                Panel(gap = 12.dp) {
                    f.Toggle("head", t(R.string.first_row_is_heading))
                    for ((k, n) in
                        listOf(
                            "name" to R.string.family_name,
                            "phone" to R.string.phone,
                            "seats" to R.string.seats,
                            "city" to R.string.city,
                            "circle" to R.string.circle,
                        )) f.Pick(k, t(n), columns, none = t(R.string.not_in_the_file))
                    if (b.wedding.mode == Mode.BOTH)
                        f.Pick(
                            "side",
                            t(R.string.family_side),
                            listOf(Side.GROOM, Side.BRIDE, Side.SHARED).map { Option(it.name, it.label()) },
                        )
                }
            }
            block(gap = 8) { SectionTitle(t(R.string.preview)) }
            rows(rows.take(20), { it.id }) { h ->
                Line(
                    "${h.name} (${h.seats})",
                    listOf(h.phone, h.city, h.circle).filter { it.isNotBlank() }.joinToString(" · "),
                )
            }
        }
        if (g.doubles.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.maybe_the_same_family)) }
            rows(g.doubles, { x -> x.joinToString { it.id } }) { l ->
                Line(
                    l.joinToString(" / ") { it.name },
                    listOf(l.first().phone, l.first().city).filter { it.isNotBlank() }.joinToString(" · "),
                    trailing = {
                        SmallButton(
                            t(R.string.merge),
                            { m.send { w, op -> m.registry.mergeHouseholds(w, op, l[0].id, l[1].id) } },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun Summary() {
    val go = LocalGo.current
    val g = guests() ?: return Loading(Scr.S165)
    val a = remember(g) { g.ages() }
    Page(
        Scr.S165,
        bottom = { MainButton(t(R.string.export_report), { go(Scr.S284, "guests") }, icon = Sym.Summarize) },
    ) {
        block {
            Figure(
                t(R.string.final_guest_ledger),
                g.attending.toString(),
                t(R.string.ready_for_catering_lock_rooming_list_and_gate_check),
                unit = t(R.string.confirmed),
            )
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.households_invited),
                        value = g.households.count { g.invites(it).isNotEmpty() }.toString(),
                    )
                },
                {
                    Line(
                        t(R.string.outstation_families),
                        value = g.outstation.size.toString(),
                        onClick = { go(Scr.S158) },
                    )
                },
                { Line(t(R.string.catering_plates), value = plates(a).toString(), onClick = { go(Scr.S161) }) },
                {
                    Line(
                        t(R.string.awaiting_response),
                        value = g.waiting.sumOf { it.seats }.toString(),
                        valueTone = if (g.waiting.isEmpty()) Tone.GOOD else Tone.WARN,
                        onClick = { go(Scr.S150) },
                    )
                },
            )
        }
        rows(g.byCeremony, { it.ceremony.id }) { x ->
            Line(
                x.ceremony.label(),
                t(R.string.invited_confirmed, x.invited, x.attending),
                plainSub = true,
                value = x.attending.toString(),
                onClick = { go(Scr.S051, x.ceremony.id) },
            )
        }
    }
}

private fun java.io.InputStream.readNBytesUpTo(n: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val b = ByteArray(65_536)
    while (out.size() < n) {
        val k = read(b)
        if (k < 0) break
        out.write(b, 0, k)
    }
    return out.toByteArray()
}
