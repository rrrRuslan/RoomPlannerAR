plugins {
    alias(libs.plugins.roomplanner.android.feature)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.roomplannerar.feature.catalog"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    // Tests run the real catalog classes over a canned HTTP client.
    testImplementation(project(":core:network"))
    testImplementation(libs.okhttp)
}
