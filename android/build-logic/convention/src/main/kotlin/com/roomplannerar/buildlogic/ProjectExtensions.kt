package com.roomplannerar.buildlogic

import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.artifacts.dsl.DependencyHandler
import org.gradle.kotlin.dsl.getByType

/** Version catalog `gradle/libs.versions.toml` for convention plugins. */
internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.library(alias: String) = findLibrary(alias).get()

internal fun VersionCatalog.plugin(alias: String): String = findPlugin(alias).get().get().pluginId

internal fun VersionCatalog.version(alias: String): String = findVersion(alias).get().requiredVersion

internal fun DependencyHandler.implementation(dep: Any) = add("implementation", dep)

internal fun DependencyHandler.ksp(dep: Any) = add("ksp", dep)

internal fun DependencyHandler.testImplementation(dep: Any) = add("testImplementation", dep)

internal fun DependencyHandler.debugImplementation(dep: Any) = add("debugImplementation", dep)
