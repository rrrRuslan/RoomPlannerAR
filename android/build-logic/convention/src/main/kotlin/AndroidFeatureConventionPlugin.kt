import com.roomplannerar.buildlogic.implementation
import com.roomplannerar.buildlogic.libs
import com.roomplannerar.buildlogic.library
import com.roomplannerar.buildlogic.testImplementation
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** `feature:*` module: Compose library + Hilt + the usual core dependencies (Screen + ViewModel + UiState). */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("roomplanner.android.library.compose")
            pluginManager.apply("roomplanner.android.hilt")

            dependencies {
                implementation(project(":core:designsystem"))
                implementation(project(":core:ui"))
                implementation(project(":core:data"))
                testImplementation(project(":core:testing"))

                implementation(libs.library("androidx-compose-material3"))
                implementation(libs.library("androidx-compose-foundation"))
                implementation(libs.library("androidx-hilt-lifecycle-viewmodel-compose"))
                implementation(libs.library("androidx-lifecycle-runtime-compose"))
                implementation(libs.library("androidx-lifecycle-viewmodel-compose"))
                implementation(libs.library("kotlinx-collections-immutable"))
            }
        }
    }
}
