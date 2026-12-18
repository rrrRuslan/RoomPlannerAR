plugins {
    alias(libs.plugins.roomplanner.android.library.compose)
}

android {
    namespace = "com.roomplannerar.core.designsystem"
}

dependencies {
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.foundation)
    implementation(libs.androidx.core.ktx)
}
