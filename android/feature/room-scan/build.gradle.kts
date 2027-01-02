plugins {
    alias(libs.plugins.roomplanner.android.feature)
}

android {
    namespace = "com.roomplannerar.feature.roomscan"
}

dependencies {
    // RoomModel is in the public API: ScanSaver takes it.
    api(project(":core:ar"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    testImplementation(testFixtures(project(":core:ar")))
}
