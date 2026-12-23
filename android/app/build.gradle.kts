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

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(project(":feature:gallery"))
    implementation(project(":feature:launch"))
    // :core:ar and :feature:room-scan are added by ar-dev (see settings.gradle.kts).

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlinx.collections.immutable)

    // TODO(Firebase): Analytics + Crashlytics (ADR-009, one consent) are added with the `analytics` change.
    // They need google-services.json, which is a secret and is not in the repo.
}
