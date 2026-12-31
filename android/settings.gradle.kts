pluginManagement {
    includeBuild("build-logic")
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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "RoomPlannerAR"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")
include(":core:network")
include(":core:data")
include(":core:database")
include(":core:designsystem")
include(":core:ui")
include(":core:testing")
include(":feature:catalog")
include(":feature:consent")
include(":feature:gallery")
include(":feature:guide")
include(":feature:launch")
include(":feature:onboarding")
include(":feature:ar-entry")
include(":feature:ar-session-setup")

include(":core:ar")
// ar-dev: add :feature:room-scan in its own PR (alias(libs.plugins.roomplanner.android.feature)),
// then `implementation(projects.feature.roomScan)` in :app and the ARCore/SceneView entries
// in gradle/libs.versions.toml (with the first ARCore implementation).
// include(":feature:room-scan")
