plugins {
    alias(libs.plugins.roomplanner.android.feature)
}

android {
    namespace = "com.roomplannerar.feature.arentry"
}

dependencies {
    // Read only: the profile of the device.
    implementation(project(":core:ar"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
}
