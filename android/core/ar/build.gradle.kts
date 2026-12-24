plugins {
    alias(libs.plugins.roomplanner.android.library)
    alias(libs.plugins.roomplanner.android.hilt)
}

android {
    namespace = "com.roomplannerar.core.ar"
    // FakeArSession for the screens: testImplementation(testFixtures(project(":core:ar"))).
    testFixtures.enable = true
}

dependencies {
    // Public API exposes StateFlow.
    api(libs.kotlinx.coroutines.core)
    // ARCore types stay internal to this module. SceneView arrives with the AR view of the session.
    implementation(libs.arcore)
    testImplementation(libs.kotlinx.serialization.json)
}
