import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
}

/** Shared build conventions, so a module's own script only says what is special about it. */
subprojects {
    val modulePath = path
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
        extensions.configure<KotlinJvmProjectExtension> { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
        dependencies { "testImplementation"(libs.junit) }
        // The test classes of one module share nothing, so they run in parallel processes.
        tasks.withType<Test>().configureEach { maxParallelForks = 3 }
    }
    pluginManager.withPlugin("com.android.library") {
        extensions.configure<LibraryExtension> {
            namespace = "com.wedledger." + modulePath.removePrefix(":").replace(':', '.')
            compileSdk { version = release(37) { minorApiLevel = 2 } }
            defaultConfig {
                minSdk = 31
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            testOptions { unitTests.isReturnDefaultValues = true }
        }
        dependencies {
            "testImplementation"(libs.junit)
            "testImplementation"(libs.kotlinx.coroutines.test)
            "androidTestImplementation"(libs.androidx.test.runner)
            "androidTestImplementation"(libs.androidx.test.ext.junit)
            "androidTestImplementation"(libs.kotlinx.coroutines.test)
        }
    }
    pluginManager.withPlugin("com.android.application") {
        extensions.configure<ApplicationExtension> {
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
        }
    }
    pluginManager.withPlugin("org.jetbrains.kotlin.plugin.compose") {
        dependencies {
            "implementation"(platform(libs.compose.bom))
            "implementation"(libs.compose.ui)
            "implementation"(libs.compose.foundation)
            "implementation"(libs.compose.material3)
            "implementation"(libs.compose.ui.tooling.preview)
            "debugImplementation"(libs.compose.ui.tooling)
        }
    }
    pluginManager.withPlugin("com.google.dagger.hilt.android") {
        dependencies {
            "implementation"(libs.hilt.android)
            "ksp"(libs.hilt.compiler)
        }
    }
    // A feature only draws screens. It gets the records and actions through core:ui and never knows another feature.
    if (modulePath.startsWith(":feature:"))
        pluginManager.withPlugin("com.android.library") { dependencies { "implementation"(project(":core:ui")) } }
}
