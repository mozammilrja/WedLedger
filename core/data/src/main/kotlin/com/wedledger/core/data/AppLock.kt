package com.wedledger.core.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.wedledger.core.common.ApplicationScope
import com.wedledger.core.security.PinLock
import com.wedledger.core.security.RelockPolicy
import com.wedledger.core.security.SecretFile
import com.wedledger.core.security.Wrapper
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Whether the app is locked. It starts locked as soon as there is a PIN, and locks again when it was away longer than
 * the user allows.
 */
@Singleton
class AppLock
@Inject
constructor(
    @ApplicationContext private val context: Context,
    wrapper: Wrapper,
    preferences: PreferenceStore,
    @ApplicationScope scope: CoroutineScope,
) {
    val pin =
        PinLock(
            SecretFile(File(context.noBackupFilesDir, "pin"), wrapper),
            SystemClock::elapsedRealtime,
            { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0).toLong() },
        )
    private val lockAfter = preferences.flow.map { it.lockAfterMs }.stateIn(scope, SharingStarted.Eagerly, 0)
    private val state = MutableStateFlow(pin.isSet)
    val locked: StateFlow<Boolean> = state
    private var leftAt = 0L
    private var pickerAt = 0L

    /** A camera, file picker or share sheet the app itself opened isn't leaving it. */
    fun openingPicker() {
        pickerAt = SystemClock.elapsedRealtime()
    }

    fun left() {
        leftAt = SystemClock.elapsedRealtime()
    }

    fun returned() {
        if (pin.isSet && RelockPolicy.shouldLock(SystemClock.elapsedRealtime(), leftAt, lockAfter.value, pickerAt))
            state.value = true
        leftAt = 0
        pickerAt = 0
    }

    fun lockNow() {
        if (pin.isSet) state.value = true
    }

    fun unlocked() {
        pin.clearTries()
        state.value = false
    }
}
