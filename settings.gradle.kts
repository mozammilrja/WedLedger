pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "WedLedger"

// Pure Kotlin modules: no Android, fast tests on the JVM.
listOf("common", "model", "finance", "inventory", "reading", "testing").forEach { include(":core:$it") }

// Android libraries.
listOf(
        "database",
        "security",
        "data",
        "designsystem",
        "localization",
        "ui",
        "camera",
        "notifications",
        "reporting",
        "backup",
        "scan",
    )
    .forEach { include(":core:$it") }

include(":app")

listOf(
        "start",
        "home",
        "events",
        "money",
        "vendors",
        "guests",
        "kitchen",
        "shopping",
        "stay",
        "gifts",
        "calculators",
        "planning",
        "documents",
        "settings",
        "scan",
        "traditions",
        "checks",
    )
    .forEach { include(":feature:$it") }
