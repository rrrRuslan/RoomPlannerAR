plugins {
    alias(libs.plugins.roomplanner.android.library)
}

android {
    namespace = "com.roomplannerar.core.testing"
}

dependencies {
    api(project(":core:data"))
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
    api(libs.turbine)
    api(libs.mockk)
}
