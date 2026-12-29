import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Release signing comes from outside git (docs/RELEASE_CHECKLIST.md): an untracked release-keystore.properties with
// storeFile, storePassword, keyAlias and
// keyPassword, or the environment variables WL_KEYSTORE_FILE, WL_KEYSTORE_PASSWORD, WL_KEY_ALIAS and WL_KEY_PASSWORD.
// Without them the release stays unsigned.
val signing =
    Properties().apply {
        rootProject.file("release-keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
        for ((env, key) in
            listOf(
                "WL_KEYSTORE_FILE" to "storeFile",
                "WL_KEYSTORE_PASSWORD" to "storePassword",
                "WL_KEY_ALIAS" to "keyAlias",
                "WL_KEY_PASSWORD" to "keyPassword",
            )) System.getenv(env)?.let { setProperty(key, it) }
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
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    testBuildType = "verify"
    // The made-up wedding that tests and screenshots use. It is in no build of the app.
    sourceSets["test"].kotlin.directories.add("src/sharedTest/kotlin")
    sourceSets["androidTest"].kotlin.directories.add("src/sharedTest/kotlin")
    testOptions { unitTests.isIncludeAndroidResources = true }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources { localeFilters += listOf("en", "hi") }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    lint {
        checkDependencies = true
        textReport = true
        htmlReport = false
        xmlReport = false
        textOutput = file("build/reports/lint.txt")
    }
}

tasks.withType<Test>().configureEach {
    // Drawing screens is split over processes; -Pshots=S021,S041 draws only those, -Pfull draws both languages and
    // themes.
    maxParallelForks = 3
    maxHeapSize = "1g"
    systemProperty("shots", providers.gradleProperty("shots").getOrElse(""))
    systemProperty("full", providers.gradleProperty("full").isPresent.toString())
    systemProperty("size", providers.gradleProperty("size").getOrElse(""))
    systemProperty("letters", providers.gradleProperty("letters").getOrElse(""))
    systemProperty("keep", providers.gradleProperty("keep").isPresent.toString())
    systemProperty("shotsDir", rootProject.file("verification/native").path)
}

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
