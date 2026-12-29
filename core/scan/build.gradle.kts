plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

dependencies {
    api(project(":core:data"))
    api(project(":core:reading"))
    // Both models are inside the app: nothing is downloaded and no picture leaves the phone.
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.text.devanagari)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.hilt.compiler)
    testImplementation(project(":core:testing"))
    androidTestImplementation(project(":core:testing"))
    androidTestImplementation(project(":core:designsystem"))
    androidTestImplementation(libs.androidx.test.core)
}
