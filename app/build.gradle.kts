import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Release signing comes from outside git (docs/SIGNING_GUIDE.md): an untracked file release-keystore.properties with
// storeFile, storePassword, keyAlias and keyPassword, or the environment variables WL_KEYSTORE_FILE,
// WL_KEYSTORE_PASSWORD, WL_KEY_ALIAS and WL_KEY_PASSWORD. Without them the release stays unsigned.
// -Psigning=upload-keystore takes upload-keystore.properties instead: the key that only proves uploads to Google Play.
val signingFile = providers.gradleProperty("signing").getOrElse("release-keystore")
val signing =
    Properties().apply {
        val file = rootProject.file("$signingFile.properties")
        if (file.exists()) file.inputStream().use { load(it) }
        else if (signingFile != "release-keystore") throw GradleException("$signingFile.properties is missing")
        if (signingFile == "release-keystore")
            for ((env, key) in
                listOf(
                    "WL_KEYSTORE_FILE" to "storeFile",
                    "WL_KEYSTORE_PASSWORD" to "storePassword",
                    "WL_KEY_ALIAS" to "keyAlias",
                    "WL_KEY_PASSWORD" to "keyPassword",
                )) System.getenv(env)?.let { setProperty(key, it) }
        if (isNotEmpty()) {
            val lacking =
                listOf("storeFile", "storePassword", "keyAlias", "keyPassword").filter {
                    getProperty(it).isNullOrBlank()
                }
            if (lacking.isNotEmpty()) throw GradleException("Release signing lacks: $lacking")
            // One leaked key must never cost two apps.
            if (listOf("storeFile", "keyAlias").any { "buildledger" in getProperty(it).lowercase() })
                throw GradleException("WedLedger has a key of its own; BuildLedger's must not sign it")
        }
    }

android {
    namespace = "com.wedledger.app"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.wedledger.app"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "com.wedledger.app.TestRunner"
    }
    signingConfigs {
        if (signing.isNotEmpty())
            create("release") {
                storeFile = rootProject.file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
    }
    flavorDimensions += "backend"
    productFlavors {
        create("offline") { dimension = "backend" }
        create("firebase") { dimension = "backend" }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        // For automated tests and screenshots: its own application id, so it never touches the data of an installed
        // app.
        create("verify") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".verify"
            versionNameSuffix = "-verify"
            matchingFallbacks += listOf("debug")
        }
        release {
            // Phones only. The x86 libraries are for emulators and would add some 30 MB.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            // scripts/release_try.sh starts the shrunk app on an emulator. Such a build is never handed over:
            // scripts/release_check.py refuses it.
            if (providers.gradleProperty("emulatorAbi").isPresent) ndk { abiFilters += "x86_64" }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    testBuildType = "verify"
    listOf("firebaseDebug", "firebaseVerify").forEach { variant ->
        sourceSets.maybeCreate(variant).apply {
            kotlin.directories.add("src/firebaseDev/kotlin")
            res.directories.add("src/firebaseDev/res")
            manifest.srcFile("src/firebaseDev/AndroidManifest.xml")
        }
    }
    // The made-up wedding that tests and screenshots use. It is in no build of the app.
    sourceSets["test"].kotlin.directories.add("src/sharedTest/kotlin")
    sourceSets["androidTest"].kotlin.directories.add("src/sharedTest/kotlin")
    for (suite in listOf("testFirebase", "androidTestFirebase")) {
        sourceSets.maybeCreate(suite).kotlin.directories.add("src/sharedFirebaseTest/kotlin")
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources { localeFilters += listOf("en", "hi") }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    lint {
        checkDependencies = true
        abortOnError = true
        // One text holds "%1$d backup|%1$d backups" and core:localization picks the form, in Hindi too.
        disable += "PluralsCandidate"
        // Matters of taste: extension functions, the order of parameters, typographic dashes in examples of input.
        disable += setOf("UseKtx", "ModifierParameter", "TypographyDashes", "TypographyFractions")
        // An app for phones. The libraries for x86 would make it 30 MB larger.
        disable += "ChromeOsAbiSupport"
        textReport = true
        htmlReport = false
        xmlReport = false
        textOutput = file("build/reports/lint.txt")
    }
}

androidComponents {
    onVariants(selector().withFlavor("backend" to "firebase")) { variant ->
        if (variant.buildType != "release") {
            val emulator = providers.gradleProperty("useFirebaseEmulators").orNull == "true"
            variant.buildConfigFields!!.put(
                "FIREBASE_EMULATORS",
                com.android.build.api.variant.BuildConfigField("boolean", emulator.toString(), null),
            )
        }
    }
}

tasks.withType<Test>().configureEach {
    // Drawing screens is split over processes; -Pshots=S021,S041 draws only those, -Pfull draws both languages and
    // themes.
    maxParallelForks = providers.gradleProperty("testForks").getOrElse("3").toInt()
    maxHeapSize = "1g"
    systemProperty("shots", providers.gradleProperty("shots").getOrElse(""))
    systemProperty("full", providers.gradleProperty("full").isPresent.toString())
    systemProperty("size", providers.gradleProperty("size").getOrElse(""))
    systemProperty("letters", providers.gradleProperty("letters").getOrElse(""))
    systemProperty("keep", providers.gradleProperty("keep").isPresent.toString())
    systemProperty("accept", providers.gradleProperty("accept").isPresent.toString())
    systemProperty("shotsDir", rootProject.file("verification/native").path)
}

configurations.maybeCreate("firebaseDebugImplementation")

configurations.maybeCreate("firebaseVerifyImplementation")

dependencies {
    listOf(
            "ui",
            "camera",
            "notifications",
            "backup",
            "scan",
            "data",
            "database",
            "security",
            "designsystem",
            "localization",
        )
        .forEach { implementation(project(":core:$it")) }
    rootProject.childProjects.getValue("feature").childProjects.keys.forEach { implementation(project(":feature:$it")) }
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)

    "firebaseImplementation"(platform("com.google.firebase:firebase-bom:35.3.0"))
    listOf("auth", "firestore", "appcheck-playintegrity", "messaging", "config", "crashlytics", "perf").forEach {
        "firebaseImplementation"("com.google.firebase:firebase-$it")
    }
    "firebaseDebugImplementation"("com.google.firebase:firebase-appcheck-debug")
    "firebaseVerifyImplementation"("com.google.firebase:firebase-appcheck-debug")
    "firebaseImplementation"("androidx.credentials:credentials:1.6.0")
    "firebaseImplementation"("androidx.credentials:credentials-play-services-auth:1.6.0")
    "firebaseImplementation"("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    "firebaseImplementation"("com.google.android.gms:play-services-auth:22.0.0")
    "firebaseImplementation"("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")
    "firebaseImplementation"(libs.androidx.hilt.navigation.compose)
    "firebaseImplementation"(libs.kotlinx.serialization.json)
    "firebaseImplementation"(libs.room.ktx)

    testImplementation(project(":core:testing"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    "verifyImplementation"(libs.compose.ui.test.manifest)
    androidTestImplementation(project(":core:testing"))
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.uiautomator)
    androidTestImplementation(libs.sqlcipher.android)
    androidTestImplementation(libs.hilt.android.testing)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    kspAndroidTest(libs.hilt.compiler)
}
