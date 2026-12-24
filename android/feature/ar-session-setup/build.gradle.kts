plugins {
    alias(libs.plugins.roomplanner.android.feature)
}

android {
    namespace = "com.roomplannerar.feature.arsession"
}

dependencies {
    // Read only: the states of the session and of the scene setup.
    implementation(project(":core:ar"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.lottie.compose)
    testImplementation(testFixtures(project(":core:ar")))
}
