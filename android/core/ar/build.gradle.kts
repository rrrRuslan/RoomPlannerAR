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
    // ARCore types stay internal to this module. SceneView is added with the first ArSession implementation.
    implementation(libs.arcore)
    testImplementation(libs.kotlinx.serialization.json)
}
