package com.wedledger.app

import android.app.LocaleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.wedledger.core.data.AppLock
import com.wedledger.core.data.Hub
import com.wedledger.core.data.ThemeChoice
import com.wedledger.core.model.Lang
import com.wedledger.core.notifications.Reminders
import com.wedledger.core.ui.At
import com.wedledger.core.ui.Bell
import com.wedledger.core.ui.Notifications
import com.wedledger.core.ui.Scr
import com.wedledger.core.ui.locale
import com.wedledger.core.ui.now
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var hub: Hub
    @Inject lateinit var lock: AppLock
    @Inject lateinit var documents: com.wedledger.core.data.DocumentStore
    @Inject lateinit var reminders: Reminders
    /** Where a tapped notification leads. It waits until the app is unlocked. */
    private val asked = MutableStateFlow<At?>(null)
    private val bell by lazy {
        Notifications(
            { reminders.allowed },
            { lifecycleScope.launch { reminders.test() } },
            { lifecycleScope.launch { reminders.refresh(false) } },
            { settings(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS, null) },
            { reminders.levels().map { (id, name, level) -> Bell(id, name, level) } },
        ) { id ->
            settings(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, id)
        }
    }

    private fun settings(action: String, channel: String?) {
        lock.openingPicker()
        startActivity(
            Intent(action).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName).apply {
                if (channel != null) putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, channel)
            }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { hub.prefs.value == null }
        takeSystemLanguage()
        if (savedInstanceState == null) lookAt(intent)
        setContent {
            val prefs = hub.prefs.now() ?: return@setContent
            val system = LocalConfiguration.current.locales[0]?.language
            val lang = prefs.lang ?: if (system == "hi") Lang.HI else Lang.EN
            val dark =
                when (prefs.theme) {
                    ThemeChoice.LIGHT -> false
                    ThemeChoice.DARK -> true
                    ThemeChoice.SYSTEM -> isSystemInDarkTheme()
                }
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val s = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(s, s)
                if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
            }
            // Totals must not be visible in the list of recent apps.
            LaunchedEffect(prefs.blockScreenshots, prefs.onboarded) {
                if (prefs.blockScreenshots && prefs.onboarded && !BuildConfig.DEBUG)
                    window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            Root(hub, lock, documents, this, lang, dark, prefs.onboarded, bell, asked, ::switchLanguage)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        lookAt(intent)
    }

    /**
     * Any app may start this one, so only the number of a screen that exists is taken from the intent, and it opens
     * nothing but that screen.
     */
    private fun lookAt(i: Intent?) {
        val s = i?.getStringExtra(Reminders.SCREEN)?.let { n -> Scr.of(n) } ?: return
        asked.value = At(s.id, i.getStringExtra(Reminders.ARG)?.take(80))
    }

    /** From Android 13 the app's language can also be chosen in the phone's settings. Both show the same choice. */
    private fun takeSystemLanguage() {
        if (Build.VERSION.SDK_INT >= 33)
            getSystemService(LocaleManager::class.java)
                .applicationLocales
                .takeIf { !it.isEmpty }
                ?.get(0)
                ?.language
                ?.let { l ->
                    lifecycleScope.launch {
                        hub.preferences.change { it.copy(lang = if (l == "hi") Lang.HI else Lang.EN) }
                    }
                }
    }

    private fun switchLanguage(lang: Lang) {
        lifecycleScope.launch {
            hub.preferences.change { it.copy(lang = lang) }
            if (Build.VERSION.SDK_INT >= 33)
                getSystemService(LocaleManager::class.java).applicationLocales = LocaleList(lang.locale)
        }
    }
}
