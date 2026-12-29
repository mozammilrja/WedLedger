package com.wedledger.core.notifications

import com.wedledger.core.data.Plans
import com.wedledger.core.data.Prefs
import com.wedledger.core.finance.Books
import com.wedledger.core.finance.MoneyRecords
import com.wedledger.core.model.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class ReminderPlanTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2027, 11, 1)
    private val w =
        Wedding(
            "w",
            "Aarav & Meera",
            mode = Mode.INDEPENDENT,
            startDate = LocalDate.of(2027, 12, 12),
            createdAt = at(today.minusDays(3), 10),
        )

    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    private fun books(f: (MoneyRecords) -> MoneyRecords = { it }) = Books(f(MoneyRecords(w)), today)

    private fun task(id: String, on: LocalDate?, time: LocalTime? = null, f: (Task) -> Task = { it }) =
        f(Task(id, "w", Side.OWN, "Task $id", dueOn = on, dueAt = time, remind = true))

    private fun make(
        tasks: List<Task> = emptyList(),
        lines: List<RegisterLine> = emptyList(),
        prefs: Prefs = Prefs(),
        b: Books = books(),
    ) = ReminderPlan.make(b, Plans(tasks, lines, Mode.INDEPENDENT, today), prefs, today, zone)

    private fun List<Reminder>.of(k: ReminderKind) = filter { it.kind == k }

    @Test
    fun `a task reminds at its hour, or in the morning when it has none`() {
        val l =
            make(
                    listOf(
                        task("a", today, LocalTime.of(16, 30)),
                        task("b", today.plusDays(1)),
                        task("c", today) { it.copy(remind = false) },
                        task("d", today) { it.copy(doneAt = 5) },
                    )
                )
                .of(ReminderKind.TASK)
        assertEquals(listOf(at(today, 16, 30), at(today.plusDays(1), 9)), l.map { it.at })
        assertEquals("259" to "a", l[0].screen to l[0].arg)
    }

    @Test
    fun `nobody is woken at night`() {
        val l =
            make(listOf(task("a", today, LocalTime.of(23, 0)), task("b", today, LocalTime.of(5, 0))))
                .of(ReminderKind.TASK)
        assertEquals(setOf(at(today.plusDays(1), 6, 30), at(today, 6, 30)), l.map { it.at }.toSet())
        assertEquals(
            at(today, 23),
            make(listOf(task("a", today, LocalTime.of(23, 0))), prefs = Prefs(quietAtNight = false))
                .of(ReminderKind.TASK)
                .single()
                .at,
        )
    }

    @Test
    fun `a snoozed task comes back when it was told to`() {
        val until = at(today, 18)
        val l =
            make(listOf(task("a", today.minusDays(2)) { it.copy(snoozedUntil = until) })).of(ReminderKind.TASK).single()
        assertEquals(until, l.at)
    }

    @Test
    fun `a payment is announced two days before and on the day`() {
        val m = { d: Long -> Milestone("m$d", "w", Side.OWN, "Venue balance", 50_000.rupees, today.plusDays(d)) }
        val l = make(b = books { it.copy(milestones = listOf(m(5), m(1), m(-3))) }).of(ReminderKind.PAYMENT)
        assertEquals(
            listOf(at(today.plusDays(1), 9), at(today.plusDays(3), 9), at(today.plusDays(5), 9)),
            l.map { it.at }.sorted(),
        )
        assertTrue("what is overdue is in the daily overview instead", l.none { it.arg == "m:m-3" })
        assertTrue(
            make(b = books { it.copy(milestones = listOf(m(5))) }, prefs = Prefs(remindDues = false))
                .of(ReminderKind.PAYMENT)
                .isEmpty()
        )
    }

    @Test
    fun `a cue after midnight belongs to the evening before`() {
        fun cue(h: Int, state: String = "planned") =
            RegisterLine("c$h", "w", Side.OWN, "run", "Vidaai", date = today, time = LocalTime.of(h, 30), state = state)
        val l = make(lines = listOf(cue(19), cue(1), cue(12, "done"))).of(ReminderKind.CUE)
        assertEquals(listOf(at(today, 19, 20), at(today.plusDays(1), 1, 20)), l.map { it.at })
        assertTrue(
            make(lines = listOf(cue(19)), prefs = Prefs(flags = setOf(ReminderFlags.NO_CUES)))
                .of(ReminderKind.CUE)
                .isEmpty()
        )
    }

    @Test
    fun `the morning overview counts what is due and late, and stays silent on empty days`() {
        val l = make(listOf(task("a", today), task("b", today.minusDays(4)))).of(ReminderKind.DAY)
        assertEquals(Said.Day(1, 1, 0, 0), l.first().said)
        assertEquals(at(today, 8), l.first().at)
        assertTrue(make().of(ReminderKind.DAY).isEmpty())
    }

    @Test
    fun `a budget warns once for each threshold`() {
        val c = Category("v", "w", "Venue", cap = 100_000.rupees)
        fun spent(x: Int) = books {
            it.copy(
                categories = listOf(c),
                expenses = listOf(Expense("e", "w", Side.OWN, "Hall", x.rupees, today, "v")),
            )
        }
        assertTrue(make(b = spent(70_000)).of(ReminderKind.BUDGET).isEmpty())
        val a = make(b = spent(92_000)).of(ReminderKind.BUDGET).single()
        val same = make(b = spent(95_000)).of(ReminderKind.BUDGET).single()
        val over = make(b = spent(101_000)).of(ReminderKind.BUDGET).single()
        assertEquals("the same threshold isn't said again", a.id, same.id)
        assertNotEquals(a.id, over.id)
    }

    @Test
    fun `nothing is shown twice and nothing old is poured out`() {
        val p =
            listOf(1L, 50L, 100L).map {
                Reminder("r$it", it * 3_600_000, ReminderKind.TASK, Said.Backup, "1", null, "w", "")
            }
        val now = 60 * 3_600_000L
        assertEquals(listOf("r50"), ReminderPlan.due(p, now, emptySet()).map { it.id })
        assertTrue(ReminderPlan.due(p, now, setOf("r50")).isEmpty())
        assertEquals(100 * 3_600_000L, ReminderPlan.next(p, now))
        assertNull(ReminderPlan.next(p, now * 2))
    }

    @Test
    fun `a closed wedding is silent`() =
        assertTrue(
            ReminderPlan.make(
                    Books(MoneyRecords(w.copy(status = WeddingStatus.CLOSED)), today),
                    Plans(listOf(task("a", today)), emptyList(), Mode.INDEPENDENT, today),
                    Prefs(),
                    today,
                    zone,
                )
                .isEmpty()
        )
}
