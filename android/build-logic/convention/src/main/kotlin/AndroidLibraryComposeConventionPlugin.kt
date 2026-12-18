import com.android.build.api.dsl.LibraryExtension
import com.roomplannerar.buildlogic.configureCompose
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidLibraryComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("roomplanner.android.library")
            extensions.configure<LibraryExtension> {
                configureCompose(this)
            }
        }
    }
}
