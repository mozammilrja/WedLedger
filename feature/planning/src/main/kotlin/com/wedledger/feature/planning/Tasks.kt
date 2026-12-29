package com.wedledger.feature.planning

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Problem
import com.wedledger.core.data.Plans
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

fun Screens.planning() {
    reminders()
    screen(Scr.S256) { Board() }
    screen(Scr.S257) { ByCeremony(it) }
    screen(Scr.S258) { TaskForm(it) }
    screen(Scr.S259) { TaskDetail(it) }
    screen(Scr.S260) { Assign(it) }
    screen(Scr.S265) { Snooze(it) }
    screen(Scr.S266) { Recurring() }
    screen(Scr.S267) { OverdueTasks() }
    screen(Scr.S268) { Completed() }
    screen(Scr.S270) { Summary() }
}

@Composable
internal fun WithPlans(scr: Scr, content: @Composable (Books, Plans) -> Unit) {
    val b = books() ?: return Loading(scr)
    val p = plans() ?: return Loading(scr)
    content(b, p)
}

internal fun Task.late(today: LocalDate) = doneAt == null && dueOn != null && dueOn!! < today

internal fun moment(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime()

@Composable
internal fun Priority.label() =
    t(
        when (this) {
            Priority.LOW -> R.string.low_priority
            Priority.NORMAL -> R.string.normal
            Priority.HIGH -> R.string.high_priority
        }
    )

@Composable
internal fun Repeat.label() =
    t(
        when (this) {
            Repeat.NONE -> R.string.once
            Repeat.WEEKLY -> R.string.every_week
            Repeat.MONTHLY -> R.string.every_month
        }
    )

/** "Today", "3 days late", "in 5 days". */
@Composable
internal fun Task.due(today: LocalDate): String? = dueOn?.let { d ->
    val n = ChronoUnit.DAYS.between(today, d)
    when {
        n == 0L -> t(R.string.today) + (dueAt?.let { " " + clock(it) } ?: "")
        n < 0 -> t(R.string.overdue_by_days, -n)
        n == 1L -> t(R.string.tomorrow)
        n <= 14 -> t(R.string.in_days, n)
        else -> dayMonth(d)
    }
}

@Composable
internal fun TaskLine(b: Books, p: Plans, x: Task, m: ScreenModel, withArea: Boolean = true, onOpen: () -> Unit) {
    val parts = p.parts(x)
    val done = x.doneAt != null
    CheckLine(
        x.title,
        done,
        { on ->
            m.send { w, op -> if (on) m.registry.finishTask(w, op, x.id) else m.registry.reopenTask(w, op, x.id) }
        },
        listOfNotNull(
                b.member(x.memberId)?.name,
                x.ceremonyId?.let { b.ceremony(it).label() } ?: x.area.takeIf { withArea && it.isNotBlank() },
                if (parts.isNotEmpty()) t(R.string.done_of, parts.count { it.doneAt != null }, parts.size) else null,
                if (x.repeat != Repeat.NONE && !done) x.repeat.label() else null,
            )
            .joinToString(" · "),
        tag = if (done) dayMonth(moment(x.doneAt!!).toLocalDate()) else x.due(p.today),
        tagTone =
            if (done) Tone.GOOD
            else if (x.late(p.today)) Tone.BAD
            else if (x.dueOn == p.today) Tone.ACCENT else if (x.priority == Priority.HIGH) Tone.WARN else Tone.SOFT,
        onOpen = onOpen,
    )
}

@Composable
private fun Board() =
    WithPlans(Scr.S256) { b, p ->
        val go = LocalGo.current
        val m = model()
        val open = p.open
        val today = open.count { it.dueOn == p.today }
        val bell = LocalNotifications.current
        Page(
            Scr.S256,
            bottom = { MainButton(t(R.string.add_new_wedding_task), { go(Scr.S258) }, icon = Sym.AddTask) },
        ) {
            block {
                Figure(
                    t(R.string.open_wedding_tasks),
                    "${open.size} / ${p.top.size}",
                    t(R.string.tasks_board_note, today, p.overdue.size, p.done.size),
                )
            }
            if (!bell.allowed())
                block {
                    Note(
                        t(R.string.notifications_are_off),
                        Sym.NotificationsOff,
                        Tone.WARN,
                        action = { SmallButton(t(R.string.open), { go(Scr.S269) }) },
                    )
                }
            block { m.Refusal() }
            if (open.isEmpty())
                block {
                    Empty(
                        Sym.TaskAlt,
                        t(if (p.top.isEmpty()) R.string.no_tasks_yet else R.string.all_done),
                        t(R.string.no_tasks_note),
                        actionIcon = null,
                    )
                }
            else rows(open.take(6), { it.id }) { x -> TaskLine(b, p, x, m) { go(Scr.S259, x.id) } }
            val menu =
                listOf(
                    Triple(Sym.Checklist, R.string.ceremony_wise_task_checklist, Scr.S257) to open.size,
                    Triple(Sym.Groups, R.string.family_member_assignments, Scr.S260) to null,
                    Triple(Sym.NotificationsActive, R.string.vendor_payment_reminders, Scr.S261) to b.dueWithin(7).size,
                    Triple(Sym.Description, R.string.document_submission_deadlines, Scr.S262) to null,
                    Triple(Sym.Schedule, R.string.wedding_day_run_sheet, Scr.S263) to null,
                    Triple(Sym.Event, R.string.wedding_calendar, Scr.S042) to null,
                    Triple(Sym.Timer, R.string.countdown_and_milestone_alerts, Scr.S264) to null,
                    Triple(Sym.Repeat, R.string.recurring_weekly_prep_tasks, Scr.S266) to
                        open.count { it.repeat != Repeat.NONE },
                    Triple(Sym.PriorityHigh, R.string.overdue_tasks_escalation, Scr.S267) to p.overdue.size,
                    Triple(Sym.Inventory2, R.string.completed_tasks_archive, Scr.S268) to p.done.size,
                    Triple(Sym.Tune, R.string.task_notification_preferences, Scr.S269) to null,
                    Triple(Sym.Summarize, R.string.tasks_summary_and_export, Scr.S270) to null,
                )
            rows(menu, { it.first.third }) { (x, n) ->
                Line(
                    t(x.second),
                    icon = x.first,
                    iconTone = Tone.SOFT,
                    value = n?.takeIf { it > 0 }?.toString(),
                    valueTone = if (x.third == Scr.S267) Tone.BAD else Tone.PLAIN,
                    arrow = true,
                    onClick = { go(x.third) },
                )
            }
        }
    }

/** Tasks and checklists together, ceremony by ceremony. [arg]: one area of work. */
@Composable
private fun ByCeremony(arg: String?) =
    WithPlans(Scr.S257) { b, p ->
        val go = LocalGo.current
        val m = model()
        if (arg != null) {
            val l = p.top.filter { it.area == arg }
            Page(
                Scr.S257,
                bottom = { MainButton(t(R.string.add_task), { go(Scr.S258, "a:$arg") }, icon = Sym.AddTask) },
            ) {
                block {
                    Figure(
                        arg.ifBlank { t(R.string.general) },
                        "${l.count { it.doneAt != null }} / ${l.size}",
                        unit = t(R.string.done),
                    )
                }
                block { m.Refusal() }
                if (l.isEmpty())
                    block { Empty(Sym.TaskAlt, t(R.string.no_tasks_yet), t(R.string.no_tasks_note), actionIcon = null) }
                else rows(l, { it.id }) { x -> TaskLine(b, p, x, m, false) { go(Scr.S259, x.id) } }
            }
        } else {
            val check = p.list(CHECK.name)
            fun of(id: String?) = p.top.filter { it.ceremonyId == id }
            fun count(id: String?): Pair<Int, Int> {
                val x = of(id)
                val c = check.filter { it.ceremonyId == id }
                return x.count { it.doneAt != null } + c.count { it.done } to x.size + c.size
            }
            val all = (b.ceremonies.map { it.id } + null).map { it to count(it) }
            val done = all.sumOf { it.second.first }
            val sum = all.sumOf { it.second.second }
            Page(Scr.S257, bottom = { MainButton(t(R.string.add_task), { go(Scr.S258) }, icon = Sym.PlaylistAdd) }) {
                block {
                    Figure(
                        t(R.string.dynamic_ceremony_checklists),
                        if (sum == 0) "—" else share(done * 10_000 / sum),
                        t(R.string.checklists_note),
                        unit = t(R.string.ready),
                    ) {
                        Meter((if (sum == 0) 0f else done / sum.toFloat()) to Tone.GOOD)
                    }
                }
                if (b.ceremonies.isEmpty())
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
                rows(all.filter { it.first != null || it.second.second > 0 }, { it.first ?: "-" }) { (id, n) ->
                    val c = b.ceremony(id)
                    Line(
                        c.label(),
                        c?.date?.let { dayMonth(it) },
                        value = "${n.first} / ${n.second}",
                        valueTone = if (n.second > 0 && n.first == n.second) Tone.GOOD else Tone.PLAIN,
                        onClick = { if (id == null) go(Scr.S256) else go(Scr.S052, id) },
                        below = {
                            if (n.second > 0) Meter(n.first / n.second.toFloat() to Tone.DARK)
                            if (id != null && check.any { it.ceremonyId == id })
                                LinkText(t(R.string.checklist), { go(Scr.S049, id) }, tone = Tone.SOFT)
                        },
                    )
                }
            }
        }
    }

/** [arg]: t: a task to change, y: a ceremony, a: an area, w: who does it, p: the task this is a part of. */
@Composable
private fun TaskForm(arg: String?) =
    WithPlans(Scr.S258) { b, p ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val bell = LocalNotifications.current
        fun known(k: String) = arg?.takeIf { it.startsWith("$k:") }?.drop(2)
        val old = p.task(known("t"))
        val f =
            rememberForm(arg) {
                mapOf(
                    "id" to (old?.id ?: newId()),
                    "title" to (old?.title ?: ""),
                    "note" to (old?.note ?: ""),
                    "area" to (old?.area ?: known("a") ?: ""),
                    "y" to (old?.ceremonyId ?: known("y") ?: ""),
                    "who" to (old?.memberId ?: known("w") ?: ""),
                    "vendor" to (old?.vendorId ?: ""),
                    "prio" to (old?.priority ?: Priority.NORMAL).name,
                    "on" to (old?.dueOn?.toString() ?: ""),
                    "at" to (old?.dueAt?.toString() ?: ""),
                    "bell" to if (old?.remind == true) "1" else "0",
                    "rep" to (old?.repeat ?: Repeat.NONE).name,
                )
            }
        val areas = p.tasks.map { it.area }.filter { it.isNotBlank() }.distinct().take(8)
        val vendor = b.vendorLine(f.or("vendor"))
        Page(
            Scr.S258,
            bottom = {
                MainButton(
                    t(R.string.save_task),
                    {
                        f.issues =
                            listOfNotNull(
                                if (f["title"].isBlank()) Issue(Problem.REQUIRED, "title") else null,
                                if ((f.flag("bell") || f["rep"] != Repeat.NONE.name) && f.date("on") == null)
                                    Issue(Problem.REQUIRED, "on")
                                else null,
                            )
                        if (f.issues.isEmpty())
                            m.send(
                                f,
                                { x ->
                                    shell.say(saved)
                                    bell.refresh()
                                    if (old == null) go.instead(Scr.S259, old?.parentId ?: known("p") ?: x)
                                    else go.back()
                                },
                            ) { w, op ->
                                val changed = old != null && (old.dueOn != f.date("on") || old.dueAt != f.time("at"))
                                m.registry.save(
                                    w,
                                    op,
                                    (old
                                            ?: Task(
                                                f["id"],
                                                w,
                                                b.wedding.mode.defaultSide,
                                                "",
                                                parentId = known("p"),
                                                position = p.tasks.size,
                                            ))
                                        .copy(
                                            title = f["title"].trim(),
                                            note = f["note"].trim(),
                                            area = f["area"].trim(),
                                            ceremonyId = f.or("y"),
                                            memberId = f.or("who"),
                                            vendorId = f.or("vendor"),
                                            priority = f.enum("prio", Priority.NORMAL),
                                            dueOn = f.date("on"),
                                            dueAt = f.time("at"),
                                            remind = f.flag("bell"),
                                            repeat = f.enum("rep", Repeat.NONE),
                                            snoozedUntil = if (changed) null else old?.snoozedUntil,
                                        ),
                                )
                            }
                    },
                    icon = Sym.CheckCircle,
                    busy = m.busy,
                )
            },
        ) {
            block { ClosedNote() }
            block {
                Panel(gap = 12.dp) {
                    Caps(t(R.string.create_or_edit_task))
                    f.Text("title", t(R.string.what_has_to_be_done))
                    f.Pick(
                        "y",
                        t(R.string.ceremony),
                        b.ceremonies.map { Option(it.id, it.label(), dayMonth(it.date)) },
                        none = t(R.string.whole_wedding),
                    )
                    f.Pick(
                        "who",
                        t(R.string.assigned_to),
                        b.members.filter { !it.archived }.map { Option(it.id, it.name, it.relation) },
                        none = t(R.string.nobody_yet),
                        addText = t(R.string.add_person),
                        onAdd = { go(Scr.S032) },
                    )
                }
            }
            block {
                Panel(gap = 12.dp) {
                    Beside(align = Alignment.Top) {
                        f.Date("on", t(R.string.due_date), Modifier.weight(1f), true)
                        f.Time("at", t(R.string.time), Modifier.weight(1f))
                    }
                    f.Toggle("bell", t(R.string.remind_me), t(R.string.remind_me_note))
                    if (f.flag("bell") && !bell.allowed())
                        Note(
                            t(R.string.notifications_are_off),
                            Sym.NotificationsOff,
                            Tone.WARN,
                            action = { SmallButton(t(R.string.open), { go(Scr.S269) }) },
                        )
                    Caps(t(R.string.repeats))
                    Chips { Repeat.entries.forEach { r -> Chip(r.label(), f["rep"] == r.name, { f["rep"] = r.name }) } }
                    Caps(t(R.string.priority))
                    Chips {
                        Priority.entries.forEach { r -> Chip(r.label(), f["prio"] == r.name, { f["prio"] = r.name }) }
                    }
                }
            }
            block {
                Panel(gap = 12.dp) {
                    f.Text("area", t(R.string.area_of_work), hint = t(R.string.area_hint))
                    if (areas.isNotEmpty()) Chips { areas.forEach { a -> Chip(a, f["area"] == a, { f["area"] = a }) } }
                    f.Pick(
                        "vendor",
                        t(R.string.vendor),
                        b.vendors.filter { !it.archived }.map { Option(it.id, it.name, it.trade) },
                        none = t(R.string.none),
                    )
                    if (vendor?.due?.isPositive == true)
                        Fact(t(R.string.linked_vendor_balance), rs(vendor.due), Tone.WARN)
                    f.Text("note", t(R.string.note), hint = t(R.string.optional), lines = 2, last = true)
                }
            }
            block { f.OtherIssues("title", "on") }
        }
    }

@Composable
private fun TaskDetail(id: String?) =
    WithPlans(Scr.S259) { b, p ->
        val go = LocalGo.current
        val m = model()
        val a = LocalActions.current
        val bell = LocalNotifications.current
        val x = p.task(id) ?: p.open.firstOrNull()
        if (x == null)
            Page(Scr.S259) {
                block {
                    Empty(
                        Sym.TaskAlt,
                        t(R.string.no_tasks_yet),
                        t(R.string.no_tasks_note),
                        t(R.string.add_task),
                        Sym.AddTask,
                    ) {
                        go(Scr.S258)
                    }
                }
            }
        else {
            val parts = p.parts(x)
            val who = b.member(x.memberId)
            val vendor = b.vendorLine(x.vendorId)
            var round by rememberSaveable { mutableIntStateOf(0) }
            val f = rememberForm("part$round") { mapOf("id" to newId()) }
            val done = x.doneAt != null
            val text =
                listOfNotNull(
                        x.title,
                        x.ceremonyId?.let { b.ceremony(it).label() },
                        x.dueOn?.let { day(it) + (x.dueAt?.let { c -> " " + clock(c) } ?: "") },
                        x.note.ifBlank { null },
                    )
                    .joinToString("\n")
            Page(
                Scr.S259,
                bottom = {
                    ButtonPair(
                        { MainButton(t(R.string.edit), { go(Scr.S258, "t:${x.id}") }, it, Sym.Edit, Kind.OUTLINE) },
                        {
                            MainButton(
                                t(if (done) R.string.reopen else R.string.done),
                                {
                                    m.send(null, { bell.refresh() }) { w, op ->
                                        if (done) m.registry.reopenTask(w, op, x.id)
                                        else m.registry.finishTask(w, op, x.id)
                                    }
                                },
                                it,
                                if (done) Sym.Undo else Sym.CheckCircle,
                                busy = m.busy,
                            )
                        },
                    )
                },
            ) {
                block {
                    Panel {
                        Beside(gap = 0.dp) {
                            Caps(
                                listOfNotNull(
                                        x.area.ifBlank { null },
                                        if (parts.isNotEmpty())
                                            t(R.string.done_of, parts.count { it.doneAt != null }, parts.size)
                                        else null,
                                    )
                                    .joinToString(" · ")
                                    .ifBlank { t(R.string.task) },
                                Modifier.weight(1f),
                            )
                            if (done) Tag(t(R.string.done), Tone.GOOD)
                            else
                                x.due(p.today)?.let {
                                    Tag(
                                        it,
                                        if (x.late(p.today)) Tone.BAD
                                        else if (x.dueOn == p.today) Tone.ACCENT else Tone.SOFT,
                                    )
                                }
                        }
                        Txt(x.title, Wl.type.headlineS)
                        if (x.note.isNotBlank()) Txt(x.note, Wl.type.body, Wl.color.soft)
                    }
                }
                block { m.Refusal() }
                if (parts.isNotEmpty())
                    rows(parts, { it.id }) { y -> TaskLine(b, p, y, m, false) { go(Scr.S258, "t:${y.id}") } }
                if (!done && x.parentId == null)
                    block {
                        Beside {
                            f.Text("title", null, Modifier.weight(1f), hint = t(R.string.add_a_step), last = true)
                            RoundButton(
                                Sym.Add,
                                t(R.string.add_a_step),
                                {
                                    if (f["title"].isBlank()) f.issues = listOf(Issue(Problem.REQUIRED, "title"))
                                    else
                                        m.send(f, { round++ }) { w, op ->
                                            m.registry.save(
                                                w,
                                                op,
                                                Task(
                                                    f["id"],
                                                    w,
                                                    x.side,
                                                    f["title"].trim(),
                                                    parentId = x.id,
                                                    ceremonyId = x.ceremonyId,
                                                    position = parts.size,
                                                ),
                                            )
                                        }
                                },
                            )
                        }
                    }
                block {
                    Rows(
                        {
                            Fact(
                                t(R.string.assigned_to),
                                who?.name ?: t(R.string.nobody_yet),
                                if (who == null) Tone.WARN else Tone.PLAIN,
                                mono = false,
                                onClick = { go(Scr.S260, "t:${x.id}") },
                            )
                        },
                        {
                            Fact(
                                t(R.string.due_date),
                                x.dueOn?.let { day(it) + (x.dueAt?.let { c -> " · " + clock(c) } ?: "") }
                                    ?: t(R.string.no_date),
                                mono = false,
                                onClick = { go(Scr.S265, x.id) },
                            )
                        },
                        {
                            Fact(
                                t(R.string.reminder),
                                if (!x.remind) t(R.string.off)
                                else
                                    x.snoozedUntil?.let { s ->
                                        moment(s).let {
                                            t(
                                                R.string.again_at,
                                                dayMonth(it.toLocalDate()) + " " + clock(it.toLocalTime()),
                                            )
                                        }
                                    } ?: t(R.string.on),
                                mono = false,
                                onClick = { go(Scr.S265, x.id) },
                            )
                        },
                        x.ceremonyId?.let { c ->
                            {
                                Fact(
                                    t(R.string.ceremony),
                                    b.ceremony(c).label(),
                                    mono = false,
                                    onClick = { go(Scr.S044, c) },
                                )
                            }
                        },
                        vendor?.let { v ->
                            {
                                Fact(
                                    t(R.string.vendor),
                                    v.vendor.name + if (v.due.isPositive) " · " + rs(v.due) else "",
                                    mono = false,
                                    onClick = { go(Scr.S119, v.vendor.id) },
                                )
                            }
                        },
                        { Fact(t(R.string.priority), x.priority.label(), mono = false) },
                        if (x.repeat != Repeat.NONE) ({ Fact(t(R.string.repeats), x.repeat.label(), mono = false) })
                        else null,
                    )
                }
                block {
                    Rows(
                        if (who != null && who.phone.isNotBlank())
                            ({
                                Line(
                                    t(R.string.message_to, who.name),
                                    icon = Sym.Send,
                                    arrow = true,
                                    onClick = { a.whatsApp(who.phone, text) },
                                )
                            })
                        else null,
                        { Line(t(R.string.share_), icon = Sym.Share, arrow = true, onClick = { a.share(text) }) },
                        {
                            val gone =
                                rememberAsk(t(R.string.delete_task), x.title, t(R.string.delete), true) {
                                    m.send(null, { go.back() }) { w, op -> m.registry.remove(w, op, x) }
                                }
                            Line(t(R.string.delete_task), icon = Sym.Delete, iconTone = Tone.SOFT, onClick = gone)
                        },
                    )
                }
            }
        }
    }

/** [arg]: t: the task to hand over. Without one it shows who has how much to do. */
@Composable
private fun Assign(arg: String?) =
    WithPlans(Scr.S260) { b, p ->
        val go = LocalGo.current
        val m = model()
        val a = LocalActions.current
        val x = p.task(arg?.takeIf { it.startsWith("t:") }?.drop(2))
        val l = b.members.filter { !it.archived }
        fun open(id: String?) = p.open.filter { it.memberId == id }
        var show by rememberSaveable { mutableStateOf<String?>(null) }
        val free = open(null)
        Page(
            Scr.S260,
            bottom = {
                MainButton(t(R.string.add_person), { go(Scr.S032) }, icon = Sym.PersonAdd, kind = Kind.OUTLINE)
            },
        ) {
            block {
                Figure(
                    t(R.string.our_family_coordinators),
                    l.size.toString(),
                    x?.let { t(R.string.who_does, it.title) } ?: t(R.string.assign_people_note),
                    unit = t(R.string.people),
                )
            }
            block { m.Refusal() }
            if (l.isEmpty())
                block {
                    Empty(Sym.Groups, t(R.string.nobody_here_yet), t(R.string.nobody_here_note), actionIcon = null)
                }
            else
                for (w0 in l) {
                    val mine = open(w0.id)
                    block(key = w0.id, gap = 8) {
                        Rows(
                            {
                                Line(
                                    w0.name,
                                    w0.relation,
                                    value = t(R.string.tasks_n, mine.size),
                                    tag = if (x?.memberId == w0.id) t(R.string.assigned_) else null,
                                    tagTone = Tone.GOOD,
                                    onClick = {
                                        if (x != null)
                                            m.send(null, { go.back() }) { w, op ->
                                                m.registry.save(w, op, x.copy(memberId = w0.id))
                                            }
                                        else if (mine.isEmpty()) go(Scr.S258, "w:${w0.id}")
                                        else show = if (show == w0.id) null else w0.id
                                    },
                                    trailing =
                                        if (w0.phone.isNotBlank() && mine.isNotEmpty() && x == null)
                                            ({
                                                val text = mine.joinToString("\n") { "☐ " + it.title }
                                                RoundButton(
                                                    Sym.Send,
                                                    t(R.string.message_to, w0.name),
                                                    { a.whatsApp(w0.phone, text) },
                                                    edge = false,
                                                )
                                            })
                                        else null,
                                )
                            },
                            *(if (show == w0.id)
                                    mine.map { y -> @Composable { TaskLine(b, p, y, m) { go(Scr.S259, y.id) } } }
                                else emptyList())
                                .toTypedArray(),
                        )
                    }
                }
            if (x == null && free.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.nobody_yet)) }
                rows(free, { "f" + it.id }) { y -> TaskLine(b, p, y, m) { go(Scr.S260, "t:${y.id}") } }
            }
        }
    }

/** Later, or on another day. A reminder that is put off doesn't change when the work is due unless that is said too. */
@Composable
private fun Snooze(id: String?) =
    WithPlans(Scr.S265) { b, p ->
        val go = LocalGo.current
        val m = model()
        val shell = LocalShell.current
        val bell = LocalNotifications.current
        val x = p.task(id) ?: p.open.firstOrNull { it.remind } ?: p.open.firstOrNull()
        if (x == null)
            Page(Scr.S265) {
                block { Empty(Sym.Snooze, t(R.string.no_tasks_yet), t(R.string.no_tasks_note), actionIcon = null) }
            }
        else {
            val now = LocalDateTime.now()
            val said = t(R.string.reminder_set)
            val f =
                rememberForm("snooze${x.id}") {
                    mapOf("on" to (x.dueOn?.toString() ?: ""), "at" to (x.dueAt?.toString() ?: ""), "move" to "0")
                }
            fun until(at: LocalDateTime) {
                m.send(
                    null,
                    {
                        shell.say(said)
                        bell.refresh()
                        go.back()
                    },
                ) { w, op ->
                    m.registry.snoozeTask(w, op, x.id, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                }
            }
            val evening = p.today.atTime(18, 0)
            val choices =
                listOfNotNull(
                    now.plusHours(1) to t(R.string.in_an_hour),
                    if (evening > now) evening to t(R.string.later_today) else null,
                    p.today.plusDays(1).atTime(9, 0) to t(R.string.tomorrow_morning),
                    p.today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atTime(10, 0) to t(R.string.next_monday),
                )
            Page(
                Scr.S265,
                bottom = {
                    MainButton(
                        t(R.string.move_the_due_date),
                        {
                            val on = f.date("on")
                            if (on == null) f.issues = listOf(Issue(Problem.REQUIRED, "on"))
                            else
                                m.send(
                                    f,
                                    {
                                        shell.say(said)
                                        bell.refresh()
                                        go.back()
                                    },
                                ) { w, op ->
                                    m.registry.save(
                                        w,
                                        op,
                                        x.copy(dueOn = on, dueAt = f.time("at"), remind = true, snoozedUntil = null),
                                    )
                                }
                        },
                        icon = Sym.Event,
                        busy = m.busy,
                    )
                },
            ) {
                block {
                    Panel {
                        Caps(t(R.string.reschedule_local_reminder))
                        Txt(x.title, Wl.type.headlineS)
                        Txt(
                            x.dueOn?.let { t(R.string.due_on, day(it)) } ?: t(R.string.no_date),
                            Wl.type.body,
                            Wl.color.soft,
                        )
                    }
                }
                if (!bell.allowed())
                    block {
                        Note(
                            t(R.string.notifications_are_off),
                            Sym.NotificationsOff,
                            Tone.WARN,
                            action = { SmallButton(t(R.string.open), { go(Scr.S269) }) },
                        )
                    }
                block(gap = 8) { SectionTitle(t(R.string.remind_me_again)) }
                rows(choices, { it.first.toString() }) { (at, n) ->
                    Line(
                        n,
                        dayMonth(at.toLocalDate()) + " · " + clock(at.toLocalTime()),
                        icon = Sym.Snooze,
                        iconTone = Tone.SOFT,
                        onClick = { until(at) },
                    )
                }
                block { m.Refusal() }
                block(gap = 8) { SectionTitle(t(R.string.another_day)) }
                block {
                    Panel(gap = 12.dp) {
                        Beside(align = Alignment.Top) {
                            f.Date("on", t(R.string.due_date), Modifier.weight(1f))
                            f.Time("at", t(R.string.time), Modifier.weight(1f))
                        }
                        b.wedding.startDate?.let { s ->
                            Chips {
                                listOf(30L, 14L, 7L, 1L)
                                    .filter { s.minusDays(it) >= p.today }
                                    .forEach { n ->
                                        Chip(
                                            t(R.string.days_before_n, n),
                                            f.date("on") == s.minusDays(n),
                                            { f["on"] = s.minusDays(n).toString() },
                                        )
                                    }
                            }
                        }
                        f.OtherIssues("on", "at")
                    }
                }
            }
        }
    }

@Composable
private fun Recurring() =
    WithPlans(Scr.S266) { b, p ->
        val go = LocalGo.current
        val m = model()
        val l = p.open.filter { it.repeat != Repeat.NONE }
        val names =
            listOf(
                Triple(t(R.string.look_at_the_budget), DayOfWeek.SUNDAY, LocalTime.of(11, 0)),
                Triple(t(R.string.call_about_replies), DayOfWeek.WEDNESDAY, LocalTime.of(19, 0)),
                Triple(t(R.string.save_a_backup), DayOfWeek.SATURDAY, LocalTime.of(20, 0)),
            )
        Page(Scr.S266, bottom = { MainButton(t(R.string.add_task), { go(Scr.S258) }, icon = Sym.Repeat) }) {
            block {
                Figure(
                    t(R.string.weekly_family_sync_cadence),
                    l.size.toString(),
                    t(R.string.recurring_note),
                    unit = t(R.string.routines),
                )
            }
            block { m.Refusal() }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.Repeat,
                        t(R.string.no_routines),
                        t(R.string.no_routines_note),
                        t(R.string.start_with_these_three),
                    ) {
                        m.send { w, op ->
                            m.registry.saveAll(
                                w,
                                op,
                                names.mapIndexed { i, (n, d, at) ->
                                    Task(
                                        newId(),
                                        w,
                                        b.wedding.mode.defaultSide,
                                        n,
                                        dueOn = p.today.with(TemporalAdjusters.nextOrSame(d)),
                                        dueAt = at,
                                        remind = true,
                                        repeat = Repeat.WEEKLY,
                                        position = p.tasks.size + i,
                                    )
                                },
                            )
                        }
                    }
                }
            else rows(l, { it.id }) { x -> TaskLine(b, p, x, m) { go(Scr.S259, x.id) } }
        }
    }

@Composable
private fun OverdueTasks() =
    WithPlans(Scr.S267) { b, p ->
        val go = LocalGo.current
        val m = model()
        val a = LocalActions.current
        val l = p.overdue
        Page(Scr.S267) {
            block {
                Figure(
                    t(R.string.attention_needed_past_due),
                    l.size.toString(),
                    t(R.string.overdue_note),
                    unit = t(R.string.overdue),
                    tone = if (l.isEmpty()) Tone.GOOD else Tone.BAD,
                )
            }
            block { m.Refusal() }
            if (l.isEmpty())
                block {
                    Empty(Sym.TaskAlt, t(R.string.nothing_overdue), t(R.string.nothing_overdue_note), actionIcon = null)
                }
            else
                cards(l, { it.id }) { x ->
                    val who = b.member(x.memberId)
                    Panel(padding = PaddingValues(12.dp)) {
                        Beside {
                            Txt(x.title, Wl.type.labelL, modifier = Modifier.weight(1f))
                            x.due(p.today)?.let { Tag(it, Tone.ACCENT) }
                        }
                        Small(
                            listOfNotNull(
                                    who?.name ?: t(R.string.nobody_yet),
                                    x.ceremonyId?.let { b.ceremony(it).label() },
                                    x.area.ifBlank { null },
                                )
                                .joinToString(" · ")
                        )
                        val text = t(R.string.please_do, x.title)
                        Chips {
                            SmallButton(
                                t(R.string.done),
                                { m.send { w, op -> m.registry.finishTask(w, op, x.id) } },
                                kind = Kind.PRIMARY,
                            )
                            if (who != null && who.phone.isNotBlank())
                                SmallButton(t(R.string.ask_), { a.whatsApp(who.phone, text) })
                            SmallButton(t(R.string.reassign), { go(Scr.S260, "t:${x.id}") }, kind = Kind.OUTLINE)
                            SmallButton(t(R.string.later), { go(Scr.S265, x.id) }, kind = Kind.OUTLINE)
                        }
                    }
                }
        }
    }

@Composable
private fun Completed() =
    WithPlans(Scr.S268) { b, p ->
        val m = model()
        val l = p.done
        var ask by rememberSaveable { mutableStateOf<String?>(null) }
        Page(Scr.S268) {
            block {
                Figure(
                    t(R.string.verified_completed_tasks),
                    l.size.toString(),
                    t(R.string.completed_note),
                    unit = t(R.string.done),
                )
            }
            block { m.Refusal() }
            if (l.isEmpty())
                block {
                    Empty(
                        Sym.Inventory2,
                        t(R.string.nothing_done_yet),
                        t(R.string.nothing_done_note),
                        actionIcon = null,
                    )
                }
            else
                rows(l, { it.id }) { x ->
                    Line(
                        x.title,
                        listOfNotNull(
                                b.member(x.memberId)?.name,
                                x.ceremonyId?.let { b.ceremony(it).label() },
                                x.area.ifBlank { null },
                            )
                            .joinToString(" · "),
                        value = moment(x.doneAt!!).let { dayMonth(it.toLocalDate()) },
                        valueTone = Tone.GOOD,
                        onClick = { ask = x.id },
                    )
                }
        }
        ask?.let { id ->
            p.task(id)?.let { x ->
                Ask(
                    t(R.string.reopen),
                    x.title,
                    t(R.string.reopen),
                    { m.send { w, op -> m.registry.reopenTask(w, op, id) } },
                    { ask = null },
                )
            }
        }
    }

@Composable
private fun Summary() =
    WithPlans(Scr.S270) { b, p ->
        val go = LocalGo.current
        val done = p.done.size
        val all = p.top.size
        Page(Scr.S270, bottom = { MainButton(t(R.string.export), { go(Scr.S284, "tasks") }, icon = Sym.Download) }) {
            block {
                Figure(
                    t(R.string.coordinator_briefing_pack),
                    all.toString(),
                    t(R.string.briefing_note),
                    unit = t(R.string.tasks),
                )
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.done),
                            value = if (all == 0) "0" else "$done (${share(done * 10_000 / all)})",
                            valueTone = Tone.GOOD,
                            onClick = { go(Scr.S268) },
                        )
                    },
                    { Line(t(R.string.open_), value = p.open.size.toString()) },
                    {
                        Line(
                            t(R.string.overdue),
                            value = p.overdue.size.toString(),
                            valueTone = if (p.overdue.isEmpty()) Tone.GOOD else Tone.BAD,
                            onClick = { go(Scr.S267) },
                        )
                    },
                    {
                        Line(
                            t(R.string.without_person),
                            value = p.open.count { it.memberId == null }.toString(),
                            onClick = { go(Scr.S260) },
                        )
                    },
                )
            }
            val by = p.top.groupBy { it.memberId }.toList().sortedByDescending { it.second.size }
            if (by.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.by_person)) }
                rows(by, { it.first ?: "-" }) { (id, l) ->
                    Line(
                        b.member(id)?.name ?: t(R.string.nobody_yet),
                        value = "${l.count { it.doneAt != null }} / ${l.size}",
                    )
                }
            }
        }
    }
