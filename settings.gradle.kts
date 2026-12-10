pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
// Gradle still marks central repository declaration as incubating; it's the standard Android setup.
@Suppress("UnstableApiUsage")
dependencyResolutionManagement {
    // Only the repositories below; a module can't add its own.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "VitalFlow"
include(":app")
include(":baselineprofile")
