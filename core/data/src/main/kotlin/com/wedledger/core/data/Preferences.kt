package com.wedledger.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.wedledger.core.common.ApplicationScope
import com.wedledger.core.model.Lang
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeChoice {
    SYSTEM,
    LIGHT,
    DARK,
}

/**
 * The choices that belong to this phone and not to a wedding. Nothing private is in here: names and amounts are only in
 * the encrypted database.
 */
data class Prefs(
    /** Null until the user chose one; the phone's language is used until then. */
    val lang: Lang? = null,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val onboarded: Boolean = false,
    val weddingId: String? = null,
    val lockAfterMs: Long = 0,
    val biometric: Boolean = false,
    val hideAmounts: Boolean = false,
    val blockScreenshots: Boolean = true,
    val remindDues: Boolean = true,
    val remindTasks: Boolean = true,
    val remindBudget: Boolean = true,
    val quietAtNight: Boolean = true,
    val lastBackupAt: Long = 0,
    /** Off unless switched on: a scan is posted only after somebody looked at it. */
    val postSureScans: Boolean = false,
    val learnFromScans: Boolean = true,
    val keepOriginals: Boolean = true,
    val homeSections: String = "",
    val flags: Set<String> = emptySet(),
)

@Singleton
class PreferenceStore
@Inject
constructor(@ApplicationContext context: Context, @ApplicationScope scope: CoroutineScope) {
    // A damaged file must not stop the app: these are only choices, and the defaults are the careful ones.
    private val store: DataStore<Preferences> =
        PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }, scope = scope) {
            context.preferencesDataStoreFile("choices")
        }
    val flow: Flow<Prefs> = store.data.map(::read)

    private fun read(p: Preferences) =
        Prefs().let { d ->
            Prefs(
                p[LANG]?.let { runCatching { Lang.valueOf(it) }.getOrNull() },
                p[THEME]?.let { runCatching { ThemeChoice.valueOf(it) }.getOrNull() } ?: d.theme,
                p[b("onboarded")] ?: d.onboarded,
                p[WEDDING],
                p[LOCK_AFTER] ?: d.lockAfterMs,
                p[b("biometric")] ?: d.biometric,
                p[b("hideAmounts")] ?: d.hideAmounts,
                p[b("blockScreenshots")] ?: d.blockScreenshots,
                p[b("remindDues")] ?: d.remindDues,
                p[b("remindTasks")] ?: d.remindTasks,
                p[b("remindBudget")] ?: d.remindBudget,
                p[b("quietAtNight")] ?: d.quietAtNight,
                p[LAST_BACKUP] ?: 0,
                p[b("postSureScans")] ?: d.postSureScans,
                p[b("learnFromScans")] ?: d.learnFromScans,
                p[b("keepOriginals")] ?: d.keepOriginals,
                p[SECTIONS] ?: "",
                p[FLAGS]?.split(',')?.filterTo(HashSet()) { it.isNotBlank() } ?: emptySet(),
            )
        }

    suspend fun change(f: (Prefs) -> Prefs) {
        store.edit { p ->
            val n = f(read(p))
            if (n.lang != null) p[LANG] = n.lang.name else p.remove(LANG)
            p[THEME] = n.theme.name
            if (n.weddingId != null) p[WEDDING] = n.weddingId else p.remove(WEDDING)
            p[LOCK_AFTER] = n.lockAfterMs
            p[LAST_BACKUP] = n.lastBackupAt
            p[SECTIONS] = n.homeSections
            p[FLAGS] = n.flags.joinToString(",")
            for ((k, v) in
                listOf(
                    "onboarded" to n.onboarded,
                    "biometric" to n.biometric,
                    "hideAmounts" to n.hideAmounts,
                    "blockScreenshots" to n.blockScreenshots,
                    "remindDues" to n.remindDues,
                    "remindTasks" to n.remindTasks,
                    "remindBudget" to n.remindBudget,
                    "quietAtNight" to n.quietAtNight,
                    "postSureScans" to n.postSureScans,
                    "learnFromScans" to n.learnFromScans,
                    "keepOriginals" to n.keepOriginals,
                )) p[b(k)] = v
        }
    }

    private fun b(name: String) = booleanPreferencesKey(name)

    private companion object {
        val LANG = stringPreferencesKey("lang")
        val THEME = stringPreferencesKey("theme")
        val WEDDING = stringPreferencesKey("wedding")
        val LOCK_AFTER = longPreferencesKey("lockAfter")
        val LAST_BACKUP = longPreferencesKey("lastBackup")
        val SECTIONS = stringPreferencesKey("homeSections")
        val FLAGS = stringPreferencesKey("flags")
    }
}
