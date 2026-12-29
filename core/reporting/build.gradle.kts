plugins { alias(libs.plugins.android.library) }

android { testOptions { unitTests.isIncludeAndroidResources = true } }

dependencies {
    api(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:localization"))
    implementation(libs.androidx.core.ktx)
    testImplementation(project(":core:testing"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
}
