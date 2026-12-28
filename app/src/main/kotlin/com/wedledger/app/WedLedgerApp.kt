package com.wedledger.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import com.wedledger.core.common.ApplicationScope
import com.wedledger.core.data.AppLock
import com.wedledger.core.notifications.Reminders
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class WedLedgerApp : Application(), Configuration.Provider {
    @Inject lateinit var lock: AppLock
    @Inject lateinit var workers: HiltWorkerFactory
    @Inject lateinit var reminders: Reminders
    @Inject @ApplicationScope lateinit var scope: CoroutineScope
    override val workManagerConfiguration get() = Configuration.Builder().setWorkerFactory(workers).build()

    override fun onCreate() {
        super.onCreate()
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver { 
            // Whatever was changed while the app was open is taken into account for the next alarm.
            override fun onStop(owner: LifecycleOwner) { lock.left(); scope.launch { reminders.refresh() } }
            override fun onStart(owner: LifecycleOwner) = lock.returned() })
    }
}
