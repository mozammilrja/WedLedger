package com.wedledger.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.time.temporal.ChronoUnit

internal fun Screens.project() {
    screen(Scr.S028) { EditProfile() }
    screen(Scr.S030) { Profile() }
    screen(Scr.S031) { Couple() }
    screen(Scr.S032) { Hosts() }
    screen(Scr.S033) { Timeline() }
    screen(Scr.S034) { Readiness() }
    screen(Scr.S035) { Collaborators() }
    screen(Scr.S036) { Pinboard() }
    screen(Scr.S037) { Milestones() }
    screen(Scr.S038) { ProjectSettings() }
}

@Composable
private fun EditProfile() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S028)
    val w = b.wedding
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm(w.id) {
            mapOf(
                "title" to w.title,
                "city" to w.city,
                "guests" to (w.guestsExpected?.toString() ?: ""),
                "from" to (w.startDate?.toString() ?: ""),
                "to" to (w.endDate?.toString() ?: ""),
                "venue" to w.venue,
                "budget" to Form.text(w.budget),
                "reserve" to Form.text(w.reserve),
            )
        }
    Page(
        Scr.S028,
        state = null,
        bottom = {
            MainButton(
                t(R.string.save_changes),
                {
                    if (f["budget"].isNotBlank() && f.money("budget") == null)
                        f.issues = listOf(Issue(Problem.NOT_A_NUMBER, "budget"))
                    else
                        m.send(
                            f,
                            {
                                shell.say(saved)
                                go.back()
                            },
                        ) { id, op ->
                            val r =
                                m.ledger.changeWedding(
                                    id,
                                    op,
                                    w.copy(
                                        title = f["title"],
                                        city = f["city"].trim(),
                                        guestsExpected = f.int("guests"),
                                        startDate = f.date("from"),
                                        endDate = f.date("to") ?: f.date("from"),
                                        venue = f["venue"].trim(),
                                    ),
                                )
                            if (r is com.wedledger.core.common.Outcome.Refused) r
                            else
                                m.ledger
                                    .setBudget(
                                        id,
                                        "$op:budget",
                                        f.or("budget")?.let { f.money("budget") },
                                        f.or("reserve")?.let { f.money("reserve") },
                                    )
                                    .let { if (it is com.wedledger.core.common.Outcome.Refused) it else r }
                        }
                },
                busy = m.busy,
            )
        },
    ) {
        block { Heading(t(R.string.edit_wedding_profile), t(R.string.project_settings)) }
        block { ClosedNote() }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                f.Text("title", t(R.string.couple_project_title), caps = KeyboardCapitalization.Words)
                Beside(align = Alignment.Top) {
                    f.Text("city", t(R.string.city), Modifier.weight(1f), caps = KeyboardCapitalization.Words)
                    f.NumberBox("guests", t(R.string.guests), Modifier.weight(1f), "—")
                }
                f.Text("venue", t(R.string.venue))
                Beside(align = Alignment.Top) {
                    f.Date("from", t(R.string.first_day), Modifier.weight(1f), true)
                    f.Date("to", t(R.string.last_day), Modifier.weight(1f), true)
                }
                f.issue("endDate")?.let { Note(it.sentence(), Sym.Error, Tone.BAD) }
                f.MoneyBox("budget", t(R.string.budget_ceiling_inr), hint = t(R.string.not_set))
                f.MoneyBox("reserve", t(R.string.of_which_reserve), hint = t(R.string.none), last = true)
                f.OtherIssues("title", "budget", "reserve", "endDate")
            }
        }
        block {
            Rows({
                Line(
                    t(R.string.wedding_traditions_and_ceremonies),
                    listOf(traditions(w), t(R.string.ceremonies_n, b.ceremonies.size))
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    plainSub = true,
                    arrow = true,
                    onClick = { go(Scr.S341) },
                )
            })
        }
    }
}

/** Traditions the user chose, by name. Nothing chosen is shown as nothing chosen. */
@Composable
fun traditions(w: Wedding): String {
    val names =
        mapOf(
            "muslim" to R.string.muslim,
            "hindu" to R.string.hindu,
            "buddhist" to R.string.buddhist,
            "christian" to R.string.christian,
            "sikh" to R.string.sikh,
            "jain" to R.string.jain,
            "parsi" to R.string.parsi,
            "civil" to R.string.civil_registered,
            "interfaith" to R.string.interfaith,
            "secular" to R.string.secular_custom,
        )
    return w.traditions.split(',').filter { it in names }.map { t(names.getValue(it)) }.joinToString(" + ")
}

@Composable
private fun Profile() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S030)
    val w = b.wedding
    val days = w.startDate?.let { ChronoUnit.DAYS.between(b.today, it) }
    val p = papers()
    Page(Scr.S030) {
        block {
            Panel {
                Beside(gap = 0.dp) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                        Caps(t(R.string.active_wedding_project))
                        Txt(w.title, Wl.type.displayM)
                        Small(
                            listOfNotNull(
                                    w.startDate?.let { range(it, w.endDate) },
                                    w.city.ifBlank { null },
                                    w.guestsExpected?.let { t(R.string.guests_n, it) },
                                )
                                .joinToString(" · "),
                            Wl.color.soft,
                        )
                    }
                    SmallButton(t(R.string.edit), { go(Scr.S028) })
                }
                Stats(
                    Triple(
                        t(R.string.traditions),
                        w.traditions.split(',').count { it.isNotBlank() }.toString(),
                        Tone.PLAIN,
                    ),
                    Triple(t(R.string.ceremonies), b.ceremonies.size.toString(), Tone.PLAIN),
                    Triple(t(R.string.ceiling), rs(b.budget), Tone.PLAIN),
                )
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.project_directory)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.couple_details),
                        listOf(w.partnerOne, w.partnerTwo)
                            .filter { it.isNotBlank() }
                            .joinToString(" & ")
                            .ifBlank { t(R.string.not_filled_in) },
                        icon = Sym.Favorite,
                        iconTone = Tone.SOFT,
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S031) },
                    )
                },
                {
                    Line(
                        t(R.string.family_and_host_details),
                        t(R.string.people_n, b.members.count { !it.archived }),
                        icon = Sym.Groups,
                        iconTone = Tone.SOFT,
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S032) },
                    )
                },
                {
                    Line(
                        t(R.string.timeline_overview),
                        listOfNotNull(
                                days?.takeIf { it >= 0 }?.let { t(R.string.in_days, it) },
                                t(R.string.ceremonies_n, b.ceremonies.size),
                            )
                            .joinToString(" · "),
                        icon = Sym.CalendarMonth,
                        iconTone = Tone.SOFT,
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S033) },
                    )
                },
                {
                    Line(
                        t(R.string.checklist_summary),
                        t(R.string.tasks_done_of, plans()?.done?.size ?: 0, plans()?.top?.size ?: 0),
                        icon = Sym.Checklist,
                        iconTone = Tone.SOFT,
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S034) },
                    )
                },
                {
                    Line(
                        t(R.string.wedding_milestones),
                        t(R.string.countdown_checkpoints),
                        icon = Sym.Schedule,
                        iconTone = Tone.SOFT,
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S037) },
                    )
                },
                {
                    Line(
                        t(R.string.notes_and_pinboard),
                        t(R.string.notes_n, plans()?.list(NOTES.name)?.size ?: 0),
                        icon = Sym.EditNote,
                        iconTone = Tone.SOFT,
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S036) },
                    )
                },
                {
                    Line(
                        t(R.string.collaborators_and_roles),
                        t(R.string.people_n, b.members.count { !it.archived }),
                        icon = Sym.AdminPanelSettings,
                        iconTone = Tone.SOFT,
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S035) },
                    )
                },
                {
                    Line(
                        t(R.string.project_settings),
                        listOfNotNull("INR", traditions(w).ifBlank { null }, p?.let { t(R.string.archive) })
                            .joinToString(" · "),
                        icon = Sym.Settings,
                        iconTone = Tone.SOFT,
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S038) },
                    )
                },
            )
        }
    }
}

@Composable
private fun Couple() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S031)
    val w = b.wedding
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm(w.id) {
            mapOf("one" to w.partnerOne, "two" to w.partnerTwo, "p1" to w.partnerOnePhone, "p2" to w.partnerTwoPhone)
        }
    Page(
        Scr.S031,
        state = null,
        bottom = {
            MainButton(
                t(R.string.save_couple_details),
                {
                    m.send(
                        f,
                        {
                            shell.say(saved)
                            go.back()
                        },
                    ) { id, op ->
                        m.ledger.changeWedding(
                            id,
                            op,
                            w.copy(
                                partnerOne = f["one"].trim(),
                                partnerTwo = f["two"].trim(),
                                partnerOnePhone = f["p1"].trim(),
                                partnerTwoPhone = f["p2"].trim(),
                            ),
                        )
                    }
                },
                busy = m.busy,
            )
        },
    ) {
        block { Heading(t(R.string.couple_details), t(R.string.project_identity)) }
        block { ClosedNote() }
        for ((n, p, title) in
            listOf(Triple("one", "p1", R.string.partner_1), Triple("two", "p2", R.string.partner_2))) block {
            Panel(gap = 12.dp) {
                Caps(t(title))
                f.Text(n, t(R.string.full_name), hint = t(R.string.optional), caps = KeyboardCapitalization.Words)
                f.Phone(p, t(R.string.phone_offline_contact))
            }
        }
        block {
            Note(t(R.string.only_what_you_want_note))
        }
        block { f.OtherIssues() }
    }
}

@Composable
private fun Hosts() =
    People(Scr.S032, R.string.family_and_host_details, R.string.host_directory, R.string.manage_host_roles) { x ->
        listOf(x.side.label(), x.relation, x.phone).filter { it.isNotBlank() }.joinToString(" · ")
    }

@Composable
private fun Collaborators() =
    People(
        Scr.S035,
        R.string.collaborators_and_roles,
        R.string.access_control,
        R.string.add_collaborator,
        R.string.roles_note,
    ) {
        it.role.meaning()
    }

@Composable
private fun People(
    scr: Scr,
    title: Int,
    caps: Int,
    add: Int,
    note: Int? = null,
    about: @Composable (Member) -> String,
) {
    val m = model()
    val b = books() ?: return Loading(scr)
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val all = b.members.filter { !it.archived }
    Page(
        scr,
        state = null,
        bottom = {
            MainButton(t(if (scr == Scr.S032) R.string.add_person else add), { open = newId() }, icon = Sym.PersonAdd)
        },
    ) {
        block { Heading(t(title), t(caps)) }
        if (note != null) block { Note(t(note)) }
        if (all.isEmpty())
            block { Empty(Sym.Groups, t(R.string.nobody_here_yet), t(R.string.nobody_here_note), actionIcon = null) }
        else
            rows(all, { it.id }) { x ->
                Line(
                    x.name,
                    about(x),
                    plainSub = true,
                    tag = x.role.label(),
                    tagTone =
                        if (x.role == MemberRole.OWNER) Tone.BAD
                        else if (x.role == MemberRole.APPROVER) Tone.GOOD else Tone.SOFT,
                    onClick = { open = x.id },
                )
            }
    }
    open?.let { MemberSheet(b, it, m) { open = null } }
}

@Composable
private fun Timeline() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S033)
    Page(Scr.S033) {
        block { Heading(t(R.string.wedding_timeline), t(R.string.master_schedule)) }
        if (b.ceremonies.isEmpty())
            block {
                Empty(
                    Sym.Event,
                    t(R.string.no_ceremonies_yet),
                    t(R.string.no_ceremonies_note),
                    t(R.string.choose_wedding_traditions),
                ) {
                    go(Scr.S341)
                }
            }
        else
            cards(b.ceremonies, { it.id }) { c ->
                val due = b.dues.count { d -> d.milestone?.ceremonyId == c.id || d.expense?.ceremonyId == c.id }
                val near = c.date?.let { ChronoUnit.DAYS.between(b.today, it) }
                Panel(onClick = { go(Scr.S044, c.id) }) {
                    Beside {
                        Txt(
                            listOfNotNull(
                                    c.date?.let { day(it) } ?: t(R.string.date_open),
                                    c.startTime?.let { clock(it) },
                                )
                                .joinToString(" · "),
                            Wl.type.caps,
                            if (near != null && near in 0..7) Wl.color.primary else Wl.color.soft,
                            Modifier.weight(1f),
                        )
                        when {
                            c.status == CeremonyStatus.CANCELLED -> Tag(t(R.string.cancelled))
                            c.status == CeremonyStatus.DONE -> Tag(t(R.string.done), Tone.GOOD)
                            due > 0 -> Tag(t(R.string.dues_n, due), Tone.WARN)
                            else -> Tag(t(R.string.planned))
                        }
                    }
                    Txt(c.label(), Wl.type.title)
                    Txt(
                        listOfNotNull(c.venue.ifBlank { null }, c.guestsExpected?.let { t(R.string.guests_n, it) })
                            .joinToString(" · ")
                            .ifBlank { t(R.string.venue_open) },
                        Wl.type.label,
                        Wl.color.soft,
                    )
                }
            }
    }
}

@Composable
private fun Readiness() {
    val go = LocalGo.current
    val p = plans() ?: return Loading(Scr.S034)
    val all = p.top
    val done = all.count { it.doneAt != null }
    Page(Scr.S034) {
        block {
            Figure(
                t(R.string.checklist_readiness),
                if (all.isEmpty()) "—" else "${done * 100 / all.size}%",
                unit = t(R.string.done_of, done, all.size),
            ) {
                Meter((if (all.isEmpty()) 0f else done / all.size.toFloat()) to Tone.BAD)
            }
        }
        val groups = all.groupBy { it.area }.toList().sortedBy { it.first }
        if (groups.isEmpty())
            block {
                Empty(Sym.Checklist, t(R.string.no_tasks_yet), t(R.string.no_tasks_note), t(R.string.add_task)) {
                    go(Scr.S258)
                }
            }
        else
            rows(groups, { "a" + it.first }) { (area, l) ->
                val d = l.count { it.doneAt != null }
                val late = l.any { it.doneAt == null && it.dueOn != null && it.dueOn!! < p.today }
                Line(
                    area.ifBlank { t(R.string.general) },
                    value = "$d / ${l.size}",
                    valueTone = if (d == l.size) Tone.GOOD else if (late) Tone.BAD else Tone.PLAIN,
                    onClick = { go(Scr.S257, area) },
                )
            }
    }
}

internal val NOTES =
    ListSpec(
        "notes",
        R.string.note,
        listOf(
            field(Field.What.TITLE, R.string.title, true),
            field(Field.What.DETAIL, R.string.text),
            field(Field.What.EXTRA, R.string.subject),
            field(Field.What.CEREMONY, R.string.ceremony),
        ),
        listOf(ListState("plain", R.string.normal, Tone.SOFT), ListState("pinned", R.string.pinned, Tone.PRIMARY)),
    )

@Composable
private fun Pinboard() {
    val m = model()
    val p = plans() ?: return Loading(Scr.S036)
    val edit = rememberRegister(NOTES, m)
    val all = p.list(NOTES.name).sortedWith(compareBy({ it.state != "pinned" }, { -it.updatedAt }))
    Page(Scr.S036) {
        block {
            Heading(t(R.string.notes_and_pinboard), t(R.string.workspace)) {
                SmallButton(t(R.string.note), edit::add, kind = Kind.PRIMARY, icon = Sym.Add)
            }
        }
        if (all.isEmpty())
            block {
                Empty(
                    Sym.EditNote,
                    t(R.string.no_notes_yet),
                    t(R.string.no_notes_note),
                    t(R.string.note),
                    onAction = edit::add,
                )
            }
        else
            cards(all, { it.id }) { n ->
                Panel(onClick = { edit.open(n) }) {
                    Chips {
                        val tag =
                            listOfNotNull(
                                    if (n.state == "pinned") t(R.string.pinned) else null,
                                    n.extra.ifBlank { null },
                                )
                                .joinToString(" · ")
                        if (tag.isNotBlank()) Tag(tag, if (n.state == "pinned") Tone.BAD else Tone.SOFT)
                        Small(
                            dayMonth(
                                java.time.Instant.ofEpochMilli(n.updatedAt)
                                    .atZone(java.time.ZoneId.systemDefault())
                                    .toLocalDate()
                            ),
                            Wl.color.soft,
                        )
                    }
                    Txt(n.title, Wl.type.labelL)
                    if (n.detail.isNotBlank()) Txt(n.detail, Wl.type.body, Wl.color.soft)
                }
            }
    }
}

@Composable
private fun Milestones() {
    val m = model()
    val b = books() ?: return Loading(Scr.S037)
    val p = plans() ?: return Loading(Scr.S037)
    val edit = rememberRegister(STEPS, m)
    val start = b.wedding.startDate
    val all = p.list(STEPS.name)
    val names =
        listOf(
            60L to t(R.string.venues_and_catering_locked),
            30L to t(R.string.invitations_and_rsvp_cutoff),
            7L to t(R.string.final_vendor_advances),
        )
    Page(Scr.S037, bottom = { MainButton(t(R.string.milestone), edit::add, icon = Sym.Add) }) {
        block { Heading(t(R.string.wedding_milestones), t(R.string.countdown_checkpoints)) }
        if (all.isEmpty())
            block {
                if (start != null)
                    Empty(
                        Sym.Schedule,
                        t(R.string.no_milestones_yet),
                        t(R.string.milestones_suggestion),
                        t(R.string.start_with_these_three),
                    ) {
                        m.send { w, op ->
                            m.registry.saveAll(
                                w,
                                op,
                                names.mapIndexed { i, (d, n) ->
                                    RegisterLine(
                                        newId(),
                                        w,
                                        b.wedding.mode.defaultSide,
                                        STEPS.name,
                                        n,
                                        date = start.minusDays(d),
                                        state = "open",
                                        position = i,
                                    )
                                },
                            )
                        }
                    }
                else
                    Empty(
                        Sym.Schedule,
                        t(R.string.no_milestones_yet),
                        t(R.string.set_date_first),
                        t(R.string.milestone),
                        onAction = edit::add,
                    )
            }
        else
            rows(all, { it.id }) { x ->
                val left = x.date?.let { ChronoUnit.DAYS.between(b.today, it) }
                val t0 = start?.let { s -> x.date?.let { ChronoUnit.DAYS.between(it, s) } }
                val done = STEPS.isDone(x)
                Line(
                    x.title,
                    listOfNotNull(
                            t0?.let { "T-$it" },
                            dayMonth(x.date),
                            left
                                ?.takeIf { !done }
                                ?.let { if (it < 0) t(R.string.overdue_by_days, -it) else t(R.string.in_days, it) },
                        )
                        .joinToString(" · "),
                    tag =
                        t(
                            if (done) R.string.done
                            else if (left != null && left < 0) R.string.overdue
                            else if (left != null && left <= 14) R.string.active else R.string.upcoming
                        ),
                    tagTone =
                        if (done) Tone.GOOD
                        else if (left != null && left < 0) Tone.BAD
                        else if (left != null && left <= 14) Tone.WARN else Tone.SOFT,
                    onClick = { edit.open(x) },
                )
            }
    }
}

@Composable
private fun ProjectSettings() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S038)
    val w = b.wedding
    var modes by rememberSaveable { mutableStateOf(false) }
    val archive =
        rememberAsk(t(R.string.archive_wedding_project), t(R.string.archive_note), t(R.string.archive)) {
            m.send(onDone = { go.tab(Tab.MORE) }) { id, op -> m.ledger.setStatus(id, op, WeddingStatus.ARCHIVED) }
        }
    val again =
        rememberAsk(t(R.string.open_the_books_again), t(R.string.open_again_note), t(R.string.open)) {
            m.send { id, op -> m.ledger.setStatus(id, op, WeddingStatus.ACTIVE) }
        }
    Page(Scr.S038, state = null, bottom = { MainButton(t(R.string.done), go::back) }) {
        block { Heading(t(R.string.project_settings), t(R.string.project_configuration)) }
        block { m.Refusal() }
        block {
            Rows(
                { Line(t(R.string.primary_currency), t(R.string.inr_indian_numbering), tag = t(R.string.fixed)) },
                {
                    Line(
                        t(R.string.who_manages),
                        w.mode.label(),
                        plainSub = true,
                        arrow = true,
                        onClick = { modes = true },
                    )
                },
                {
                    Line(
                        t(R.string.traditions_and_templates),
                        traditions(w).ifBlank { t(R.string.not_chosen) },
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S341) },
                    )
                },
                if (w.status == WeddingStatus.ACTIVE)
                    ({
                        Line(
                            t(R.string.archive_wedding_project),
                            t(R.string.move_to_read_only_offline_vault),
                            plainSub = true,
                            onClick = archive,
                            trailing = { Icon(Sym.Archive, 18.dp, Wl.color.primary) },
                        )
                    })
                else
                    ({
                        Line(
                            t(R.string.open_the_books_again),
                            t(
                                R.string.closed_since,
                                day(
                                    w.closedAt?.let {
                                        java.time.Instant.ofEpochMilli(it)
                                            .atZone(java.time.ZoneId.systemDefault())
                                            .toLocalDate()
                                    }
                                ),
                            ),
                            plainSub = true,
                            onClick = again,
                            trailing = { Icon(Sym.LockOpen, 18.dp, Wl.color.primary) },
                        )
                    }),
            )
        }
    }
    if (modes) ModeSheet(w, m) { modes = false }
}
