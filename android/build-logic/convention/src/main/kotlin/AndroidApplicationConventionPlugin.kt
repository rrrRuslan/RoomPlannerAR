import com.android.build.api.dsl.ApplicationExtension
import com.roomplannerar.buildlogic.TARGET_SDK
import com.roomplannerar.buildlogic.configureCompose
import com.roomplannerar.buildlogic.configureKotlinAndroid
import com.roomplannerar.buildlogic.configureUnitTests
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.application")
            pluginManager.apply("roomplanner.android.hilt")
            pluginManager.apply("roomplanner.quality")

            extensions.configure<ApplicationExtension> {
                configureKotlinAndroid(this)
                configureCompose(this)
                defaultConfig.targetSdk = TARGET_SDK
                // ADR-009: English only, no other locales are packaged.
                androidResources.localeFilters += "en"
            }
            configureUnitTests()
        }
    }
}
