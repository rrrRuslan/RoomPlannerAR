plugins {
    id("com.android.application")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

android {
    namespace = "com.roomplannerar.flutter"
    // Not flutter.compileSdkVersion: Compose 1.12, which the ar_bridge plugin
    // uses through SceneView, has to be compiled against 37.
    compileSdk = 37
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "com.roomplannerar.flutter"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        minSdk = 29
        targetSdk = flutter.targetSdkVersion
        // Uses the version code from pubspec.yaml. When using split APKs, 1000 * ABI_VERSION
        // is added automatically by Flutter. (https://developer.android.com/studio/build/configure-apk-splits#configure-APK-versions)
        // You can force using the value of versionCode by specifying the `-P force-version-code-ignoring-abi=true`
        // flag during build.
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    buildTypes {
        release {
            // TODO: release signing is the tech lead's responsibility (docs/PROJECT.md,
            // section 16); never ship or distribute this debug-signed build.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}

// permissions, "Undeclared permission is rejected before release": the merged
// manifest of every build holds the required ones and nothing outside the
// allowed (openspec add-permissions, tasks.md). A new one needs the tech lead's
// consent first.
val requiredPermissions = setOf(
    "android.permission.CAMERA",
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
)
val allowedPermissions = requiredPermissions + setOf(
    "com.roomplannerar.flutter.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
    "android.permission.WAKE_LOCK",
    "com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE",
)

abstract class CheckPermissions : DefaultTask() {
    @get:InputFile
    abstract val manifest: RegularFileProperty

    @get:Input
    abstract val allowed: SetProperty<String>

    @get:Input
    abstract val required: SetProperty<String>

    @TaskAction
    fun check() {
        val declared = Regex("""<uses-permission(?:-sdk-23)?\s[^>]*?android:name="([^"]+)\"""")
            .findAll(manifest.get().asFile.readText())
            .map { it.groupValues[1] }
            .toSet()
        val extra = declared - allowed.get()
        if (extra.isNotEmpty()) {
            throw GradleException("Permissions outside the allowlist: ${extra.joinToString()}")
        }
        val missing = required.get() - declared
        if (missing.isNotEmpty()) {
            throw GradleException("Required permissions are missing: ${missing.joinToString()}")
        }
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val check = tasks.register<CheckPermissions>("check${name}Permissions") {
            manifest.set(variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST))
            allowed.set(allowedPermissions)
            required.set(requiredPermissions)
        }
        tasks.matching { it.name == "assemble$name" || it.name == "bundle$name" }
            .configureEach { dependsOn(check) }
    }
}
