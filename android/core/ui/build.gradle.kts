plugins {
    alias(libs.plugins.roomplanner.android.library.compose)
}

android {
    namespace = "com.roomplannerar.core.ui"
}

dependencies {
    api(project(":core:designsystem"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(project(":core:testing"))
}
