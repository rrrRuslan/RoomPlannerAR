package com.roomplannerar.backend.feature.assets

import com.roomplannerar.backend.feature.launch.ASSET_BASE
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource

private const val GUIDE = "/api/v1/guide"

class GuideRepositoryIT : AssetApiTestBase() {
    @BeforeEach
    fun publish() {
        fixture.reset()
        fixture.guide()
        publisher.refresh()
    }

    private fun topics() = json(get(GUIDE))["topics"].toList()

    @Test
    fun `userGuide_guideMenuSections_topicsKeepSectionsOrderAndPlatforms`() {
        val response = get(GUIDE)
        val topics = topics()

        response.statusCode.value() shouldBe 200
        response.headers.getFirst("Content-Language") shouldBe "en"
        assertContract(GUIDE, response)
        topics.map { it["section"].asText() } shouldBe listOf("designs", "scans")
        topics.map { it["position"].asInt() } shouldBe listOf(0, 0)
        topics[0].has("platforms") shouldBe false
        topics[1]["platforms"].map { it.asText() } shouldBe listOf("ios")
        topics[0]["videoUrl"].asText() shouldBe "$ASSET_BASE${fixture.video.path}"
        topics[0]["iconUrl"].asText() shouldBe "$ASSET_BASE${fixture.guideIcon.path}"
        fetch(fixture.guideIcon.path).header("Content-Type") shouldBe "image/png"
    }

    @Test
    fun `localization_backendContentLanguage_repositoryContentIgnoresTheRequestLanguage`() {
        listOf("/api/v1/catalog/menu", "/api/v1/catalog/tags", "/api/v1/catalog/models", GUIDE).forEach { path ->
            val plain = get(path)
            listOf("uk-UA,uk;q=0.9", "de", "*", "not a language").forEach { language ->
                val localized = get(path, "Accept-Language" to language)

                localized.statusCode.value() shouldBe 200
                localized.headers.getFirst("Content-Language") shouldBe "en"
                localized.headers.getFirst("ETag") shouldBe plain.headers.getFirst("ETag")
                localized.body shouldBe plain.body
                assertContract(path, localized)
            }
            val etag = plain.headers.getFirst("ETag")!!
            get(path, "If-None-Match" to etag, "Accept-Language" to "uk-UA").statusCode.value() shouldBe 304
        }
    }

    companion object {
        private val fixture =
            CatalogFixture().apply {
                reset()
                guide()
            }

        @DynamicPropertySource
        @JvmStatic
        fun properties(registry: DynamicPropertyRegistry) = fixture.register(registry)
    }
}
