pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "SNN-SPHERE"
include(":app", ":feature:entity", ":feature:neural", ":core:ui", ":core:domain", ":core:neural")
