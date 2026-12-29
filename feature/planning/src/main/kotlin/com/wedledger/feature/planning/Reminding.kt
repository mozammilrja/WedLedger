package com.wedledger.feature.planning

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import com.wedledger.core.ui.Field.What.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

internal fun Screens.reminders() {
    screen(Scr.S261) { PaymentReminders() }
    screen(Scr.S262) { Deadlines() }
    screen(Scr.S263) { RunSheet() }
    screen(Scr.S264) { Countdown() }
    screen(Scr.S269) { Preferences() }
}

@Composable
private fun PaymentReminders() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S261)
    val prefs = prefs()
    val bell = LocalNotifications.current
    var days by rememberSaveable { mutableIntStateOf(7) }
    val soon = b.dueWithin(days.toLong())
    val late = b.overdue
    val open = b.dues.filter { it.on == null }
    Page(
        Scr.S261,
        bottom = {
            MainButton(t(R.string.payment_schedule), { go(Scr.S101) }, icon = Sym.Schedule, kind = Kind.OUTLINE)
        },
    ) {
        block {
            Figure(
                t(R.string.due_in_n_days, days),
                rs(soon.sumMoney { it.amount }),
                t(R.string.payments_open_n, soon.size),
            )
        }
        block {
            Chips { listOf(7, 14, 30, 90).forEach { n -> Chip(t(R.string.days_count, n), days == n, { days = n }) } }
        }
        block {
            Rows({
                SwitchLine(
                    t(R.string.remind_before_payments),
                    prefs.remindDues,
                    { on ->
                        m.choose { it.copy(remindDues = on) }
                        bell.refresh()
                    },
                    t(R.string.remind_before_payments_note),
                )
            })
        }
        if (prefs.remindDues && !bell.allowed())
            block {
                Note(
                    t(R.string.notifications_are_off),
                    Sym.NotificationsOff,
                    Tone.WARN,
                    action = { SmallButton(t(R.string.open), { go(Scr.S269) }) },
                )
            }
        if (soon.isEmpty() && late.isEmpty())
            block { Empty(Sym.TaskAlt, t(R.string.nothing_due), t(R.string.nothing_due_note), actionIcon = null) }
        for ((title, l) in
            listOf(R.string.overdue to late, R.string.coming_up to soon, R.string.without_a_date to open)) if (
            l.isNotEmpty()
        ) {
            block(key = "t$title", gap = 8) { SectionTitle(t(title)) }
            rows(l, { "$title" + (it.milestone?.id ?: it.expense!!.id) }) { d ->
                val left = d.daysLeft(b.today)
                Line(
                    d.title,
                    listOfNotNull(d.vendor?.name?.takeIf { it != d.title }, d.on?.let { day(it) }).joinToString(" · "),
                    value = rs(d.amount),
                    tag =
                        left?.let {
                            if (it < 0) t(R.string.overdue_by_days, -it)
                            else if (it == 0L) t(R.string.today) else t(R.string.in_days, it)
                        },
                    tagTone =
                        if (left != null && left < 0) Tone.BAD
                        else if (left != null && left <= 2) Tone.WARN else Tone.SOFT,
                    plainTag = true,
                    onClick = { go(Scr.S092, d.milestone?.let { "m:${it.id}" } ?: "e:${d.expense!!.id}") },
                )
            }
        }
    }
}

private val PERMITS =
    ListSpec(
        "permits",
        R.string.paper_or_permit,
        listOf(
            field(TITLE, R.string.which_paper, true),
            field(DATE, R.string.hand_in_by),
            field(PERSON, R.string.who_sees_to_it),
            field(DETAIL, R.string.office_and_note),
            field(COUNT, R.string.copies_ready),
            field(TARGET, R.string.copies_needed),
        ),
        listOf(
            ListState("open", R.string.open_, Tone.WARN),
            ListState("filed", R.string.handed_in, Tone.INFO),
            ListState("ok", R.string.approved, Tone.GOOD, true),
        ),
    )

@Composable
private fun Deadlines() {
    val b = books() ?: return Loading(Scr.S262)
    val m = model()
    val usual =
        listOf(
            t(R.string.marriage_registration_notice),
            t(R.string.loudspeaker_permission),
            t(R.string.procession_permission),
            t(R.string.hotel_id_copies),
        )
    RegisterPage(
        Scr.S262,
        PERMITS,
        t(R.string.permits_legal_and_venue_kyc),
        t(R.string.permits_empty),
        Sym.Description,
        head = { l ->
            val late = l.count { !PERMITS.isDone(it) && it.date != null && it.date!! < b.today }
            Head(
                "${l.count { PERMITS.isDone(it) }} / ${l.size}",
                t(R.string.ready),
                t(R.string.permits_note),
                if (late > 0) t(R.string.overdue_n, late) else null,
                Tone.BAD,
            )
        },
        value = { x ->
            if (x.target != null) "${x.count ?: 0} / ${x.target}"
            else
                x.date?.let { d ->
                    val n = ChronoUnit.DAYS.between(b.today, d)
                    if (PERMITS.isDone(x)) null else if (n < 0) t(R.string.overdue_by_days, -n) else dayMonth(d)
                }
        },
        without = setOf(COUNT),
        sort = compareBy({ PERMITS.isDone(it) }, { it.date ?: LocalDate.MAX }),
        before = { l ->
            if (l.isEmpty())
                block {
                    MainButton(
                        t(R.string.start_with_the_usual),
                        {
                            m.send { w, op ->
                                m.registry.saveAll(
                                    w,
                                    op,
                                    usual.mapIndexed { i, n ->
                                        RegisterLine(
                                            newId(),
                                            w,
                                            b.wedding.mode.defaultSide,
                                            PERMITS.name,
                                            n,
                                            state = "open",
                                            position = i,
                                        )
                                    },
                                )
                            }
                        },
                        icon = Sym.PlaylistAdd,
                        kind = Kind.QUIET,
                        busy = m.busy,
                    )
                }
        },
    )
}

/** All cues of one day, whichever ceremony they belong to. What is on now stands out. */
@Composable
private fun RunSheet() {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S263)
    val p = plans() ?: return Loading(Scr.S263)
    val all = p.list(RUN.name).map { x -> (x.date ?: b.ceremony(x.ceremonyId)?.date) to x }
    val days = (all.mapNotNull { it.first } + b.ceremonies.mapNotNull { it.date }).distinct().sorted()
    var on by rememberSaveable { mutableStateOf((days.firstOrNull { it >= b.today } ?: days.lastOrNull())?.toString()) }
    val date = on?.let(LocalDate::parse)
    val edit =
        rememberRegister(RUN, m) { x ->
            x.copy(date = date, ceremonyId = b.ceremonies.firstOrNull { it.date == date }?.id)
        }
    // One in the morning is still the same celebration.
    fun order(x: LocalTime?) =
        x?.let { if (it.hour < 4) it.toSecondOfDay() + 86_400 else it.toSecondOfDay() } ?: Int.MAX_VALUE
    val l = all.filter { it.first == date }.map { it.second }.sortedBy { order(it.time) }
    val now = LocalTime.now()
    val next = if (date == b.today) l.firstOrNull { !RUN.isDone(it) && order(it.time) >= order(now) } else null
    val lang = LocalLang.current
    val day = date?.let { day(it) }.orEmpty()
    Page(
        Scr.S263,
        bottom = {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.share_),
                        {
                            a.share(
                                day +
                                    "\n" +
                                    l.joinToString("\n") { x ->
                                        Format.time(x.time, lang) +
                                            "  " +
                                            x.title +
                                            if (x.person.isNotBlank()) " (${x.person})" else ""
                                    }
                            )
                        },
                        it,
                        Sym.Share,
                        Kind.OUTLINE,
                        l.isNotEmpty(),
                    )
                },
                { MainButton(t(R.string.cue), edit::add, it, Sym.Add) },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.minute_by_minute_command_sheet),
                l.size.toString(),
                next?.let { t(R.string.next_cue, clock(it.time), it.title) } ?: t(R.string.run_sheet_note),
                unit = t(R.string.cues),
            )
        }
        if (days.size > 1)
            block {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                    days.forEach { d -> Chip(dayMonth(d), d == date, { on = d.toString() }) }
                }
            }
        if (l.isEmpty())
            block { Empty(Sym.Schedule, t(R.string.no_cues_yet), t(R.string.no_cues_note), actionIcon = null) }
        else
            rows(l, { it.id }) { x ->
                val s = RUN.state(x)!!
                Line(
                    x.title,
                    listOfNotNull(
                            x.ceremonyId?.let { b.ceremony(it).label() },
                            x.person.ifBlank { null },
                            x.detail.ifBlank { null },
                        )
                        .joinToString(" · "),
                    value = clock(x.time),
                    valueTone = if (x == next) Tone.BAD else Tone.PLAIN,
                    tag = if (s.key == "planned") null else t(s.label),
                    tagTone = s.tone,
                    soft = RUN.isDone(x),
                    onClick = { edit.open(x) },
                    trailing =
                        if (RUN.isDone(x)) null
                        else
                            ({
                                RoundButton(
                                    Sym.Check,
                                    t(R.string.done),
                                    { m.send { w, op -> m.registry.save(w, op, x.copy(state = "done", done = true)) } },
                                    edge = false,
                                )
                            }),
                )
            }
        block { m.Refusal() }
        block { Rows({ Line(t(R.string.day_of_timeline), arrow = true, onClick = { go(Scr.TIMELINE) }) }) }
    }
}

@Composable
private fun Countdown() {
    val m = model()
    val b = books() ?: return Loading(Scr.S264)
    val p = plans() ?: return Loading(Scr.S264)
    val edit = rememberRegister(STEPS, m)
    val start = b.wedding.startDate
    val days = start?.let { ChronoUnit.DAYS.between(b.today, it) }
    val l = p.list(STEPS.name).sortedWith(compareBy({ STEPS.isDone(it) }, { it.date ?: LocalDate.MAX }))
    val names =
        listOf(
            14L to t(R.string.final_number_of_guests),
            10L to t(R.string.final_plate_count),
            7L to t(R.string.vendor_balances),
            5L to t(R.string.hotel_room_list),
            1L to t(R.string.envelopes_and_cash),
        )
    Page(Scr.S264, bottom = { MainButton(t(R.string.milestone), edit::add, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.days_until_main_ceremony),
                days?.let { if (it >= 0) it.toString() else "0" } ?: "—",
                start?.let { day(it) } ?: t(R.string.set_date_first),
                unit = t(R.string.days),
            )
        }
        block { m.Refusal() }
        if (l.isEmpty())
            block {
                if (start != null)
                    Empty(
                        Sym.Timer,
                        t(R.string.no_milestones_yet),
                        t(R.string.countdown_suggestion),
                        t(R.string.start_with_the_usual),
                    ) {
                        m.send { w, op ->
                            m.registry.saveAll(
                                w,
                                op,
                                names
                                    .filter { start.minusDays(it.first) >= b.today }
                                    .ifEmpty { names }
                                    .mapIndexed { i, (d, n) ->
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
                else Empty(Sym.Timer, t(R.string.no_milestones_yet), t(R.string.set_date_first), actionIcon = null)
            }
        else
            rows(l, { it.id }) { x ->
                val left = x.date?.let { ChronoUnit.DAYS.between(b.today, it) }
                val done = STEPS.isDone(x)
                val before = start?.let { s -> x.date?.let { ChronoUnit.DAYS.between(it, s) } }
                CheckLine(
                    listOfNotNull(before?.let { "T-$it" }, x.title).joinToString(" · "),
                    done,
                    { on ->
                        m.send { w, op ->
                            m.registry.save(w, op, x.copy(state = if (on) "done" else "open", done = on))
                        }
                    },
                    x.date?.let { day(it) },
                    tag =
                        left
                            ?.takeIf { !done }
                            ?.let {
                                if (it < 0) t(R.string.overdue_by_days, -it)
                                else if (it == 0L) t(R.string.today) else t(R.string.in_days, it)
                            },
                    tagTone =
                        if (left != null && left < 0) Tone.BAD
                        else if (left != null && left <= 3) Tone.WARN else Tone.SOFT,
                    onOpen = { edit.open(x) },
                )
            }
    }
}

/** What the app may remind of. Whether the phone lets it is a different question, and is answered on top. */
@Composable
private fun Preferences() {
    val m = model()
    val p = prefs()
    val bell = LocalNotifications.current
    var asked by rememberSaveable { mutableIntStateOf(0) }
    var on by remember(asked) { mutableStateOf(bell.allowed()) }
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            asked++
            bell.refresh()
            if (!it) bell.settings()
        }
    val shell = LocalShell.current
    val sent = t(R.string.test_sent)
    fun change(f: (com.wedledger.core.data.Prefs) -> com.wedledger.core.data.Prefs) {
        m.choose(f)
        bell.refresh()
    }
    fun flag(k: String, yes: Boolean) = change { it.copy(flags = if (yes) it.flags - k else it.flags + k) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        on = bell.allowed()
        onPauseOrDispose {}
    }
    val n =
        listOf(
                p.remindTasks,
                p.remindDues,
                "reminders.no-cues" !in p.flags,
                p.remindBudget,
                "reminders.no-backup" !in p.flags,
            )
            .count { it }
    Page(
        Scr.S269,
        bottom = {
            if (on)
                MainButton(
                    t(R.string.send_a_test),
                    {
                        bell.test()
                        shell.say(sent)
                    },
                    icon = Sym.NotificationsActive,
                    kind = Kind.OUTLINE,
                )
            else
                MainButton(
                    t(R.string.allow_notifications),
                    {
                        if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else bell.settings()
                    },
                    icon = Sym.NotificationsActive,
                )
        },
    ) {
        block {
            Figure(
                t(R.string.local_reminders),
                if (on) n.toString() else t(R.string.off),
                t(R.string.reminders_note),
                unit = if (on) t(R.string.active) else null,
                tone = if (on) Tone.PLAIN else Tone.WARN,
            )
        }
        if (!on) block { Note(t(R.string.notifications_denied_note), Sym.NotificationsOff, Tone.WARN) }
        block {
            Rows(
                {
                    SwitchLine(
                        t(R.string.morning_overview),
                        p.remindTasks,
                        { x -> change { it.copy(remindTasks = x) } },
                        t(R.string.morning_overview_note),
                    )
                },
                {
                    SwitchLine(
                        t(R.string.vendor_payments),
                        p.remindDues,
                        { x -> change { it.copy(remindDues = x) } },
                        t(R.string.remind_before_payments_note),
                    )
                },
                {
                    SwitchLine(
                        t(R.string.wedding_day_cues),
                        "reminders.no-cues" !in p.flags,
                        { flag("reminders.no-cues", it) },
                        t(R.string.cues_note),
                    )
                },
                {
                    SwitchLine(
                        t(R.string.budget_warnings),
                        p.remindBudget,
                        { x -> change { it.copy(remindBudget = x) } },
                        t(R.string.budget_warnings_note),
                    )
                },
                {
                    SwitchLine(
                        t(R.string.weekly_backup),
                        "reminders.no-backup" !in p.flags,
                        { flag("reminders.no-backup", it) },
                        t(R.string.time_for_a_backup_note),
                    )
                },
                {
                    SwitchLine(
                        t(R.string.quiet_at_night),
                        p.quietAtNight,
                        { x -> change { it.copy(quietAtNight = x) } },
                        t(R.string.quiet_note),
                    )
                },
            )
        }
        block {
            Rows({
                Line(
                    t(R.string.sound_and_channels),
                    t(R.string.sound_and_channels_note),
                    plainSub = true,
                    arrow = true,
                    onClick = bell.settings,
                )
            })
        }
        block { Note(t(R.string.inexact_note), Sym.Info) }
    }
}
