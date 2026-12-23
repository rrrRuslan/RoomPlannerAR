plugins {
    alias(libs.plugins.roomplanner.android.feature)
}

android {
    namespace = "com.roomplannerar.feature.gallery"
}

dependencies {
    // Read only: the check of AR support (device-support).
    implementation(project(":core:ar"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
}
