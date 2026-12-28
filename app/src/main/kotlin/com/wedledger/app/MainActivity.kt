package com.wedledger.app

import android.app.LocaleManager
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import com.wedledger.core.data.AppLock
import com.wedledger.core.data.Hub
import com.wedledger.core.data.ThemeChoice
import com.wedledger.core.model.Lang
import com.wedledger.core.ui.locale
import com.wedledger.core.ui.now
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var hub: Hub
    @Inject lateinit var lock: AppLock
    @Inject lateinit var documents: com.wedledger.core.data.DocumentStore

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen(); super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { hub.prefs.value == null }
        takeSystemLanguage()
        setContent {
            val prefs = hub.prefs.now() ?: return@setContent; val system = LocalConfiguration.current.locales[0]?.language
            val lang = prefs.lang ?: if (system == "hi") Lang.HI else Lang.EN; val dark = when (prefs.theme) { ThemeChoice.LIGHT -> false; ThemeChoice.DARK -> true; ThemeChoice.SYSTEM -> isSystemInDarkTheme() }
            LaunchedEffect(dark) { val clear = android.graphics.Color.TRANSPARENT; val s = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear); enableEdgeToEdge(s, s); if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false }
            // Totals must not be visible in the list of recent apps.
            LaunchedEffect(prefs.blockScreenshots, prefs.onboarded) { if (prefs.blockScreenshots && prefs.onboarded && !BuildConfig.DEBUG) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            Root(hub, lock, documents, this, lang, dark, prefs.onboarded, ::switchLanguage)
        }
    }

    /** From Android 13 the app's language can also be chosen in the phone's settings. Both show the same choice. */
    private fun takeSystemLanguage() { if (Build.VERSION.SDK_INT >= 33) getSystemService(LocaleManager::class.java).applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language?.let { l -> lifecycleScope.launch { hub.preferences.change { it.copy(lang = if (l == "hi") Lang.HI else Lang.EN) } } } }
    private fun switchLanguage(lang: Lang) { lifecycleScope.launch { hub.preferences.change { it.copy(lang = lang) }; if (Build.VERSION.SDK_INT >= 33) getSystemService(LocaleManager::class.java).applicationLocales = LocaleList(lang.locale) } }
}
