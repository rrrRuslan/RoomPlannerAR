import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
    alias(libs.plugins.roomplanner.android.library.compose)
    alias(libs.plugins.roomplanner.android.hilt)
}

android {
    namespace = "com.roomplannerar.core.ar"
    // FakeArSession for the screens: testImplementation(testFixtures(project(":core:ar"))).
    testFixtures.enable = true

    // One test of the glTF engine, by hand on an emulator (README.md). JUnit 3 of the platform: no new dependencies.
    defaultConfig.testInstrumentationRunner = "android.test.InstrumentationTestRunner"
    useLibrary("android.test.runner")
    useLibrary("android.test.base")
    listOf("test", "androidTest").forEach { sourceSets.getByName(it).kotlin.directories += "src/sharedTest/kotlin" }
}

dependencies {
    // Public API exposes StateFlow.
    api(libs.kotlinx.coroutines.core)
    // ARCore and SceneView types stay internal to this module.
    implementation(libs.arcore)
    implementation(libs.arsceneview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.kotlinx.serialization.json)
    // Only for the Compose compiler, which runs on the test fixtures too.
    testFixturesImplementation(platform(libs.androidx.compose.bom))
    testFixturesImplementation(libs.androidx.compose.ui)
}

// RoomModelJsonTest reads the examples of the contract.
tasks.withType<Test>().configureEach {
    inputs
        .dir(rootProject.file("../contracts/examples/room-model"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // RoomScanViewTest prints how much its snapshots differ on CI.
    testLogging.events(TestLogEvent.STANDARD_OUT, TestLogEvent.FAILED)
}
