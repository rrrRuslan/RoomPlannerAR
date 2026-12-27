package com.roomplannerar.backend.feature.assets

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource

private const val LIMIT = 2

@TestPropertySource(properties = ["launch.seed-enabled=false"])
class AssetRateLimitIT : AssetApiTestBase() {
    @Test
    fun `modelCatalog_modelDownloadFailuresAreReported_rateLimitedDownloadGives429`() {
        repeat(LIMIT) { fetch(fixture.glb.path) }

        val response = fetch(fixture.glb.path)

        response.status shouldBe 429
        (response.header("Retry-After")!!.toLong() in 1..60) shouldBe true
        assertAssetContract(response)
    }

    companion object {
        private val fixture = CatalogFixture().apply { reset() }

        @DynamicPropertySource
        @JvmStatic
        fun properties(registry: DynamicPropertyRegistry) {
            fixture.register(registry)
            registry.add("api.rate-limit.max-requests") { LIMIT }
        }
    }
}
