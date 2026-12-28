pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "WedLedger"

// Pure Kotlin modules: no Android, fast tests on the JVM.
listOf("common", "model", "finance", "inventory", "testing").forEach { include(":core:$it") }
