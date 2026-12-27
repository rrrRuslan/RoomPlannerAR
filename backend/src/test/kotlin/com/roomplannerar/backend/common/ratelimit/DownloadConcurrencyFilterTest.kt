package com.roomplannerar.backend.common.ratelimit

import com.fasterxml.jackson.databind.ObjectMapper
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import jakarta.servlet.FilterChain
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.web.ServerProperties
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import java.io.IOException

class DownloadConcurrencyFilterTest {
    private val limiter = ConcurrencyLimiter(maxPerKey = 1, maxTotal = 1)
    private val filter = DownloadConcurrencyFilter(limiter, ClientAddressResolver(emptyList()), ObjectMapper())

    private fun request() = MockHttpServletRequest("GET", "/api/v1/assets/x").apply { servletPath = "/api/v1/assets/x" }

    @Test
    fun `modelCatalog_modelDownloadFailuresAreReported_failedDownloadReleasesTheSlot`() {
        val failing = FilterChain { _, _ -> throw IOException("aborted") }

        shouldThrow<IOException> { filter.doFilter(request(), MockHttpServletResponse(), failing) }

        limiter.active() shouldBe 0
        limiter.trackedKeys() shouldBe 0
    }

    @Test
    fun `modelCatalog_modelDownloadFailuresAreReported_downloadLimitMustLeaveThreadsForTheApi`() {
        val server = ServerProperties().apply { tomcat.threads.max = 199 }
        val configuration = RateLimitConfiguration()

        shouldThrow<IllegalStateException> { configuration.downloadConcurrencyLimiter(RateLimitProperties(), server) }
        server.tomcat.threads.max = 200
        configuration.downloadConcurrencyLimiter(RateLimitProperties(), server).active() shouldBe 0
    }
}
