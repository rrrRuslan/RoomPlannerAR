plugins {
    alias(libs.plugins.roomplanner.android.library)
    alias(libs.plugins.roomplanner.android.hilt)
}

android {
    namespace = "com.roomplannerar.core.data"
}

dependencies {
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.lifecycle.process)
    testImplementation(libs.robolectric) // real preview files of the debug demo storage
}

// GuideRepositoryTest reads the example of the contract.
tasks.withType<Test>().configureEach {
    inputs
        .file(rootProject.file("../contracts/examples/guide.json"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
