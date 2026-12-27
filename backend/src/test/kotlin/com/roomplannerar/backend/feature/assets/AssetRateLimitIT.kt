package com.roomplannerar.backend.feature.assets

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource
import java.util.concurrent.atomic.AtomicInteger

private const val API_LIMIT = 2
private const val ASSETS_LIMIT = 4
private const val TOO_MANY = 429

private enum class Bucket { API, ASSETS, NONE }

/** Кожна перевірка бере нову адресу клієнта за довіреним проксі, тож лічильники не перетинаються. */
@TestPropertySource(properties = ["launch.seed-enabled=false", "api.rate-limit.trusted-proxies=127.0.0.1/32,::1/128"])
class AssetRateLimitIT : AssetApiTestBase() {
    private val menu = "/api/v1/catalog/menu"
    private val asset = fixture.glb.path

    private fun client() = "X-Forwarded-For" to "203.0.113.${addresses.incrementAndGet()}"

    private fun exhaust(
        path: String,
        limit: Int,
        client: Pair<String, String>,
    ) = repeat(limit) { fetch(path, client).status shouldBe 200 }

    @Test
    fun `modelCatalog_modelDownloadFailuresAreReported_rateLimitedDownloadGives429`() {
        val client = client()
        exhaust(asset, ASSETS_LIMIT, client)

        val response = fetch(asset, client)

        response.status shouldBe TOO_MANY
        (response.header("Retry-After")!!.toLong() in 1..60) shouldBe true
        assertAssetContract(response)
    }

    @Test
    fun `modelCatalog_catalogContentComesFromLaunchData_exhaustedFileLimitDoesNotBlockTheCatalog`() {
        val client = client()
        exhaust(asset, ASSETS_LIMIT, client)

        fetch(asset, client).status shouldBe TOO_MANY
        exhaust(menu, API_LIMIT, client)
        fetch(menu, client).status shouldBe TOO_MANY
    }

    @Test
    fun `modelCatalog_modelIsDownloadedOnFirstSelection_exhaustedApiLimitDoesNotBlockDownloads`() {
        val client = client()
        exhaust(menu, API_LIMIT, client)

        fetch(menu, client).status shouldBe TOO_MANY
        exhaust(asset, ASSETS_LIMIT, client)
    }

    @Test
    fun `modelCatalog_modelIsDownloadedOnFirstSelection_pathSpellingDoesNotChangeTheRateLimitOfAnOperation`() {
        val id = fixture.glb.assetId
        val expected =
            mapOf(
                "/api/v1/assets" to Bucket.API,
                "/api/v1/assets/../catalog/menu" to Bucket.API,
                "/api/v1/assets/%2e%2e/catalog/menu" to Bucket.API,
                "/api/v1/assets/%2E%2E/catalog/menu" to Bucket.API,
                "/api/v1/assets/.%2e/catalog/menu" to Bucket.API,
                "/api/v1/assets/..;x=1/catalog/menu" to Bucket.API,
                "/api/v1/catalog/menu;x=/api/v1/assets/" to Bucket.API,
                "/api/v1/assets%2F..%2Fcatalog%2Fmenu" to Bucket.API,
                "/api/v1/Assets/$id" to Bucket.API,
                "/api/v1/assets/%2e%2e" to Bucket.API,
                "/api/v1/assets/.." to Bucket.API,
                "/api/v1/assets/.%2E;x=1" to Bucket.API,
                "/api/v1/assets/%2e" to Bucket.API,
                "/api/v1/assets/..%2Fcatalog%2Fmenu" to Bucket.ASSETS,
                "/api/v1//assets/$id" to Bucket.ASSETS,
                "/api/v1/assets;x=1/$id" to Bucket.ASSETS,
                "/api/v1/assets/$id;x=1" to Bucket.ASSETS,
                "/api/v1/%61ssets/$id" to Bucket.ASSETS,
                "/api/v1/catalog/../assets/$id" to Bucket.ASSETS,
                "/API/v1/assets/$id" to Bucket.NONE,
            )

        expected.forEach { (path, bucket) ->
            val api = client().also { exhaust(menu, API_LIMIT, it) }
            val files = client().also { exhaust(asset, ASSETS_LIMIT, it) }
            val withApiExhausted = fetch(path, api)
            val withFilesExhausted = fetch(path, files)

            (path to (withApiExhausted.status == TOO_MANY)) shouldBe (path to (bucket == Bucket.API))
            (path to (withFilesExhausted.status == TOO_MANY)) shouldBe (path to (bucket == Bucket.ASSETS))
            // Ліміт файлів не дістається жодній іншій операції: під ним відповідає лише getAsset або 404.
            val reachedOperation = withApiExhausted.status != TOO_MANY && bucket != Bucket.NONE
            if (reachedOperation) (path to (withApiExhausted.status in listOf(200, 404))) shouldBe (path to true)
            if (withApiExhausted.status == 200) (path to withApiExhausted.header("Content-Type")) shouldBe (path to fixture.glb.contentType)
        }
    }

    companion object {
        private val fixture = CatalogFixture().apply { reset() }
        private val addresses = AtomicInteger()

        @DynamicPropertySource
        @JvmStatic
        fun properties(registry: DynamicPropertyRegistry) {
            fixture.register(registry)
            // Реєструється пізніше за значення з fixture.register, тож перекриває його.
            registry.add("api.rate-limit.max-requests") { API_LIMIT }
            registry.add("api.rate-limit.assets-max-requests") { ASSETS_LIMIT }
        }
    }
}
