plugins { alias(libs.plugins.android.library) }

dependencies {
    api(project(":core:common"))
    implementation(libs.tink.android)
    implementation(libs.sqlcipher.android)
    api(libs.androidx.sqlite)
}
