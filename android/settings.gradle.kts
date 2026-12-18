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
include(":feature:gallery")

// ar-dev: add the modules below in their own PR (KAN-55 intentionally does not create them).
// Use the same convention plugins as the other modules:
//   :core:ar          -> alias(libs.plugins.roomplanner.android.library) + hilt (ARCore, SceneView, RoomModel)
//   :feature:room-scan -> alias(libs.plugins.roomplanner.android.feature)
// Then add `implementation(projects.feature.roomScan)` / `projects.core.ar` in :app,
// and the ARCore/SceneView entries in gradle/libs.versions.toml.
// include(":core:ar")
// include(":feature:room-scan")
