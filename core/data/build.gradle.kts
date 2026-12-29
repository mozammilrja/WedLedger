plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android { testOptions { unitTests.isIncludeAndroidResources = true } }

dependencies {
    api(project(":core:finance"))
    api(project(":core:inventory"))
    api(project(":core:reading"))
    api(project(":core:database"))
    api(project(":core:security"))
    api(libs.androidx.datastore.preferences)
    implementation(libs.room.ktx)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.sqlcipher.android)
    testImplementation(project(":core:testing"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
}
