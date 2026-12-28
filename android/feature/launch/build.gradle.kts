plugins {
    alias(libs.plugins.roomplanner.android.feature)
}

android {
    namespace = "com.roomplannerar.feature.launch"
}

dependencies {
    implementation(project(":core:network"))
    implementation(libs.lottie.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.androidx.navigation.compose)
}
