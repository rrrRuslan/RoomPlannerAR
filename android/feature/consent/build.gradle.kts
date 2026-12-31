plugins {
    alias(libs.plugins.roomplanner.android.feature)
}

android {
    namespace = "com.roomplannerar.feature.consent"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}
