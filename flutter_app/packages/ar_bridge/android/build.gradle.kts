group = "com.roomplannerar.ar_bridge"
version = "0.1.0"

buildscript {
    val kotlinVersion = "2.4.20"
    repositories {
        google()
        mavenCentral()
    }

    dependencies {
        classpath("com.android.tools.build:gradle:9.3.1")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:$kotlinVersion")
        classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$kotlinVersion")
    }
}

allprojects {
    repositories {
        google()
        mavenCentral()
    }
}

plugins {
    id("com.android.library")
}

apply(plugin = "org.jetbrains.kotlin.plugin.compose")

// The AR code is compiled from the sources of the native app's module android/core/ar: one implementation, no
// copy. Without di (Hilt). Why not a module or an AAR dependency: README.md, "Android and core:ar".
val coreAr = file("../../../../android/core/ar/src")
val coreArSources =
    listOf("capability", "model", "modelfile", "placement", "scan", "session", "setup", "view")
        .map { coreAr.resolve("main/kotlin/com/roomplannerar/core/ar/$it") }
coreArSources.forEach { require(it.isDirectory) { "ar_bridge needs the sources of android/core/ar: $it" } }

android {
    namespace = "com.roomplannerar.ar_bridge"

    compileSdk = 37

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main") {
            java.srcDirs("src/main/kotlin", coreArSources)
        }
        getByName("test") {
            // The fakes, and the phone that plays a guided scan (ScanPhone).
            java.srcDirs(
                "src/test/kotlin",
                coreAr.resolve("testFixtures/kotlin"),
                coreAr.resolve("sharedTest/kotlin/com/roomplannerar/core/ar/scan"),
            )
        }
    }

    defaultConfig {
        // ADR-009: Android 10+.
        minSdk = 29
    }

    buildFeatures.compose = true
    testOptions.unitTests.isIncludeAndroidResources = true
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    // Same versions as android/gradle/libs.versions.toml.
    implementation("com.google.ar:core:1.58.0")
    implementation("io.github.sceneview:arsceneview:4.82.1")
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("io.mockk:mockk:1.14.13")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("org.json:json:20250517")
    testImplementation("org.robolectric:robolectric:4.18.1")
}
