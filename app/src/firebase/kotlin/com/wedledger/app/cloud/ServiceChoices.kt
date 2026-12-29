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
import com.wedledger.core.model.Lang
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
    val hi = LocalLang.current == Lang.HI
    fun tr(en: String, hindi: String) = if (hi) hindi else en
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
            tr(
                "Could not finish. Check connectivity and notification permissions, then retry.",
                "काम पूरा नहीं हुआ। कनेक्शन और सूचना की अनुमति जाँचकर फिर कोशिश करें।",
            ),
            tone = Tone.WARN,
        )
    SwitchLine(
        tr("WedLedger announcements", "WedLedger की घोषणाएँ"),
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
        tr(
            "Register this installation with Firebase Messaging for public updates. Local reminders work separately.",
            "सार्वजनिक अपडेट के लिए इस फ़ोन को Firebase Messaging में दर्ज करें। स्थानीय रिमाइंडर अलग काम करते हैं।",
        ),
        enabled = !busy,
    )
    if (disabledRemotely && !busy)
        MainButton(
            tr("Retry removing device registration", "फ़ोन का पंजीकरण हटाने की फिर कोशिश करें"),
            { announcements(false) },
            kind = Kind.OUTLINE,
        )
    SwitchLine(
        tr("Performance monitoring", "ऐप की गति की जाँच"),
        perf,
        { allowed ->
            performance.setPerformanceCollectionEnabled(allowed)
            perf = performance.isPerformanceCollectionEnabled
        },
        tr(
            "Share app timing, device information and an installation identifier with Firebase on this phone.",
            "इस फ़ोन पर ऐप का समय, डिवाइस की जानकारी और इंस्टॉलेशन की पहचान Firebase से साझा करें।",
        ),
        enabled = !busy,
    )
    Rule()
    Txt(tr("Crash reports", "क्रैश रिपोर्ट"), Wl.type.title)
    if (unsent) {
        Txt(
            tr(
                "Crashlytics has saved crash reports on this phone. Sending shares crash details, stack traces, device information and an installation identifier once.",
                "Crashlytics की क्रैश रिपोर्ट इस फ़ोन पर हैं। भेजने पर क्रैश की जानकारी, स्टैक ट्रेस, डिवाइस की जानकारी और इंस्टॉलेशन की पहचान एक बार साझा होगी।",
            )
        )
        MainButton(
            tr("Send saved reports once", "सहेजी रिपोर्ट एक बार भेजें"),
            {
                crashes.sendUnsentReports()
                unsent = false
            },
        )
        MainButton(
            tr("Discard reports", "रिपोर्ट मिटाएँ"),
            {
                crashes.deleteUnsentReports()
                unsent = false
            },
            kind = Kind.OUTLINE,
        )
    } else
        Txt(
            tr(
                "Automatic uploads are off. No saved reports to send.",
                "रिपोर्ट अपने आप नहीं भेजी जाती। भेजने के लिए कोई सहेजी रिपोर्ट नहीं है।",
            ),
            Wl.type.body,
            Wl.color.soft,
        )
    Rule()
    MainButton(
        tr("Check app attestation", "ऐप का सत्यापन जाँचें"),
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
    if (attested) Note(tr("App Check token available.", "App Check टोकन उपलब्ध है।"), tone = Tone.GOOD)
}
