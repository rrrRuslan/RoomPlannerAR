plugins {
    alias(libs.plugins.roomplanner.android.library)
    alias(libs.plugins.roomplanner.android.hilt)
    alias(libs.plugins.roomplanner.android.room)
}

android {
    namespace = "com.roomplannerar.core.database"
}

dependencies {
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.ktx)
}
