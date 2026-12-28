package com.roomplannerar.backend.feature.assets

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource

/** Відео гайду не скопіювали на сервер до старту. */
class GuideMissingVideoIT : AssetApiTestBase() {
    @Test
    fun `userGuide_guideVideoLoadFailures_guideWithMissingVideoIsUnavailableUntilTheFileAppears`() {
        val unavailable = get("/api/v1/guide")

        unavailable.statusCode.value() shouldBe 503
        assertContract("/api/v1/guide", unavailable)
        models().size() shouldBe 1
        fetch(fixture.video.path).status shouldBe 404

        fixture.store(fixture.video)
        publisher.refresh()

        get("/api/v1/guide").statusCode.value() shouldBe 200
        fetch(fixture.video.path).status shouldBe 200
    }

    companion object {
        private val fixture =
            CatalogFixture().apply {
                reset()
                guide()
                delete(video)
            }

        @DynamicPropertySource
        @JvmStatic
        fun properties(registry: DynamicPropertyRegistry) = fixture.register(registry)
    }
}
