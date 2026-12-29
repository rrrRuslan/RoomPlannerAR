import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.roomplanner.android.application)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.roomplannerar.nativeapp"

    defaultConfig {
        // ADR-009. The Kotlin namespace differs because `native` is a reserved word in Java packages.
        applicationId = "com.roomplannerar.native"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            // Pseudo-locales (en-XA, ar-XB) to check longer texts; never packaged in release.
            isPseudoLocalesEnabled = true
        }
        release {
            // R8 is mandatory for release (docs/PROJECT.md, section 10). Signing is configured in CI (no keys in the repo).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

// The translation check reads the string resources of every module, including locales the app does not package.
tasks.withType<Test>().configureEach {
    rootProject.subprojects.forEach { module ->
        inputs
            .files(fileTree(module.projectDir.resolve("src")) { include("*/res/values*/*.xml") })
            .withPathSensitivity(PathSensitivity.RELATIVE)
    }
}

// The demo gallery storage lives in core:data/src/debug only. R8's mapping lists the original names of the
// classes in the release build, so it proves that the demo data is not there.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        // The artifact of the variant, not a task name: it also brings the dependency on R8.
        val mapping = variant.artifacts.get(SingleArtifact.OBFUSCATION_MAPPING_FILE)
        val manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        tasks.register("verifyReleasePermissions") {
            inputs.file(manifest)
            val id = variant.applicationId
            doLast {
                // permissions, "The app requests only camera and gallery access". A permission that is not here
                // fails the build: decide on it first.
                val allowed =
                    setOf(
                        // Asked from the user.
                        "android.permission.CAMERA",
                        // Normal, ours.
                        "android.permission.INTERNET",
                        "android.permission.ACCESS_NETWORK_STATE",
                        // Added by libraries.
                        "${id.get()}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
                        "android.permission.WAKE_LOCK",
                        "com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE",
                    )
                val requested =
                    Regex("""<uses-permission[^>]*?android:name="([^"]+)"""")
                        .findAll(manifest.get().asFile.readText())
                        .map { it.groupValues[1] }
                        .toSet()
                check("android.permission.CAMERA" in requested) { "The camera permission is not declared" }
                val extra = requested - allowed
                check(extra.isEmpty()) { "Permissions that are not allowed: $extra" }
            }
        }
        tasks.register("verifyReleaseHasNoDemoData") {
            inputs.file(mapping)
            doLast {
                val classes = mapping.get().asFile.readText()
                check("DemoGalleryRepository" !in classes) { "Demo gallery data is in the release build" }
                check("LocalGalleryRepository" in classes) { "The real gallery storage is not in the release build" }
            }
        }
    }
}
// Both the APK and the app bundle.
tasks
    .matching { it.name == "assembleRelease" || it.name == "bundleRelease" }
    .configureEach { dependsOn("verifyReleaseHasNoDemoData", "verifyReleasePermissions") }
// Also with the unit tests, which CI runs on every change.
tasks.matching { it.name == "testDebugUnitTest" }.configureEach { dependsOn("verifyReleasePermissions") }

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(project(":feature:consent"))
    implementation(project(":feature:gallery"))
    implementation(project(":feature:guide"))
    implementation(project(":feature:launch"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:ar-entry"))
    implementation(project(":feature:ar-session-setup"))
    // Until the editor (slice 7a) opens the catalog, only the debug entry (src/debug) does: not in release.
    debugImplementation(project(":feature:catalog"))
    // The 3D check of a downloaded model (ModelInspectionModule).
    implementation(project(":core:ar"))
    // :feature:room-scan is added by ar-dev (see settings.gradle.kts).

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlinx.collections.immutable)
    // The navigation test builds the ViewModels of the AR steps with fakes.
    testImplementation(testFixtures(project(":core:ar")))

    // TODO(Firebase): Analytics + Crashlytics (ADR-009, one consent) are added with the `analytics` change.
    // They need google-services.json, which is a secret and is not in the repo.
}
