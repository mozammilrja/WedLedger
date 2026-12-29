plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

dependencies {
    implementation(project(":core:camera"))
    implementation(libs.androidx.activity.compose)
}
