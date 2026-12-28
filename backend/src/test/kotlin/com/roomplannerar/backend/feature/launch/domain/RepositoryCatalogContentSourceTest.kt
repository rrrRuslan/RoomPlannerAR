package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.feature.assets.CatalogFixture
import com.roomplannerar.backend.feature.launch.ASSET_BASE
import com.roomplannerar.backend.feature.launch.data.ConfiguredLaunchContentSource
import com.roomplannerar.backend.feature.launch.data.LaunchProperties
import com.roomplannerar.backend.feature.launch.data.RepositoryCatalogContentSource
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test
import java.nio.file.Files

class RepositoryCatalogContentSourceTest {
    private val mapper = ObjectMapper()
    private val fixture = CatalogFixture().apply { reset() }

    private val configured =
        LaunchProperties(
            publicBaseUrl = ASSET_BASE,
            assetsDir = fixture.assetsDir.toString(),
            catalogLocation = fixture.catalogDir.toUri().toString(),
        )

    private fun source(properties: LaunchProperties) =
        RepositoryCatalogContentSource(properties, mapper, ConfiguredLaunchContentSource(properties, mapper))

    private fun models(source: LaunchContentSource) = source.load(LaunchDocumentKind.CATALOG_MODELS)["models"].toList()

    @Test
    fun `modelCatalog_catalogContentComesFromLaunchData_repositoryCatalogNeedsAssetsDir`() {
        val source = source(configured.copy(assetsDir = ""))

        models(source).shouldBeEmpty()
        source.assets(LaunchDocumentKind.CATALOG_MODELS) shouldBe null
        models(source(configured)) shouldHaveSize 1
        source(configured).assets(LaunchDocumentKind.CATALOG_MODELS) shouldNotBe null
    }

    @Test
    fun `modelCatalog_catalogAvailabilityStates_missingRepositoryCatalogGivesAnEmptyCatalog`() {
        val source = source(configured.copy(catalogLocation = "classpath:no-such-catalog"))

        models(source).shouldBeEmpty()
        source.assets(LaunchDocumentKind.CATALOG_MODELS) shouldBe null
    }

    @Test
    fun `modelCatalog_catalogContentComesFromLaunchData_repositoryCatalogRequiresPublicBaseUrl`() {
        shouldThrow<IllegalStateException> { source(configured.copy(publicBaseUrl = "")) }
    }

    @Test
    fun `userGuide_guideMenuSections_repositoryGuideNeedsAssetsDir`() {
        fixture.guide()

        topics(source(configured)) shouldHaveSize 2
        topics(source(configured.copy(assetsDir = ""))).shouldBeEmpty()
        topics(source(configured.copy(assetsDir = "", seedEnabled = true))) shouldHaveSize 4
        source(configured.copy(assetsDir = "")).assets(LaunchDocumentKind.GUIDE) shouldBe null
    }

    @Test
    fun `userGuide_guideMenuSections_guideWithoutCatalogLeavesTheCatalogEmpty`() {
        fixture.guide()
        listOf("catalog-menu", "catalog-tags", "catalog-models").forEach {
            Files.delete(fixture.catalogDir.resolve("$it.json"))
        }

        val source = source(configured)

        models(source).shouldBeEmpty()
        source.assets(LaunchDocumentKind.CATALOG_MODELS) shouldBe null
        topics(source) shouldHaveSize 2
    }

    private fun topics(source: LaunchContentSource) = source.load(LaunchDocumentKind.GUIDE)["topics"].toList()
}
