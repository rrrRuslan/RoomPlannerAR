import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.kotlin.jpa)
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
    alias(libs.plugins.detekt)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.openapi.generator)
    jacoco
}

group = "com.roomplannerar"
version = "0.1.0-SNAPSHOT"

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
        freeCompilerArgs.addAll("-Xjsr305=strict")
        allWarningsAsErrors = true
    }
}

// Boot 3.5 BOM веде свої версії Testcontainers і Kotlin; прив'язуємо до каталогу версій.
extra["testcontainers.version"] = libs.versions.testcontainers.get()
extra["kotlin.version"] = libs.versions.kotlin.get()

repositories { mavenCentral() }

dependencies {
    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.kotlin.reflect)
    implementation(libs.flyway.core)
    runtimeOnly(libs.flyway.postgresql)
    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.junit)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.kotest.assertions)
    testImplementation(libs.mockk)
    testImplementation(libs.jackson.dataformat.yaml)
    testImplementation(libs.json.schema.validator)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    detektPlugins(libs.detekt.formatting)
}

tasks.test { useJUnitPlatform() }

// ---------------------------------------------------------------------------
// Якість: ktlint, detekt
// ---------------------------------------------------------------------------
ktlint {
    version =
        libs.versions.ktlint.engine
            .get()
    filter { exclude { it.file.path.contains("/build/") } }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom("$projectDir/config/detekt/detekt.yml")
    source.setFrom("src/main/kotlin", "src/test/kotlin")
}

// ---------------------------------------------------------------------------
// JaCoCo: покриття domain/ не менше 80% (docs/PROJECT.md, розділ 9)
// ---------------------------------------------------------------------------
jacoco { toolVersion = libs.versions.jacoco.get() }

tasks.jacocoTestReport { dependsOn(tasks.test) }

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    // Для BUNDLE `includes` звіряється з назвою проєкту, а не пакета, тож класи відбираються тут.
    classDirectories.setFrom(
        sourceSets.main.get().output.classesDirs.map { dir ->
            fileTree(dir) { include("com/roomplannerar/backend/feature/*/domain/**") }
        },
    )
    violationRules {
        rule {
            // BUNDLE: сумарне покриття рядків усіх класів `domain/` (розділ 9: «не менше 80% рядків у domain/»);
            // поклассова межа хибно спрацьовує на порожніх Companion і згенерованих методах data-класів.
            element = "BUNDLE"
            limit {
                counter = "LINE"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

tasks.check { dependsOn(tasks.jacocoTestCoverageVerification) }

// ---------------------------------------------------------------------------
// Генерація інтерфейсів з contracts/openapi.yaml (ADR-002, ADR-003)
//
// Вмикається автоматично, коли файл контракту існує (він з'являється з KAN-50).
// Перемикачі:
//   -PskipApiGeneration        примусово вимкнути (напр. контракт тимчасово ламаний);
//   -PcontractFile=<шлях>      інший файл контракту (для експериментів).
// Вихід: backend/build/generated/openapi (у git не потрапляє, вручну не редагується).
// ---------------------------------------------------------------------------
val contractFile: File =
    (findProperty("contractFile") as String?)
        ?.let { file(it) }
        ?: projectDir.resolve("../contracts/openapi.yaml").canonicalFile
val apiGenerationEnabled = contractFile.exists() && !hasProperty("skipApiGeneration")
val generatedApiDir = layout.buildDirectory.dir("generated/openapi")

if (apiGenerationEnabled) {
    tasks.register<GenerateTask>("generateApi") {
        group = "openapi tools"
        description = "Генерує інтерфейси контролерів і DTO (kotlin-spring, interfaceOnly) з contracts/openapi.yaml"
        generatorName = "kotlin-spring"
        // URI, а не шлях: парсер падає на пробілах у шляху до репозиторію.
        inputSpec = contractFile.toURI().toString()
        outputDir = generatedApiDir.get().asFile.absolutePath
        packageName = "com.roomplannerar.backend.generated"
        apiPackage = "com.roomplannerar.backend.generated.api"
        modelPackage = "com.roomplannerar.backend.generated.model"
        configOptions =
            mapOf(
                "interfaceOnly" to "true",
                "useSpringBoot3" to "true",
                "useTags" to "true",
                "skipDefaultInterface" to "true",
                "documentationProvider" to "none",
                "annotationLibrary" to "none",
                "exceptionHandler" to "false",
                "serviceInterface" to "false",
                "enumPropertyNaming" to "UPPERCASE",
                "useBeanValidation" to "true",
            )
        // Лише інтерфейси й DTO: без pom/gradle/README і Application.kt.
        globalProperties = mapOf("apis" to "", "models" to "", "supportingFiles" to "false")
    }
    sourceSets.main {
        kotlin.srcDir(generatedApiDir.map { it.dir("src/main/kotlin") })
    }
    tasks.named("compileKotlin") { dependsOn("generateApi") }
    tasks.matching { it.name == "runKtlintCheckOverMainSourceSet" }.configureEach { dependsOn("generateApi") }
} else {
    logger.lifecycle("openapi: генерацію пропущено (немає ${contractFile.path} або задано -PskipApiGeneration)")
}
