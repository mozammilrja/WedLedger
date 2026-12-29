package com.wedledger.app

import android.app.Application
import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import com.wedledger.core.backup.Swap
import com.wedledger.core.common.ApplicationScope
import com.wedledger.core.common.TimeSource
import com.wedledger.core.data.AppLock
import com.wedledger.core.data.DocumentStore
import com.wedledger.core.data.PreferenceStore
import com.wedledger.core.notifications.Reminders
import com.wedledger.core.scan.FolderWatch
import com.wedledger.core.scan.ScanDesk
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltAndroidApp
class WedLedgerApp : Application(), Configuration.Provider {
    @Inject lateinit var database: com.wedledger.core.database.WedLedgerDatabase
    @Inject lateinit var lock: AppLock
    @Inject lateinit var workers: HiltWorkerFactory
    @Inject lateinit var reminders: Reminders
    @Inject @ApplicationScope lateinit var scope: CoroutineScope
    @Inject lateinit var documents: DocumentStore
    @Inject lateinit var preferences: PreferenceStore
    @Inject lateinit var time: TimeSource
    @Inject lateinit var folders: Lazy<FolderWatch>
    @Inject lateinit var scans: Lazy<ScanDesk>
    override val workManagerConfiguration
        get() = Configuration.Builder().setWorkerFactory(workers).build()

    /** A restore that was confirmed before the restart takes its place now, before anything can open the database. */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Swap(base).finish()
    }

    override fun onCreate() {
        super.onCreate()
        com.wedledger.app.cloud.startEdition(this, database, scope)
        scope.launch { if ("ids.keep" !in preferences.flow.first().flags) documents.forgetGuestIds(time.today()) }
        ProcessLifecycleOwner.get()
            .lifecycle
            .addObserver(
                object : DefaultLifecycleObserver {
                    // Whatever was changed while the app was open is taken into account for the next alarm.
                    override fun onStop(owner: LifecycleOwner) {
                        lock.left()
                        scope.launch { reminders.refresh() }
                    }

                    override fun onStart(owner: LifecycleOwner) {
                        lock.returned()
                        scope.launch {
                            delay(QUIET)
                            folders.get().look()
                            scans.get().resume()
                        }
                    }
                }
            )
    }

    /** New papers can wait until the first page stands. */
    private companion object {
        const val QUIET = 2_500L
    }
}
