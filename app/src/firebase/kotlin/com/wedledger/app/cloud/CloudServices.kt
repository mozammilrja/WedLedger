package com.wedledger.app.cloud

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Optional cloud transport. Keep Room as the only durable local copy of wedding records. */
internal class CloudClient(
    val auth: FirebaseAuth,
    val store: FirebaseFirestore,
    val isLocal: Boolean,
    val attestation: FirebaseAppCheck?,
)

internal fun connect(app: FirebaseApp, local: Boolean = false): CloudClient {
    val check = if (local) null else FirebaseAppCheck.getInstance(app).also(::installAttestation)
    val store = FirebaseFirestore.getInstance(app)
    store.firestoreSettings =
        FirebaseFirestoreSettings.Builder().setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
    return CloudClient(FirebaseAuth.getInstance(app), store, local, check)
}

@Volatile
internal var client: CloudClient? = null
    private set

fun authOrNull(): FirebaseAuth? = client?.auth

fun firestoreOrNull(): FirebaseFirestore? = client?.store

private val current = MutableStateFlow<FirebaseUser?>(null)
val accountState: StateFlow<FirebaseUser?> = current.asStateFlow()

/** Cloud-only hints. No flag gates access to the local ledger. */
data class CloudSettings(
    val syncEnabled: Boolean = true,
    val intervalMinutes: Long = 360,
    val messageEn: String = "",
    val messageHi: String = "",
    val minimumVersionCode: Long = 0,
)

private val settings = MutableStateFlow(CloudSettings())
val cloudSettings: StateFlow<CloudSettings> = settings.asStateFlow()

private fun FirebaseRemoteConfig.readSettings() {
    settings.value =
        CloudSettings(
            syncEnabled = getBoolean("sync_enabled"),
            intervalMinutes = getLong("sync_interval_minutes").coerceIn(60L, 1440L),
            messageEn = getString("maintenance_message_en").take(300),
            messageHi = getString("maintenance_message_hi").take(300),
            minimumVersionCode = getLong("minimum_version_code").coerceAtLeast(0L),
        )
}

private fun refreshSettings() {
    val config = FirebaseRemoteConfig.getInstance()
    val defaults =
        mapOf<String, Any>(
            "sync_enabled" to true,
            "sync_interval_minutes" to CloudSettings().intervalMinutes,
            "maintenance_message_en" to "",
            "maintenance_message_hi" to "",
            "minimum_version_code" to 0L,
        )
    val options =
        FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(43_200)
            .setFetchTimeoutInSeconds(10)
            .build()
    config.setDefaultsAsync(defaults).addOnSuccessListener {
        config.readSettings()
        config.setConfigSettingsAsync(options).addOnSuccessListener {
            config.fetchAndActivate().addOnSuccessListener { config.readSettings() }
        }
    }
}

/** Called once from Application.onCreate, before any worker or screen obtains the transport. */
fun startFirebase(app: Application) {
    if (client != null) return
    val connected = runCatching { createCloudClient(app) }.getOrNull() ?: return
    client = connected
    current.value = connected.auth.currentUser
    connected.auth.addAuthStateListener { auth ->
        val user = auth.currentUser
        current.value = user
        if (!connected.isLocal) {
            connected.attestation?.setTokenAutoRefreshEnabled(user != null)
            if (user != null) runCatching { refreshSettings() }
        }
    }
}
