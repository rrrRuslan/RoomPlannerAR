import com.android.build.api.dsl.LibraryExtension
import com.roomplannerar.buildlogic.configureKotlinAndroid
import com.roomplannerar.buildlogic.configureUnitTests
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.library")
            pluginManager.apply("roomplanner.quality")

            extensions.configure<LibraryExtension> {
                configureKotlinAndroid(this)
            }
            configureUnitTests()
        }
    }
}
