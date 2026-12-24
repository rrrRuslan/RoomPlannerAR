plugins {
    alias(libs.plugins.roomplanner.android.feature)
}

android {
    namespace = "com.roomplannerar.feature.arentry"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
}
