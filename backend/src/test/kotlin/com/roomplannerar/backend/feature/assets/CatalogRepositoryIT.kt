package com.roomplannerar.backend.feature.assets

import com.roomplannerar.backend.feature.launch.ASSET_BASE
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource

/** Каталог з репозиторію має перевагу над dev-набором, гайд лишається з dev-набору. */
@TestPropertySource(properties = ["launch.seed-enabled=true"])
class CatalogRepositoryIT : AssetApiTestBase() {
    @BeforeEach
    fun publish() {
        fixture.reset()
        publisher.refresh()
    }

    @Test
    fun `modelCatalog_catalogContentComesFromLaunchData_repositoryCatalogIsPublishedWithPublicUrls`() {
        listOf("menu", "tags", "models").forEach { name ->
            val response = get("/api/v1/catalog/$name")

            response.statusCode.value() shouldBe 200
            assertContract("/api/v1/catalog/$name", response)
        }
        models() shouldHaveSize 1
        models()[0]["files"]["android"]["url"].asText() shouldBe "$ASSET_BASE${fixture.glb.path}"
        json(get("/api/v1/catalog/menu"))["rooms"][0]["posterUrl"].asText() shouldBe "$ASSET_BASE${fixture.poster.path}"
    }

    @Test
    fun `modelCatalog_catalogContentComesFromLaunchData_repositoryCatalogReplacesTheDevSeedButNotTheGuide`() {
        json(get("/api/v1/catalog/menu"))["rooms"] shouldHaveSize 1
        json(get("/api/v1/guide"))["topics"] shouldHaveSize 4
        // Відео dev-набору вигадані: їх немає в assets.json.
        val video = json(get("/api/v1/guide"))["topics"][0]["videoUrl"].asText()
        fetch(video.removePrefix(ASSET_BASE)).status shouldBe 404
    }

    @Test
    fun `modelCatalog_catalogContentComesFromLaunchData_documentWithDifferentChecksumInAssetListIsNotReplaced`() {
        val etag = get("/api/v1/catalog/models").headers.getFirst("ETag")
        val other = fixture.glb.entry + ("sha256" to fixture.usdz.sha256) + ("file" to "${fixture.usdz.sha256}.glb")
        fixture.reset(modelVersion = 2, entries = mapOf(fixture.glb.assetId to other))

        publisher.refresh()

        get("/api/v1/catalog/models").headers.getFirst("ETag") shouldBe etag
    }

    @Test
    fun `modelCatalog_catalogAvailabilityStates_validEmptyCatalog`() {
        fixture.empty()
        publisher.refresh()

        val response = get("/api/v1/catalog/models")

        response.statusCode.value() shouldBe 200
        models().toList().shouldBeEmpty()
        assertContract("/api/v1/catalog/models", response)
    }

    companion object {
        private val fixture = CatalogFixture().apply { reset() }

        @DynamicPropertySource
        @JvmStatic
        fun properties(registry: DynamicPropertyRegistry) = fixture.register(registry)
    }
}
