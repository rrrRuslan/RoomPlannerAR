package com.roomplannerar.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** Compose + Roborazzi screenshot-test setup, shared by app and compose libraries. */
internal fun Project.configureCompose(commonExtension: CommonExtension) {
    pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
    pluginManager.apply(libs.plugin("roborazzi"))

    commonExtension.buildFeatures.compose = true

    dependencies {
        val bom = libs.library("androidx-compose-bom")
        implementation(platform(bom))
        add("androidTestImplementation", platform(bom))
        testImplementation(platform(bom))

        implementation(libs.library("androidx-compose-ui"))
        implementation(libs.library("androidx-compose-ui-graphics"))
        implementation(libs.library("androidx-compose-ui-tooling-preview"))
        debugImplementation(libs.library("androidx-compose-ui-tooling"))
        debugImplementation(libs.library("androidx-compose-ui-test-manifest"))

        testImplementation(libs.library("androidx-compose-ui-test-junit4"))
        testImplementation(libs.library("robolectric"))
        testImplementation(libs.library("roborazzi"))
        testImplementation(libs.library("roborazzi-compose"))
        testImplementation(libs.library("roborazzi-junit-rule"))
    }
}

/** JUnit + MockK + Turbine + coroutines-test for every module. */
internal fun Project.configureUnitTests() {
    dependencies {
        testImplementation(libs.library("junit"))
        testImplementation(libs.library("mockk"))
        testImplementation(libs.library("turbine"))
        testImplementation(libs.library("kotlinx-coroutines-test"))
    }
}
