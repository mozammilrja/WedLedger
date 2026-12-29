plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

dependencies {
    api(project(":core:designsystem"))
    api(project(":core:localization"))
    api(project(":core:data"))
    api(libs.androidx.navigation.compose)
    api(libs.androidx.lifecycle.runtime.compose)
    api(libs.androidx.lifecycle.viewmodel.compose)
    api(libs.androidx.hilt.navigation.compose)
    api(libs.kotlinx.serialization.json)
    implementation(libs.androidx.activity.compose)
    api(libs.androidx.biometric)
}
