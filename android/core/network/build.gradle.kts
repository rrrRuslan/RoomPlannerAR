import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
    alias(libs.plugins.roomplanner.android.library)
    alias(libs.plugins.roomplanner.android.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.openapi.generator)
}

android {
    namespace = "com.roomplannerar.core.network"
    buildFeatures {
        buildConfig = true
    }
    buildTypes {
        // ADR-010: HTTPS only. Cleartext is allowed for the local backend in debug builds only (src/debug network config).
        debug {
            // -PapiBaseUrl=https://localhost:8443 points to the local HTTPS proxy (docs/runbooks/backend-dev.md).
            val debugUrl = providers.gradleProperty("apiBaseUrl").getOrElse("http://10.0.2.2:8080/")
            // Retrofit needs the trailing slash.
            buildConfigField("String", "API_BASE_URL", "\"${debugUrl.removeSuffix("/")}/\"")
        }
        release {
            // Placeholder until the production host exists (KAN-54); must stay https.
            val releaseUrl = "https://api.invalid/"
            check(releaseUrl.startsWith("https://")) { "Release API_BASE_URL must use https (ADR-010)" }
            buildConfigField("String", "API_BASE_URL", "\"$releaseUrl\"")
        }
    }
}

/*
 * Client generation from contracts/openapi.yaml (docs/PROJECT.md, section 8):
 * openapi-generator `kotlin`, library `jvm-retrofit2`, `kotlinx_serialization`, output in build/generated/.
 * The contract is produced by KAN-50. Until the file exists the generation is skipped, so the skeleton builds.
 * `-PcontractSpec=<path>` points the generator to another spec (local experiments only).
 */
val contractSpec: File =
    providers
        .gradleProperty("contractSpec")
        .map { file(it) }
        .getOrElse(rootProject.file("../contracts/openapi.yaml"))
val generatedDir: Provider<Directory> = layout.buildDirectory.dir("generated/openapi")

if (contractSpec.exists()) {
    val generateApiClient =
        tasks.register<GenerateTask>("generateApiClient") {
            group = "openapi tools"
            description = "Generates the Retrofit client from contracts/openapi.yaml."
            generatorName.set("kotlin")
            library.set("jvm-retrofit2")
            inputSpec.set(contractSpec.toURI().toString())
            outputDir.set(generatedDir.map { it.asFile.absolutePath })
            packageName.set("com.roomplannerar.core.network.generated")
            apiPackage.set("com.roomplannerar.core.network.generated.api")
            modelPackage.set("com.roomplannerar.core.network.generated.model")
            configOptions.set(
                mapOf(
                    "serializationLibrary" to "kotlinx_serialization",
                    "useCoroutines" to "true",
                    "dateLibrary" to "java8",
                    "omitGradleWrapper" to "true",
                ),
            )
            // Only sources are needed; skip docs and tests of the generated project.
            generateApiTests.set(false)
            generateModelTests.set(false)
            generateApiDocumentation.set(false)
            generateModelDocumentation.set(false)
        }

    android.sourceSets.getByName("main").kotlin.directories.add(
        generatedDir.map { it.dir("src/main/kotlin").asFile.absolutePath }.get(),
    )
    // Every task that reads sources must wait for the generated code.
    val consumers = listOf("compile", "ksp", "ktlint", "detekt", "lint")
    tasks.configureEach {
        if (name != "generateApiClient" && consumers.any { name.startsWith(it) }) dependsOn(generateApiClient)
    }
} else {
    logger.lifecycle(
        "core:network: ${contractSpec.name} not found, API client generation skipped (waiting for KAN-50).",
    )
}

dependencies {
    api(libs.retrofit)
    api(libs.okhttp)
    api(libs.kotlinx.serialization.json)
    implementation(libs.retrofit.converter.scalars)
    implementation(libs.retrofit.kotlinx.serialization.converter.jakewharton) // used by the generated client
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.coroutines.android)
}
