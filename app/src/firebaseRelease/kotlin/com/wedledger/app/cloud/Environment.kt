package com.wedledger.app.cloud

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

internal fun createCloudClient(app: Application) = FirebaseApp.initializeApp(app)?.let { connect(it) }

internal fun installAttestation(check: FirebaseAppCheck) {
    check.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance(), false)
}
