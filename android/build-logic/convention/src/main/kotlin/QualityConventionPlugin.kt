import com.android.build.api.dsl.CommonExtension
import com.roomplannerar.buildlogic.libs
import com.roomplannerar.buildlogic.version
import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.testing.jacoco.plugins.JacocoPluginExtension
import org.jlleitschuh.gradle.ktlint.KtlintExtension

/** ktlint + detekt + JaCoCo for one module. Rule sets live in `.editorconfig` and `config/detekt/detekt.yml`. */
class QualityConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jlleitschuh.gradle.ktlint")
            pluginManager.apply("dev.detekt")
            pluginManager.apply("jacoco")

            extensions.configure<KtlintExtension> {
                version.set(libs.version("ktlint"))
                android.set(true)
                filter {
                    exclude { it.file.path.contains("/build/") }
                }
            }

            extensions.configure<DetektExtension> {
                buildUponDefaultConfig.set(true)
                config.setFrom(rootProject.file("config/detekt/detekt.yml"))
                source.setFrom(
                    listOf("main", "debug", "release", "test", "testDebug", "androidTest").map { "src/$it/kotlin" },
                )
                parallel.set(true)
            }

            extensions.configure<JacocoPluginExtension> {
                toolVersion = libs.version("jacoco")
            }

            // `./gradlew jacocoTestReport` -> AGP coverage report of the debug unit tests of each module.
            listOf("com.android.application", "com.android.library").forEach { id ->
                pluginManager.withPlugin(id) {
                    extensions.configure<CommonExtension> {
                        buildTypes.getByName("debug").enableUnitTestCoverage = true
                    }
                    tasks.register("jacocoTestReport") {
                        group = "verification"
                        description = "JaCoCo report for the debug unit tests of this module."
                        // AGP fails the report when a module has no unit tests at all.
                        if (fileTree("src/test").files.isNotEmpty()) dependsOn("createDebugUnitTestCoverageReport")
                    }
                }
            }
        }
    }
}
