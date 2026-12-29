package com.wedledger.app.cloud

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.wedledger.app.BuildConfig

internal fun createCloudClient(app: Application): CloudClient? {
    if (!BuildConfig.FIREBASE_EMULATORS) return FirebaseApp.initializeApp(app)?.let { connect(it) }
    // Non-default app keeps test sessions separate and avoids configuring diagnostics for the demo project.
    val demo =
        FirebaseOptions.Builder()
            .setProjectId("demo-wedledger")
            .setApplicationId("demo-wedledger")
            .setApiKey("demo-wedledger")
            .build()
    val instance = FirebaseApp.initializeApp(app, demo, "wedledger-emulators")
    return connect(instance, local = true).apply {
        auth.useEmulator("10.0.2.2", 9099)
        store.useEmulator("10.0.2.2", 8080)
    }
}

internal fun installAttestation(check: FirebaseAppCheck) {
    check.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance(), false)
}
