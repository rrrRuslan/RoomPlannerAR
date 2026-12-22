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

// The capability check is compiled from the sources of the native app's module android/core/ar: one
// implementation, no copy. Why not a module or an AAR dependency: README.md, "Android and core:ar".
val coreArCapability = file("../../../../android/core/ar/src/main/kotlin/com/roomplannerar/core/ar/capability")
require(coreArCapability.isDirectory) { "ar_bridge needs the sources of android/core/ar: $coreArCapability" }

android {
    namespace = "com.roomplannerar.ar_bridge"

    compileSdk = 36

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main") {
            java.srcDirs("src/main/kotlin", coreArCapability)
        }
        getByName("test") {
            java.srcDirs("src/test/kotlin")
        }
    }

    defaultConfig {
        // ADR-009: Android 10+.
        minSdk = 29
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    // Same versions as android/gradle/libs.versions.toml (arcore, coroutines, junit, mockk).
    implementation("com.google.ar:core:1.58.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("io.mockk:mockk:1.14.13")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("org.json:json:20250517")
}
