plugins { alias(libs.plugins.kotlin.jvm) }

dependencies {
    api(project(":core:finance"))
    api(project(":core:inventory"))
    api(project(":core:reading"))
    api(libs.kotlinx.coroutines.test)
}
