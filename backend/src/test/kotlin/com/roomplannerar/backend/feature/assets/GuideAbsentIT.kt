package com.roomplannerar.backend.feature.assets

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource

/** Образ з каталогом, але без `guide.json`; dev-набір вимкнений. */
@ExtendWith(OutputCaptureExtension::class)
@TestPropertySource(properties = ["launch.seed-enabled=false"])
class GuideAbsentIT : AssetApiTestBase() {
    @Test
    fun `userGuide_guideMenuSections_catalogWorksWithoutGuideJson`(output: CapturedOutput) {
        publisher.refresh()

        val guide = get("/api/v1/guide")

        guide.statusCode.value() shouldBe 200
        json(guide)["topics"].toList().shouldBeEmpty()
        assertContract("/api/v1/guide", guide)
        models().size() shouldBe 1
        fetch(fixture.glb.path).status shouldBe 200
        // Відео є в assets.json і на диску, але жоден опублікований документ на нього не посилається.
        fetch(fixture.video.path).status shouldBe 404
        output.out shouldNotContain "\"level\":\"ERROR\""
    }

    companion object {
        private val fixture = CatalogFixture().apply { reset() }

        @DynamicPropertySource
        @JvmStatic
        fun properties(registry: DynamicPropertyRegistry) = fixture.register(registry)
    }
}
