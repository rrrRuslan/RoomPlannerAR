package com.roomplannerar.backend.feature.assets

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource

/** Файла моделі на старті немає, а постер веде за межі `ASSETS_DIR`: ці два документи не публікуються. */
@ExtendWith(OutputCaptureExtension::class)
class CatalogMissingFilesIT : AssetApiTestBase() {
    @Test
    fun `modelCatalog_catalogContentComesFromLaunchData_documentWithMissingFilesIsPublishedOnceTheyAreThere`(output: CapturedOutput) {
        get("/api/v1/catalog/models").statusCode.value() shouldBe 503
        get("/api/v1/catalog/menu").statusCode.value() shouldBe 503
        get("/api/v1/catalog/tags").statusCode.value() shouldBe 200
        get("/api/v1/client-config").statusCode.value() shouldBe 200

        publisher.refresh()

        output.out shouldContain "\"log\":{\"level\":\"ERROR\""
        output.out shouldContain fixture.usdz.assetId
        output.out shouldContain fixture.poster.assetId

        fixture.reset()
        publisher.refresh()

        get("/api/v1/catalog/models").statusCode.value() shouldBe 200
        get("/api/v1/catalog/menu").statusCode.value() shouldBe 200
    }

    companion object {
        private val fixture =
            CatalogFixture().apply {
                reset(entries = mapOf(POSTER_ID to mapOf("file" to "../outside.jpg", "contentType" to "image/jpeg")))
                delete(usdz)
            }

        @DynamicPropertySource
        @JvmStatic
        fun properties(registry: DynamicPropertyRegistry) = fixture.register(registry)
    }
}

private const val POSTER_ID = "00000000-0000-5000-8000-000000000004"
