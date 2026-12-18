import androidx.room.gradle.RoomExtension
import com.roomplannerar.buildlogic.implementation
import com.roomplannerar.buildlogic.ksp
import com.roomplannerar.buildlogic.libs
import com.roomplannerar.buildlogic.library
import com.roomplannerar.buildlogic.plugin
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class AndroidRoomConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.plugin("room"))
            pluginManager.apply(libs.plugin("ksp"))

            extensions.configure<RoomExtension> {
                // Exported schemas are committed and used for migration tests.
                schemaDirectory("$projectDir/schemas")
            }

            dependencies {
                implementation(libs.library("androidx-room-runtime"))
                implementation(libs.library("androidx-room-ktx"))
                ksp(libs.library("androidx-room-compiler"))
            }
        }
    }
}
