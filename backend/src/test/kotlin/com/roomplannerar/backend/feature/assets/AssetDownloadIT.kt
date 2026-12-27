package com.roomplannerar.backend.feature.assets

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.security.MessageDigest

private const val IMMUTABLE = "public, max-age=31536000, immutable"

class AssetDownloadIT : AssetApiTestBase() {
    @BeforeEach
    fun publish() {
        fixture.reset()
        publisher.refresh()
    }

    private val size = fixture.glb.bytes.size

    private fun range(value: String) = fetch(fixture.glb.path, "Range" to value)

    @Test
    fun `modelCatalog_modelIsDownloadedOnFirstSelection_firstSelectionDownloadsAndHandsOffTheModel`() {
        val files = models()[0]["files"]

        listOf("ios" to fixture.usdz, "android" to fixture.glb).forEach { (platform, file) ->
            val declared = files[platform]
            val response = fetch(java.net.URI(declared["url"].asText()).rawPath)

            response.status shouldBe 200
            response.body.size shouldBe declared["sizeBytes"].asInt()
            sha256(response.body) shouldBe declared["sha256"].asText()
            response.header("Content-Type") shouldBe file.contentType
            response.header("Content-Length") shouldBe file.bytes.size.toString()
            response.header("ETag") shouldBe "\"${file.sha256}\""
            response.header("Cache-Control") shouldBe IMMUTABLE
            response.header("Accept-Ranges") shouldBe "bytes"
            response.header("X-Content-Type-Options") shouldBe "nosniff"
            assertAssetContract(response)
        }
    }

    @Test
    fun `modelCatalog_catalogContentComesFromLaunchData_previewPosterAndIconAreServed`() {
        listOf(fixture.preview, fixture.poster, fixture.icon).forEach { file ->
            val response = fetch(file.path, "Accept" to file.contentType)

            response.status shouldBe 200
            response.header("Content-Type") shouldBe file.contentType
            response.body.contentEquals(file.bytes) shouldBe true
            assertAssetContract(response)
        }
    }

    @Test
    fun `modelCatalog_modelVersionUpdates_newModelVersionWithConnection`() {
        fixture.reset(modelVersion = 2, android = fixture.glbVersion2)
        publisher.refresh()

        val model = models()[0]
        val response = fetch(fixture.glbVersion2.path)

        model["version"].asInt() shouldBe 2
        model["files"]["android"]["url"].asText().endsWith(fixture.glbVersion2.path) shouldBe true
        response.status shouldBe 200
        sha256(response.body) shouldBe model["files"]["android"]["sha256"].asText()
        fetch(fixture.glb.path).status shouldBe 404
    }

    @Test
    fun `modelCatalog_modelIsDownloadedOnFirstSelection_rangeReturnsTheRequestedBytes`() {
        listOf(
            "bytes=0-99" to 0..99,
            "bytes=300-399" to 300..399,
            "bytes=-100" to (size - 100 until size),
            "bytes=900-" to (900 until size),
            "bytes=990-5000" to (990 until size),
            "bytes=-5000" to (0 until size),
            "bytes=999-999" to 999..999,
            "BYTES=5-6 ," to 5..6,
            "bytes=0-99999999999999999999" to (0 until size),
        ).forEach { (header, expected) ->
            val response = range(header)

            response.status shouldBe 206
            response.header("Content-Range") shouldBe "bytes ${expected.first}-${expected.last}/$size"
            response.header("Content-Length") shouldBe expected.count().toString()
            response.header("Cache-Control") shouldBe IMMUTABLE
            response.header("Accept-Ranges") shouldBe "bytes"
            response.body.contentEquals(fixture.glb.bytes.sliceArray(expected)) shouldBe true
            assertAssetContract(response)
        }
    }

    @Test
    fun `modelCatalog_modelIsDownloadedOnFirstSelection_unsatisfiableOrMultipleRangesAreRejected`() {
        listOf("bytes=$size-", "bytes=5000-6000", "bytes=-0", "bytes=0-1,5-6", "bytes=0-1, -5").forEach { header ->
            val response = range(header)

            response.status shouldBe 416
            response.header("Content-Range") shouldBe "bytes */$size"
            response.header("Content-Type") shouldBe "application/problem+json"
            objectMapper.readTree(response.body)["code"].asText() shouldBe "range_not_satisfiable"
            assertAssetContract(response)
        }
    }

    @Test
    fun `modelCatalog_modelIsDownloadedOnFirstSelection_invalidOrOverlongRangeIsIgnored`() {
        val overlong = "bytes=0-" + "0".repeat(130) + "9"

        listOf("bytes=abc", "bytes=9-1", "bytes=-", "bytes=", "items=0-1", "bytes=0-1,x", "bytes 0-1", overlong).forEach { header ->
            val response = range(header)

            response.status shouldBe 200
            response.header("Content-Range") shouldBe null
            response.body.contentEquals(fixture.glb.bytes) shouldBe true
            assertAssetContract(response)
        }
    }

    @Test
    fun `modelCatalog_modelIsDownloadedOnFirstSelection_ifRangeIsIgnored`() {
        val response = fetch(fixture.glb.path, "Range" to "bytes=0-9", "If-Range" to "\"other\"")

        response.status shouldBe 206
        response.body.size shouldBe 10
    }

    @Test
    fun `modelCatalog_downloadedModelsAreCachedOnTheDevice_matchingETagGivesNotModified`() {
        val etag = "\"${fixture.glb.sha256}\""

        listOf(etag, "W/$etag", "\"other\", $etag", "*").forEach { value ->
            val response = fetch(fixture.glb.path, "If-None-Match" to value, "Range" to "bytes=0-9")

            response.status shouldBe 304
            response.body.size shouldBe 0
            response.header("ETag") shouldBe etag
            response.header("Cache-Control") shouldBe IMMUTABLE
            assertAssetContract(response)
        }
        fetch(fixture.glb.path, "If-None-Match" to "\"other\"").status shouldBe 200
        fetch(fixture.glb.path, "If-None-Match" to "garbage $etag").status shouldBe 200
    }

    @Test
    fun `modelCatalog_modelIsDownloadedOnFirstSelection_headGivesHeadersWithoutBodyAndIgnoresRange`() {
        val response = fetch(fixture.glb.path, "Range" to "bytes=0-9", method = "HEAD")

        response.status shouldBe 200
        response.body.size shouldBe 0
        response.header("Content-Length") shouldBe size.toString()
        response.header("ETag") shouldBe "\"${fixture.glb.sha256}\""
        response.header("Content-Range") shouldBe null
    }

    @Test
    fun `modelCatalog_modelIsDownloadedOnFirstSelection_missingFileReturnsNotFound`() {
        val unknown =
            listOf(
                "99999999-9999-4999-8999-999999999999",
                "not-a-uuid",
                "${fixture.glb.assetId}0",
                "x".repeat(200),
                fixture.glb.assetId.replace('0', 'A'),
                "..%2F..%2Fapplication.yml",
                "%2e%2e%2f${fixture.glb.fileName}",
                "..%2fassets",
                fixture.glb.fileName,
                "%2E%2E",
                "../x",
                "",
            )

        unknown.forEach { id -> assertNotFound(fetch("/api/v1/assets/$id")) }
    }

    @Test
    fun `modelCatalog_modelVersionUpdates_removedModelFileReturnsNotFound`() {
        // Файл є в assets.json і на диску, але жоден опублікований документ на нього не посилається.
        assertNotFound(fetch(fixture.removed.path))
    }

    @Test
    fun `modelCatalog_modelIsDownloadedOnFirstSelection_fileRemovedAfterPublicationReturnsNotFound`() {
        fixture.delete(fixture.glb)

        assertNotFound(fetch(fixture.glb.path))
        fetch(fixture.usdz.path).status shouldBe 200
    }

    @Test
    fun `modelCatalog_modelIsDownloadedOnFirstSelection_symbolicLinkDoesNotLeaveTheAssetsDirectory`() {
        fixture.replaceWithSymlink(fixture.glb)

        assertNotFound(fetch(fixture.glb.path))
    }

    private fun assertNotFound(response: AssetResponse) {
        response.status shouldBe 404
        response.header("Content-Type") shouldBe "application/problem+json"
        response.header("X-Content-Type-Options") shouldBe "nosniff"
        objectMapper.readTree(response.body)["code"].asText() shouldBe "not_found"
        assertAssetContract(response)
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        private val fixture = CatalogFixture().apply { reset() }

        @DynamicPropertySource
        @JvmStatic
        fun properties(registry: DynamicPropertyRegistry) = fixture.register(registry)
    }
}
