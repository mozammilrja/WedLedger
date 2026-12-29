package com.wedledger.core.notifications

import com.wedledger.core.data.Plans
import com.wedledger.core.data.Prefs
import com.wedledger.core.finance.Books
import com.wedledger.core.model.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** What a reminder says. The words are put together later, in the language chosen then. */
sealed interface Said {
    data class Do(val title: String, val on: LocalDate?, val at: LocalTime?) : Said

    data class Pay(val title: String, val amount: Money, val on: LocalDate) : Said

    data class Soon(val title: String, val at: LocalTime, val who: String) : Said

    data class Day(val tasks: Int, val lateTasks: Int, val dues: Int, val lateDues: Int) : Said

    data class Spent(val category: String, val categoryHi: String, val bp: Int) : Said

    data object Backup : Said
}

enum class ReminderKind {
    TASK,
    PAYMENT,
    CUE,
    DAY,
    BUDGET,
    BACKUP,
}

/**
 * [id] stays the same however often the plan is made, so nothing is shown twice. [screen] and [arg] say what a tap
 * opens.
 */
data class Reminder(
    val id: String,
    val at: Long,
    val kind: ReminderKind,
    val said: Said,
    val screen: String,
    val arg: String? = null,
    val weddingId: String,
    val weddingTitle: String,
)

/** What can be switched off besides the choices in [Prefs]. Everything is on until somebody says otherwise. */
object ReminderFlags {
    const val NO_CUES = "reminders.no-cues"
    const val NO_BACKUP = "reminders.no-backup"
}

/**
 * Works out all reminders of one wedding for the days ahead. It only calculates, so the whole behaviour can be tested
 * without a phone.
 */
object ReminderPlan {
    val MORNING: LocalTime = LocalTime.of(9, 0)
    val DIGEST: LocalTime = LocalTime.of(8, 0)
    val QUIET_FROM: LocalTime = LocalTime.of(22, 30)
    val QUIET_UNTIL: LocalTime = LocalTime.of(6, 30)
    private const val AHEAD = 14L
    private const val PAY_BEFORE = 2L
    private const val CUE_MINUTES = 10L
    private const val BACKUP_DAYS = 7L

    fun make(b: Books, p: Plans, prefs: Prefs, today: LocalDate, zone: ZoneId): List<Reminder> {
        val out = ArrayList<Reminder>()
        val w = b.wedding
        if (w.status != WeddingStatus.ACTIVE) return out
        fun LocalDateTime.millis() = atZone(zone).toInstant().toEpochMilli()
        /**
         * At night a reminder waits for the morning. Cues of the wedding day itself don't: the celebration goes on
         * until late.
         */
        fun quiet(t: LocalDateTime) =
            if (!prefs.quietAtNight) t
            else
                when {
                    t.toLocalTime() >= QUIET_FROM -> t.toLocalDate().plusDays(1).atTime(QUIET_UNTIL)
                    t.toLocalTime() < QUIET_UNTIL -> t.toLocalDate().atTime(QUIET_UNTIL)
                    else -> t
                }
        fun add(id: String, at: Long, kind: ReminderKind, said: Said, screen: String, arg: String? = null) {
            out += Reminder("${w.id}/$id", at, kind, said, screen, arg, w.id, w.title)
        }

        if (prefs.remindTasks)
            for (t in p.tasks) if (t.doneAt == null && t.remind) {
                val snoozed = t.snoozedUntil
                val at = snoozed ?: t.dueOn?.let { quiet(it.atTime(t.dueAt ?: MORNING)).millis() } ?: continue
                add("task/${t.id}/$at", at, ReminderKind.TASK, Said.Do(t.title, t.dueOn, t.dueAt), "259", t.id)
            }
        if (prefs.remindDues)
            for (d in b.dues) {
                val on = d.on ?: continue
                if (on < today || on > today.plusDays(AHEAD + PAY_BEFORE)) continue
                val key = d.milestone?.id ?: d.expense!!.id
                val arg = d.milestone?.let { "m:${it.id}" } ?: "e:${d.expense!!.id}"
                for (day in listOf(on.minusDays(PAY_BEFORE), on)) if (day >= today)
                    add(
                        "due/$key/$day",
                        day.atTime(MORNING).millis(),
                        ReminderKind.PAYMENT,
                        Said.Pay(d.vendor?.name ?: d.title, d.amount, on),
                        "092",
                        arg,
                    )
            }
        if (ReminderFlags.NO_CUES !in prefs.flags)
            for (c in p.list("run")) {
                val on = c.date ?: b.ceremony(c.ceremonyId)?.date ?: continue
                val time = c.time ?: continue
                if (c.state == "done" || on < today.minusDays(1) || on > today.plusDays(AHEAD)) continue
                // A cue at one in the morning belongs to the evening before.
                val at = on.plusDays(if (time.hour < 4) 1 else 0).atTime(time).minusMinutes(CUE_MINUTES)
                add("cue/${c.id}/$at", at.millis(), ReminderKind.CUE, Said.Soon(c.title, time, c.person), "263", null)
            }
        if (prefs.remindTasks || prefs.remindDues)
            for (n in 0..AHEAD) {
                val day = today.plusDays(n)
                val open = if (prefs.remindTasks) p.open.filter { it.dueOn != null } else emptyList()
                val dues = if (prefs.remindDues) b.dues.filter { it.on != null } else emptyList()
                val said =
                    Said.Day(
                        open.count { it.dueOn == day },
                        open.count { it.dueOn!! < day },
                        dues.count { it.on == day },
                        dues.count { it.on!! < day },
                    )
                if (said.tasks + said.lateTasks + said.dues + said.lateDues > 0)
                    add("day/$day", day.atTime(DIGEST).millis(), ReminderKind.DAY, said, "256")
            }
        if (prefs.remindBudget)
            for (l in b.byCategory) {
                val used = l.usedBp ?: continue
                val step = listOf(10_000, 9_000, 7_500).firstOrNull { used >= it } ?: continue
                add(
                    "budget/${l.category.id}/$step",
                    today.atTime(DIGEST).millis(),
                    ReminderKind.BUDGET,
                    Said.Spent(l.category.name, l.category.nameHi, used),
                    "062",
                    l.category.id,
                )
            }
        if (ReminderFlags.NO_BACKUP !in prefs.flags && (b.expenses.isNotEmpty() || b.payments.isNotEmpty())) {
            val last =
                if (prefs.lastBackupAt > 0)
                    java.time.Instant.ofEpochMilli(prefs.lastBackupAt).atZone(zone).toLocalDate()
                else java.time.Instant.ofEpochMilli(w.createdAt).atZone(zone).toLocalDate()
            val due = last.plusDays(BACKUP_DAYS).let { if (it < today) today else it }
            add(
                "backup/$last/${java.time.temporal.ChronoUnit.WEEKS.between(last, due)}",
                due.atTime(19, 0).millis(),
                ReminderKind.BACKUP,
                Said.Backup,
                "294",
            )
        }
        return out.sortedBy { it.at }
    }

    /**
     * What has to be shown now: due, not shown before, and not older than a day, so a phone that was off doesn't pour
     * out last week's news.
     */
    fun due(plan: List<Reminder>, now: Long, shown: Set<String>): List<Reminder> = plan.filter {
        it.at <= now && it.at > now - 86_400_000L && it.id !in shown
    }

    fun next(plan: List<Reminder>, now: Long): Long? = plan.filter { it.at > now }.minOfOrNull { it.at }
}
