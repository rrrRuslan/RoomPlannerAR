plugins {
    alias(libs.plugins.roomplanner.android.feature)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.roomplannerar.feature.guide"
}

dependencies {
    // Read only: whether the Scans section is offered (device-support).
    implementation(project(":core:ar"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    // Tests run the real guide classes over a canned HTTP client.
    testImplementation(project(":core:network"))
    testImplementation(libs.okhttp)
}
