plugins {
    alias(libs.plugins.roomplanner.android.feature)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.roomplannerar.feature.onboarding"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    // The first Designs topic comes from the real repository over fake launch data.
    testImplementation(project(":core:network"))
}
