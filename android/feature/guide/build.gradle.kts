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
    // The client of the files by URL: no redirects (ADR-002).
    implementation(project(":core:network"))
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
}
