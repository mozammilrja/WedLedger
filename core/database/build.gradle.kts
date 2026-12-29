plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

room { schemaDirectory("$projectDir/schemas") }

android { sourceSets["androidTest"].assets.directories.add("$projectDir/schemas") }

dependencies {
    api(project(":core:model"))
    api(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(project(":core:testing"))
}
