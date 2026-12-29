package com.wedledger.core.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wedledger.core.common.ApplicationScope
import com.wedledger.core.common.TimeSource
import com.wedledger.core.data.Hub
import com.wedledger.core.data.PreferenceStore
import com.wedledger.core.data.Registry
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Shows reminders and wakes the app for the next one. Everything is worked out on the phone. The alarms are inexact, so
 * no special permission is needed; a reminder can come some minutes late when the phone sleeps. Android forgets alarms
 * at a restart, therefore [ReminderReceiver] sets them again.
 */
@Singleton
class Reminders
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val hub: Hub,
    private val preferences: PreferenceStore,
    private val time: TimeSource,
) {
    private val manager = NotificationManagerCompat.from(context)
    private val once = Mutex()
    private val memory = context.getSharedPreferences("shown-reminders", Context.MODE_PRIVATE)
    val allowed
        get() =
            manager.areNotificationsEnabled() &&
                (Build.VERSION.SDK_INT < 33 ||
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED)

    /** Shows what is due and sets the alarm for what comes next. Returns how many were shown. */
    suspend fun refresh(show: Boolean = true): Int = once.withLock {
        val prefs = preferences.flow.first()
        val now = time.nowMillis()
        val all = hub.everything()
        val many = all.size > 1
        val plan = all.flatMap { (b, p) -> ReminderPlan.make(b, p, prefs, time.today(), time.zone()) }
        val shown = memory.all.keys
        val due = if (show) ReminderPlan.due(plan, now, shown) else emptyList()
        var count = 0
        if (due.isNotEmpty() && allowed) {
            val texts = texts(prefs.lang)
            channels(texts)
            for (r in due.takeLast(MOST)) {
                post(r, texts, prefs.lang ?: phoneLanguage(), many)
                count++
            }
            memory
                .edit()
                .apply {
                    due.forEach { putLong(it.id, now) }
                    memory.all.forEach { (k, v) -> if ((v as? Long ?: 0) < now - KEEP) remove(k) }
                }
                .apply()
        }
        ReminderPlan.next(plan, now).let { at ->
            val alarms = context.getSystemService(AlarmManager::class.java)
            if (at == null) alarms.cancel(alarm())
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm())
        }
        count
    }

    private fun alarm() =
        PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ALARM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun phoneLanguage() = if (context.resources.configuration.locales[0]?.language == "hi") Lang.HI else Lang.EN

    private fun texts(lang: Lang?): Resources =
        if (lang == null) context.resources
        else
            context
                .createConfigurationContext(
                    Configuration(context.resources.configuration).apply {
                        setLocale(Locale.forLanguageTag(if (lang == Lang.HI) "hi-IN" else "en-IN"))
                    }
                )
                .resources

    private class Kind(val id: String, val name: Int, val high: Boolean)

    private val kinds =
        listOf(
            Kind(PAYMENTS, R.string.payments_due, true),
            Kind(TASKS, R.string.tasks, false),
            Kind(CUES, R.string.wedding_day_cues, true),
            Kind(OTHER, R.string.budget_and_backup, false),
        )

    fun channels(r: Resources = context.resources) {
        val m = context.getSystemService(NotificationManager::class.java)
        for (k in kinds) m.createNotificationChannel(
            NotificationChannel(
                    k.id,
                    r.getString(k.name),
                    if (k.high) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT,
                )
                .apply { lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE }
        )
    }

    /** Lets the user see that reminders arrive. */
    /** Each kind with the volume the user gave it in Android's settings, 0 when it is switched off. */
    fun levels(): List<Triple<String, Int, Int>> {
        channels()
        val m = context.getSystemService(NotificationManager::class.java)
        return kinds.map {
            Triple(it.id, it.name, if (allowed) m.getNotificationChannel(it.id)?.importance ?: 0 else 0)
        }
    }

    // Asked by [allowed]; Android's checker can't follow that.
    @android.annotation.SuppressLint("MissingPermission")
    suspend fun test() {
        val prefs = preferences.flow.first()
        val r = texts(prefs.lang)
        channels(r)
        if (allowed)
            manager.notify(
                TEST,
                base(TASKS, r.getString(R.string.reminders_work), r.getString(R.string.reminders_work_note), null, null)
                    .build(),
            )
    }

    private fun post(r: Reminder, texts: Resources, lang: Lang, many: Boolean) {
        fun s(id: Int, vararg a: Any) =
            String.format(
                Locale.ROOT,
                texts.getString(id).let {
                    if ('|' in it) it.split('|')[if ((a.firstOrNull() as? Number)?.toLong() == 1L) 0 else 1] else it
                },
                *a,
            )
        val (title, text) =
            when (val x = r.said) {
                is Said.Do ->
                    x.title to
                        (listOfNotNull(x.on?.let { Format.date(it, lang) }, x.at?.let { Format.time(it, lang) })
                            .joinToString(" · ")
                            .ifBlank { s(R.string.task) })
                is Said.Pay ->
                    s(R.string.payment_due_to, x.title) to Format.money(x.amount) + " · " + Format.date(x.on, lang)
                is Said.Soon ->
                    Format.time(x.at, lang) + " · " + x.title to x.who.ifBlank { s(R.string.wedding_day_cues) }
                is Said.Day ->
                    s(R.string.your_day) to
                        listOfNotNull(
                                x.tasks.takeIf { it > 0 }?.let { s(R.string.tasks_today_n, it) },
                                x.dues.takeIf { it > 0 }?.let { s(R.string.payments_today_n, it) },
                                (x.lateTasks + x.lateDues).takeIf { it > 0 }?.let { s(R.string.overdue_n, it) },
                            )
                            .joinToString(" · ")
                is Said.Spent ->
                    s(
                        if (x.bp > 10_000) R.string.budget_exceeded else R.string.budget_nearly_used,
                        if (lang == Lang.HI && x.categoryHi.isNotBlank()) x.categoryHi else x.category,
                    ) to s(R.string.used_share, "${x.bp / 100}%")
                Said.Backup -> s(R.string.time_for_a_backup) to s(R.string.time_for_a_backup_note)
            }
        val channel =
            when (r.kind) {
                ReminderKind.PAYMENT -> PAYMENTS
                ReminderKind.CUE -> CUES
                ReminderKind.BUDGET,
                ReminderKind.BACKUP -> OTHER
                else -> TASKS
            }
        val n = base(channel, title, text, r.screen, r.arg)
        if (many) n.setSubText(r.weddingTitle)
        if (r.kind == ReminderKind.TASK) {
            n.addAction(0, s(R.string.done), action(ReminderActions.DONE, r))
            n.addAction(0, s(R.string.in_an_hour), action(ReminderActions.LATER, r))
        }
        try {
            manager.notify(r.id.hashCode(), n.build())
        } catch (e: SecurityException) {
            /* The permission was withdrawn a moment ago; the reminder stays visible in the app. */
        }
    }

    /** On a locked phone only the app's name can be read, never a name or an amount. */
    private fun base(
        channel: String,
        title: String,
        text: String,
        screen: String?,
        arg: String?,
    ): NotificationCompat.Builder {
        val open =
            (context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply {
                    if (screen != null) {
                        putExtra(SCREEN, screen)
                        putExtra(ARG, arg)
                    }
                }
        val hidden =
            NotificationCompat.Builder(context, channel)
                .setSmallIcon(com.wedledger.core.notifications.R.drawable.ic_reminder)
                .setContentTitle("WedLedger")
                .build()
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(com.wedledger.core.notifications.R.drawable.ic_reminder)
            .setColor(0xFFAE0011.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    "$screen/$arg".hashCode(),
                    open,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            )
    }

    private fun action(what: String, r: Reminder) =
        PendingIntent.getBroadcast(
            context,
            (what + r.id).hashCode(),
            Intent(context, ReminderActions::class.java)
                .setAction(what)
                .putExtra(TASK, r.arg)
                .putExtra(WEDDING, r.weddingId)
                .putExtra(ID, r.id.hashCode()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun clear(id: Int) = manager.cancel(id)

    companion object {
        const val SCREEN = "screen"
        const val ARG = "arg"
        internal const val TASK = "task"
        internal const val WEDDING = "wedding"
        internal const val ID = "id"
        const val PAYMENTS = "payments"
        const val TASKS = "tasks"
        const val CUES = "cues"
        const val OTHER = "other"
        private const val TEST = 7
        private const val MOST = 8
        private const val KEEP = 40L * 86_400_000
    }
}

/** Opens the database, which needs a moment, so it isn't done inside a broadcast. */
@HiltWorker
class ReminderWorker
@AssistedInject
constructor(@Assisted context: Context, @Assisted params: WorkerParameters, private val reminders: Reminders) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        reminders.refresh()
        return Result.success()
    }

    companion object {
        fun start(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniqueWork(
                    "reminders",
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<ReminderWorker>()
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .build(),
                )
        }
    }
}

/** Alarms, and what makes them wrong or lost: a restart, an update, another clock or time zone. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in KNOWN) ReminderWorker.start(context)
    }

    companion object {
        const val ALARM = "com.wedledger.ALARM"
        private val KNOWN =
            setOf(
                ALARM,
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
            )
    }
}

/** "Done" and "in an hour" on a task's notification. Only this app can send these: the receiver isn't exported. */
@AndroidEntryPoint
class ReminderActions : BroadcastReceiver() {
    @Inject lateinit var registry: Registry
    @Inject lateinit var reminders: Reminders
    @Inject lateinit var time: TimeSource
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val task = intent.getStringExtra(Reminders.TASK) ?: return
        val wedding = intent.getStringExtra(Reminders.WEDDING) ?: return
        val what = intent.action ?: return
        val pending = goAsync()
        // Two quick taps on the same button carry the same operation id, so they count once.
        val op = "notification:$what:$task:${time.nowMillis() / 60_000}"
        scope.launch {
            try {
                if (what == DONE) registry.finishTask(wedding, op, task)
                else registry.snoozeTask(wedding, op, task, time.nowMillis() + 3_600_000L)
                reminders.clear(intent.getIntExtra(Reminders.ID, 0))
                reminders.refresh()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val DONE = "com.wedledger.TASK_DONE"
        const val LATER = "com.wedledger.TASK_LATER"
    }
}
