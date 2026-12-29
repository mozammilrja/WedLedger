package com.wedledger.app.cloud

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.google.firebase.perf.FirebasePerformance
import com.wedledger.app.MainActivity
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.ui.LocalTexts
import com.wedledger.core.ui.SwitchLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Only generic administrative notifications. No data message can navigate to or edit a wedding. */
class AnnouncementService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val notification = message.notification ?: return
        if (!FirebaseMessaging.getInstance().isAutoInitEnabled) return
        if (
            Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        )
            return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = "announcements"
        manager.createNotificationChannel(
            NotificationChannel(channel, "WedLedger", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val notice =
            NotificationCompat.Builder(this, channel)
                .setSmallIcon(com.wedledger.core.notifications.R.drawable.ic_reminder)
                .setContentTitle(notification.title?.take(80) ?: "WedLedger")
                .setContentText(notification.body?.take(200))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        manager.notify(channel, 1, notice)
    }
}

@Composable
internal fun ServiceChoices() {
    val say = LocalTexts.current
    fun words(id: Int) = say.getString(id)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fcm = remember { FirebaseMessaging.getInstance() }
    val performance = remember { FirebasePerformance.getInstance() }
    val crashes = remember { FirebaseCrashlytics.getInstance() }
    var enabled by remember { mutableStateOf(fcm.isAutoInitEnabled) }
    var perf by remember { mutableStateOf(performance.isPerformanceCollectionEnabled) }
    var unsent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var issue by remember { mutableStateOf(false) }
    var attested by remember { mutableStateOf(false) }
    var disabledRemotely by remember { mutableStateOf(false) }

    fun run(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        issue = false
        scope.launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                issue = true
            } finally {
                busy = false
            }
        }
    }
    fun announcements(value: Boolean) {
        run {
            if (value) {
                fcm.register().await()
                fcm.isAutoInitEnabled = true
                enabled = true
            } else {
                fcm.isAutoInitEnabled = false
                enabled = false
                disabledRemotely = true
                fcm.unregister().await()
            }
            disabledRemotely = false
        }
    }
    val prompt =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) announcements(true) else issue = true
        }
    LaunchedEffect(crashes) {
        crashes.checkForUnsentReports().addOnSuccessListener { unsent = it }
    }
    if (issue)
        Note(
            words(R.string.could_not_finish_check_connectivity_and),
            tone = Tone.WARN,
        )
    SwitchLine(
        words(R.string.wedledger_announcements),
        enabled,
        { allow ->
            if (
                allow &&
                    Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
            )
                prompt.launch(Manifest.permission.POST_NOTIFICATIONS)
            else announcements(allow)
        },
        words(R.string.register_this_installation_with_firebase),
        enabled = !busy,
    )
    if (disabledRemotely && !busy)
        MainButton(
            words(R.string.retry_removing_device_registration),
            { announcements(false) },
            kind = Kind.OUTLINE,
        )
    SwitchLine(
        words(R.string.performance_monitoring),
        perf,
        { allowed ->
            performance.setPerformanceCollectionEnabled(allowed)
            perf = performance.isPerformanceCollectionEnabled
        },
        words(R.string.share_app_timing_device_information_and_an),
        enabled = !busy,
    )
    Rule()
    Txt(words(R.string.crash_reports), Wl.type.title)
    if (unsent) {
        Txt(words(R.string.crashlytics_has_saved_crash_reports_on_this))
        MainButton(
            words(R.string.send_saved_reports_once),
            {
                crashes.sendUnsentReports()
                unsent = false
            },
        )
        MainButton(
            words(R.string.discard_reports),
            {
                crashes.deleteUnsentReports()
                unsent = false
            },
            kind = Kind.OUTLINE,
        )
    } else
        Txt(
            words(R.string.automatic_uploads_are_off_no_saved_reports_to),
            Wl.type.body,
            Wl.color.soft,
        )
    Rule()
    MainButton(
        words(R.string.check_app_attestation),
        {
            run {
                attested = false
                val check = checkNotNull(client?.attestation)
                val proof = check.getAppCheckToken(false).await()
                attested = proof.token.isNotBlank() && proof.expireTimeMillis > System.currentTimeMillis()
                issue = !attested
            }
        },
        kind = Kind.OUTLINE,
        busy = busy,
    )
    if (attested) Note(words(R.string.app_check_token_available), tone = Tone.GOOD)
}
