plugins {
    alias(libs.plugins.roomplanner.android.library)
    alias(libs.plugins.roomplanner.android.hilt)
}

android {
    namespace = "com.roomplannerar.core.ar"
}

dependencies {
    // Public API exposes StateFlow.
    api(libs.kotlinx.coroutines.core)
    // ARCore and SceneView are added together with the first implementation of ArSession / ArAvailabilityChecker
    // (see README.md in this module).
}
