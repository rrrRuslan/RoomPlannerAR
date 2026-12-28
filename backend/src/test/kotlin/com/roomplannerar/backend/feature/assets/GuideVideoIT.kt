package com.roomplannerar.backend.feature.assets

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource

private const val IMMUTABLE = "public, max-age=31536000, immutable"

/** Запити, які роблять AVPlayer і ExoPlayer під час стрімінгу. */
class GuideVideoIT : AssetApiTestBase() {
    @BeforeEach
    fun publish() {
        fixture.reset()
        fixture.guide()
        publisher.refresh()
    }

    private val video = fixture.video
    private val size = video.bytes.size

    private fun assertVideoHeaders(response: AssetResponse) {
        response.header("Content-Type") shouldBe "video/mp4"
        response.header("Accept-Ranges") shouldBe "bytes"
        response.header("Cache-Control") shouldBe IMMUTABLE
        response.header("X-Content-Type-Options") shouldBe "nosniff"
        response.header("ETag") shouldBe "\"${video.sha256}\""
    }

    @Test
    fun `userGuide_guideVideoPlayback_wholeFileIsServedAsMp4`() {
        val response = fetch(video.path)

        response.status shouldBe 200
        response.header("Content-Length") shouldBe size.toString()
        response.body.contentEquals(video.bytes) shouldBe true
        assertVideoHeaders(response)
        assertAssetContract(response)
    }

    @Test
    fun `userGuide_guideVideoPlayback_playerRangesReturnPartialContent`() {
        listOf(
            "bytes=0-1" to (0..1),
            "bytes=0-" to (0 until size),
            "bytes=1000-1999" to (1000..1999),
            "bytes=4000-" to (4000 until size),
            "bytes=-64" to (size - 64 until size),
            "bytes=4990-9999" to (4990 until size),
        ).forEach { (header, expected) ->
            val response = fetch(video.path, "Range" to header)

            response.status shouldBe 206
            response.header("Content-Range") shouldBe "bytes ${expected.first}-${expected.last}/$size"
            response.header("Content-Length") shouldBe expected.count().toString()
            response.body.contentEquals(video.bytes.sliceArray(expected)) shouldBe true
            assertVideoHeaders(response)
            assertAssetContract(response)
        }
    }

    @Test
    fun `userGuide_guideVideoPlayback_rangePastTheEndIsNotSatisfiable`() {
        val response = fetch(video.path, "Range" to "bytes=$size-")

        response.status shouldBe 416
        response.header("Content-Range") shouldBe "bytes */$size"
        assertAssetContract(response)
    }

    @Test
    fun `userGuide_guideVideoPlayback_headReportsTheSizeWithoutABody`() {
        val response = fetch(video.path, method = "HEAD")

        response.status shouldBe 200
        response.body.size shouldBe 0
        response.header("Content-Length") shouldBe size.toString()
        assertVideoHeaders(response)
    }

    @Test
    fun `userGuide_guideVideoLoadFailures_serverErrorOrMissingVideo`() {
        val unknown = listOf("99999999-9999-4999-8999-999999999999", "..%2F${video.fileName}", "%2e%2e%2fguide.json")
        unknown.forEach { assertNotFound(fetch("/api/v1/assets/$it", "Range" to "bytes=0-1")) }

        fixture.delete(video)

        assertNotFound(fetch(video.path, "Range" to "bytes=0-1"))
        fetch(fixture.guideIcon.path).status shouldBe 200
    }

    private fun assertNotFound(response: AssetResponse) {
        response.status shouldBe 404
        response.header("X-Content-Type-Options") shouldBe "nosniff"
        assertAssetContract(response)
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
