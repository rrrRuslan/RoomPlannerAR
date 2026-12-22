package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.feature.launch.ASSET_BASE
import com.roomplannerar.backend.feature.launch.data.ConfiguredLaunchContentSource
import com.roomplannerar.backend.feature.launch.data.LaunchProperties
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ConfiguredLaunchContentSourceTest {
    private val mapper = ObjectMapper()

    @Test
    fun `app-launch - Forced update blocks the app - blank settings leave out client entries and fields`() {
        val properties =
            LaunchProperties(
                clients =
                    LaunchProperties.Clients(
                        androidNative = LaunchProperties.Policy(minVersion = " 2.0.0 "),
                        flutterIos = LaunchProperties.Policy(),
                    ),
            )

        val clients = ConfiguredLaunchContentSource(properties, mapper).load(LaunchDocumentKind.CLIENT_CONFIG)["clients"]

        clients.toString() shouldBe """{"androidNative":{"minVersion":"2.0.0"}}"""
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - without the dev seed the catalog is empty and valid`() {
        val source = ConfiguredLaunchContentSource(LaunchProperties(publicBaseUrl = ASSET_BASE), mapper)

        source.load(LaunchDocumentKind.CATALOG_MODELS).toString() shouldBe """{"models":[]}"""
        source.load(LaunchDocumentKind.CATALOG_MENU).toString() shouldBe """{"rooms":[],"categories":[]}"""
        source.load(LaunchDocumentKind.CATALOG_TAGS).toString() shouldBe """{"tagTypes":[],"tags":[]}"""
        source.load(LaunchDocumentKind.GUIDE).toString() shouldBe """{"topics":[]}"""
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - the dev seed takes file hosts from the public base URL`() {
        val source = ConfiguredLaunchContentSource(LaunchProperties(publicBaseUrl = "$ASSET_BASE/", seedEnabled = true), mapper)

        val text = source.load(LaunchDocumentKind.GUIDE).toString()

        text.contains("\"videoUrl\":\"$ASSET_BASE/api/v1/assets/") shouldBe true
        text.contains("{{assetBaseUrl}}") shouldBe false
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - the dev seed without a public base URL fails at startup`() {
        shouldThrow<IllegalStateException> { ConfiguredLaunchContentSource(LaunchProperties(seedEnabled = true), mapper) }
    }
}
