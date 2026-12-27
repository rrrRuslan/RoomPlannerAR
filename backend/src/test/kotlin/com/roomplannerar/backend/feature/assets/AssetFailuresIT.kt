package com.roomplannerar.backend.feature.assets

import com.roomplannerar.backend.feature.assets.domain.AssetFile
import com.roomplannerar.backend.feature.assets.domain.AssetStore
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.doAnswer
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean
import java.io.IOException

class AssetFailuresIT : AssetApiTestBase() {
    @MockitoSpyBean lateinit var store: AssetStore

    @BeforeEach
    fun publish() {
        fixture.reset()
        publisher.refresh()
    }

    @Test
    fun `modelCatalog_modelDownloadFailuresAreReported_unreadableStorageGives503WithRetryAfter`() {
        doAnswer { throw IOException("/secret/path") }.`when`(store).size(anyFile())

        val response = fetch(fixture.glb.path)

        response.status shouldBe 503
        response.header("Retry-After") shouldBe "60"
        response.body.toString(Charsets.UTF_8) shouldNotContain "secret"
        assertAssetContract(response)
    }

    @Test
    fun `modelCatalog_modelDownloadFailuresAreReported_unexpectedFailureGives500`() {
        doAnswer { error("/secret/path") }.`when`(store).size(anyFile())

        val response = fetch(fixture.glb.path)

        response.status shouldBe 500
        response.body.toString(Charsets.UTF_8) shouldNotContain "secret"
        assertAssetContract(response)
    }

    private fun anyFile(): AssetFile {
        any(AssetFile::class.java)
        return fixture.glb.assetFile()
    }

    companion object {
        private val fixture = CatalogFixture().apply { reset() }

        @DynamicPropertySource
        @JvmStatic
        fun properties(registry: DynamicPropertyRegistry) = fixture.register(registry)
    }
}
