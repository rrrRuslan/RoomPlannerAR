import com.roomplannerar.buildlogic.implementation
import com.roomplannerar.buildlogic.ksp
import com.roomplannerar.buildlogic.libs
import com.roomplannerar.buildlogic.library
import com.roomplannerar.buildlogic.plugin
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

class AndroidHiltConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply(libs.plugin("ksp"))
            pluginManager.apply(libs.plugin("hilt"))

            dependencies {
                implementation(libs.library("hilt-android"))
                ksp(libs.library("hilt-compiler"))
            }
        }
    }
}
