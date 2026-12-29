package com.wedledger.core.notifications

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.wedledger.core.common.TimeSource
import com.wedledger.core.data.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.model.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The Android side: alarms, notifications and what happens after a restart. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RemindersTest {
    private class Clock(var now: Long) : TimeSource {
        override fun nowMillis() = now

        override fun today(): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(now, 86_400_000L))

        override fun zone() = ZoneOffset.UTC
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val day = LocalDate.of(2027, 11, 1)

    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    private val clock = Clock(at(day, 10))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db =
        Room.inMemoryDatabaseBuilder(context, WedLedgerDatabase::class.java).allowMainThreadQueries().build()
    private val preferences = PreferenceStore(context, scope)
    private val hub = Hub(db, preferences, clock, scope, Dispatchers.IO, Dispatchers.Default)
    private val registry = Registry(Desk(db, clock))
    private val reminders = Reminders(context, hub, preferences, clock)
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val shown
        get() = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications

    @After
    fun end() {
        scope.cancel()
        db.close()
    }

    private suspend fun wedding() {
        Setup(db, clock).create(Wedding("w", "Aarav & Meera", mode = Mode.INDEPENDENT, startDate = day.plusDays(41)))
    }

    private suspend fun task(id: String, h: Int, title: String = "Call the florist") {
        registry.save(
            "w",
            newId(),
            Task(id, "w", Side.OWN, title, dueOn = day, dueAt = LocalTime.of(h, 0), remind = true),
        )
    }

    private fun allow(yes: Boolean) =
        shadowOf(context as android.app.Application).run {
            if (yes) grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            else denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        }

    @Test
    fun `the alarm goes to the next reminder and each one is shown once`(): Unit = runBlocking {
        allow(true)
        wedding()
        task("a", 12)
        task("b", 15)
        reminders.refresh()
        assertEquals(at(day, 12), alarms.peekNextScheduledAlarm()!!.triggerAtMs)
        clock.now = at(day, 12, 1)
        reminders.refresh()
        assertEquals(
            listOf("Call the florist"),
            shown
                .filter { it.extras.getString(Notification.EXTRA_TITLE) == "Call the florist" }
                .map { it.extras.getString(Notification.EXTRA_TITLE) },
        )
        assertEquals(at(day, 15), alarms.peekNextScheduledAlarm()!!.triggerAtMs)
        val n = shown.size
        assertEquals("nothing twice", 0, reminders.refresh())
        assertEquals(n, shown.size)
    }

    @Test
    fun `a locked phone shows neither names nor amounts`(): Unit = runBlocking {
        allow(true)
        wedding()
        task("a", 12, "Pay Noor ₹50,000")
        clock.now = at(day, 12, 5)
        reminders.refresh()
        val n = shown.first { "Noor" in it.extras.getString(Notification.EXTRA_TITLE).orEmpty() }
        assertEquals(Notification.VISIBILITY_PRIVATE, n.visibility)
        val outside = n.publicVersion.extras
        assertEquals("WedLedger", outside.getString(Notification.EXTRA_TITLE))
        assertNull(outside.getString(Notification.EXTRA_TEXT))
    }

    @Test
    fun `without the permission nothing breaks and the reminder isn't used up`(): Unit = runBlocking {
        allow(false)
        wedding()
        task("a", 12)
        clock.now = at(day, 12, 5)
        assertEquals(0, reminders.refresh())
        assertTrue(shown.isEmpty())
        allow(true)
        assertTrue("it is shown once it may be", reminders.refresh() > 0)
    }

    @Test
    fun `without a wedding there is no alarm`(): Unit = runBlocking {
        reminders.refresh()
        assertNull(alarms.peekNextScheduledAlarm())
    }

    @Test
    fun `a restart and another time zone set the alarms again, other messages don't`() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        fun waiting() = WorkManager.getInstance(context).getWorkInfosForUniqueWork("reminders").get().size
        ReminderReceiver().onReceive(context, Intent("com.example.SOMETHING"))
        assertEquals(0, waiting())
        for (a in
            listOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                ReminderReceiver.ALARM,
            )) {
            ReminderReceiver().onReceive(context, Intent(a))
            assertEquals(a, 1, waiting())
        }
    }
}
