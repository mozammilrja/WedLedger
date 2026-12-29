package com.wedledger.app

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.wedledger.core.data.AppLock
import com.wedledger.core.data.Hub
import com.wedledger.core.data.ThemeChoice
import com.wedledger.core.designsystem.*
import com.wedledger.core.model.Lang
import com.wedledger.core.ui.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The whole app in one composition: theme, language, lock, navigation and messages. */
@Composable
fun Root(
    hub: Hub,
    lock: AppLock,
    documents: com.wedledger.core.data.DocumentStore,
    activity: FragmentActivity,
    lang: Lang,
    dark: Boolean,
    onboarded: Boolean,
    bell: Notifications,
    asked: MutableStateFlow<At?>,
    setLanguage: (Lang) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    val screens = remember { allScreens() }
    // The texts and the formats of Android's own date picker follow the language chosen here.
    val base = LocalConfiguration.current
    val texts = remember(lang, base) { context.texts(lang) }
    val shell =
        remember(lang, dark) {
            Shell(
                { setLanguage(if (lang == Lang.EN) Lang.HI else Lang.EN) },
                {
                    scope.launch {
                        hub.preferences.change { it.copy(theme = if (dark) ThemeChoice.LIGHT else ThemeChoice.DARK) }
                    }
                },
                { scope.launch { hub.preferences.change { it.copy(hideAmounts = false) } } },
            ) { text, action, back ->
                scope.launch {
                    messages.currentSnackbarData?.dismiss()
                    if (
                        messages.showSnackbar(
                            text,
                            action,
                            duration = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long,
                        ) == SnackbarResult.ActionPerformed
                    )
                        back()
                }
            }
        }
    CompositionLocalProvider(
        LocalAmounts provides
            hub.prefs.now().let { p ->
                remember(p?.hideAmounts, p?.flags) {
                    Amounts(p?.hideAmounts == true, "show.paise" in p?.flags.orEmpty())
                }
            },
        LocalTexts provides texts,
        LocalConfiguration provides texts.configuration,
        LocalHub provides hub,
        LocalShell provides shell,
        LocalAccountEntry provides { location -> com.wedledger.app.cloud.AccountEntry(location) },
        LocalNotifications provides bell,
        LocalCloudPages provides com.wedledger.app.cloud.HAS_CLOUD,
        LocalStanding provides com.wedledger.app.cloud.standing(hub.weddingId.collectAsState(null).value),
        LocalUnlock provides remember { Unlock(activity, lock) },
        LocalActions provides remember { Actions(activity, documents, lock) },
    ) {
        WedLedgerTheme(dark, lang) {
            val nav = rememberNavController()
            val go = remember(nav) { Go(nav) }
            val held = rememberSaveableStateHolder()
            val first = rememberSaveable { if (onboarded) Scr.S021.id else Scr.S001.id }
            val draft = rememberForm("wedding draft") { emptyMap() }
            Box(Modifier.fillMaxSize().background(Wl.color.surface)) {
                // While locked nothing of the app is in the composition: no dialog, no text for a screen reader. What
                // was open and typed is kept and comes back.
                if (lock.locked.now()) LockScreen(lock)
                else
                    held.SaveableStateProvider("app") {
                        CompositionLocalProvider(LocalGo provides go, LocalWeddingDraft provides draft) {
                            val goal = asked.now()
                            LaunchedEffect(goal) {
                                if (goal != null && onboarded) {
                                    asked.value = null
                                    nav.navigate(goal)
                                }
                            }
                            val enterEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
                            val exitEase = CubicBezierEasing(0.3f, 0f, 1f, 1f)
                            NavHost(
                                nav,
                                At(first),
                                enterTransition = {
                                    slideInHorizontally(tween(240, easing = enterEase)) { it / 12 } + fadeIn(tween(240))
                                },
                                exitTransition = { fadeOut(tween(180, easing = exitEase)) },
                                popEnterTransition = { fadeIn(tween(240, easing = enterEase)) },
                                popExitTransition = { fadeOut(tween(180, easing = exitEase)) },
                            ) {
                                composable<At> { e ->
                                    val at = e.toRoute<At>()
                                    Scr.of(at.screen)?.let { s -> screens[s]?.invoke(at.arg) }
                                }
                            }
                        }
                    }
                // Below the header and not over the buttons at the bottom, so the next thing can be saved at once. Only
                // its own button takes touches.
                SnackbarHost(
                    messages,
                    Modifier.align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(start = 16.dp, top = 68.dp, end = 16.dp),
                ) { d ->
                    Message(d.visuals.message, d.visuals.actionLabel, d::performAction)
                }
            }
        }
    }
}

@Composable
private fun Message(text: String, action: String?, onAction: () -> Unit) {
    val phone = LocalHapticFeedback.current
    LaunchedEffect(text) { phone.performHapticFeedback(HapticFeedbackType.Confirm) }
    Row(
        Modifier.widthIn(max = 480.dp)
            .background(Wl.color.inverse, Radius.field)
            .padding(start = 16.dp, end = if (action == null) 16.dp else 4.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Txt(text, Wl.type.labelL, Wl.color.onInverse, Modifier.weight(1f, fill = false).padding(vertical = 12.dp))
        if (action != null)
            Box(
                Modifier.heightIn(min = 48.dp)
                    .clip(Radius.pill)
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 12.dp),
                Alignment.Center,
            ) {
                Txt(action, Wl.type.labelL, Wl.color.onInverse)
            }
    }
}
