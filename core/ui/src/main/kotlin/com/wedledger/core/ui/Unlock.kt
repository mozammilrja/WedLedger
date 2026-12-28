package com.wedledger.core.ui

import android.app.KeyguardManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.wedledger.core.data.AppLock
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.security.PinLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Android's own fingerprint, face and screen-lock dialogs. */
class Unlock(private val activity: FragmentActivity?, val lock: AppLock?) {
    private fun can(kind: Int) = activity != null && BiometricManager.from(activity).canAuthenticate(kind) == BiometricManager.BIOMETRIC_SUCCESS
    val hasBiometrics get() = can(BIOMETRIC_STRONG) || can(BIOMETRIC_WEAK)
    val hasScreenLock get() = activity?.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    fun biometric(title: String, cancel: String, onYes: () -> Unit) = ask(BiometricPrompt.PromptInfo.Builder().setTitle(title).setNegativeButtonText(cancel).setAllowedAuthenticators(if (can(BIOMETRIC_STRONG)) BIOMETRIC_STRONG else BIOMETRIC_WEAK).setConfirmationRequired(false).build(), onYes)
    /** The phone's own PIN or pattern: the way back in when the app's PIN is forgotten. */
    fun screenLock(title: String, onYes: () -> Unit) = ask(BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL).build(), onYes)
    private fun ask(info: BiometricPrompt.PromptInfo, onYes: () -> Unit) { val a = activity ?: return; BiometricPrompt(a, ContextCompat.getMainExecutor(a), object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onYes() }).authenticate(info) }
}
val LocalUnlock = staticCompositionLocalOf { Unlock(null, null) }

/** The wedding that is being set up, kept across the steps until it is created. */
val LocalWeddingDraft = staticCompositionLocalOf<Form> { error("no draft") }

@Composable
fun PinDots(count: Int, of: Int = 4, wrong: Boolean = false) { val say = t(R.string.pin_digits_entered, count, of); Row(Modifier.clearAndSetSemantics { contentDescription = say; liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(16.dp)) { repeat(of) { i -> Box(Modifier.size(16.dp).then(if (i < count) Modifier.background(if (wrong) Wl.color.accent else Wl.color.primary, CircleShape) else Modifier.border(2.dp, Wl.color.hairline, CircleShape))) } } }

@Composable
fun PinPad(onDigit: (Char) -> Unit, onClear: () -> Unit, onBack: () -> Unit, enabled: Boolean = true, corner: (@Composable (Modifier) -> Unit)? = null) = Column(Modifier.widthIn(max = 300.dp), Arrangement.spacedBy(8.dp)) {
    @Composable fun RowScope.Key(say: String, tone: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) = Box(Modifier.weight(1f).heightIn(min = 56.dp).clip(Radius.card).background(if (tone) Wl.color.tone else Wl.color.card).then(if (tone) Modifier else Modifier.border(1.dp, Wl.color.hairline, Radius.card)).clickable(enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = say }, Alignment.Center) { content() }
    for (r in listOf("123", "456", "789")) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (d in r) Key(d.toString(), false, { onDigit(d) }) { Txt(d.toString(), Wl.type.key) } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (corner != null) corner(Modifier.weight(1f)) else Key(t(R.string.clear), true, onClear) { Txt(t(R.string.clear), Wl.type.label) }; Key("0", false, { onDigit('0') }) { Txt("0", Wl.type.key) }; val back = t(R.string.delete_last_digit); Key(back, true, onBack) { Icon(Sym.Backspace, 18.dp) } }
}

/** Shown instead of the app while it is locked. */
@Composable
fun LockScreen(lock: AppLock) {
    val unlock = LocalUnlock.current; val prefs = prefs(); val scope = rememberCoroutineScope(); var pin by rememberSaveable { mutableStateOf("") }; var message by remember { mutableStateOf<Int?>(null) }; var left by remember { mutableIntStateOf(0) }; var wait by remember { mutableLongStateOf(0L) }; var busy by remember { mutableStateOf(false) }
    val title = t(R.string.unlock_wedledger); val usePin = t(R.string.use_pin_only)
    val biometric = { unlock.biometric(title, usePin) { lock.unlocked() } }
    LaunchedEffect(Unit) { wait = withContext(Dispatchers.IO) { lock.pin.waitLeft() }; if (prefs.biometric && unlock.hasBiometrics) biometric() }
    LaunchedEffect(wait > 0) { while (wait > 0) { delay(1_000); wait = withContext(Dispatchers.IO) { lock.pin.waitLeft() } } }
    fun digit(d: Char) {
        if (busy || pin.length >= 4) return
        pin += d; message = null
        if (pin.length == 4) { busy = true; scope.launch { when (val a = withContext(Dispatchers.Default) { lock.pin.check(pin) }) { PinLock.Answer.Right -> lock.unlocked(); is PinLock.Answer.Wrong -> { message = R.string.wrong_pin_tries_left; left = a.triesLeft }; is PinLock.Answer.Wait -> { message = R.string.wrong_pin; wait = a.millis } }; delay(250); pin = ""; busy = false } }
    }
    Column(Modifier.fillMaxSize().background(Wl.color.surface).safeDrawingPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), Arrangement.End) { HeaderButtons() }
        Column(Modifier.weight(1f), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.size(10.dp).background(Wl.color.accent, CircleShape)); Txt("WedLedger", Wl.type.displayM) }; Txt(t(R.string.enter_your_pin), Wl.type.body, Wl.color.soft); PinDots(pin.length, wrong = message != null)
            Box(Modifier.heightIn(min = 40.dp).semantics { liveRegion = LiveRegionMode.Polite }, Alignment.Center) { if (wait > 0) Txt(t(R.string.try_again_in_seconds, (wait + 999) / 1000), Wl.type.body, Wl.color.bad, align = TextAlign.Center) else message?.let { Txt(if (it == R.string.wrong_pin_tries_left) t(it, left) else t(it), Wl.type.body, Wl.color.bad, align = TextAlign.Center) } }
        }
        PinPad(::digit, { pin = "" }, { pin = pin.dropLast(1) }, wait <= 0, if (prefs.biometric && unlock.hasBiometrics) { m -> Box(m.heightIn(min = 56.dp), Alignment.Center) { RoundButton(Sym.Fingerprint, title, biometric, edge = false) } } else null)
        if (unlock.hasScreenLock) LinkText(t(R.string.forgot_pin), { unlock.screenLock(title) { lock.unlocked() } }, Modifier.padding(top = 8.dp), Tone.SOFT) else Spacer(Modifier.height(24.dp))
    }
}
