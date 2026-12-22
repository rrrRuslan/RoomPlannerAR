package com.roomplannerar.backend.feature.launch

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.test.context.TestPropertySource

private const val LIMIT = 3

/** Довірених проксі немає: `X-Forwarded-For` ігнорується, ліміт рахується за адресою зʼєднання. */
@SeededLaunchData
@TestPropertySource(properties = ["api.rate-limit.max-requests=$LIMIT", "api.rate-limit.window=PT1M"])
class LaunchRateLimitUntrustedProxyIT : LaunchApiTestBase() {
    @Test
    fun `app-launch (non-functional) - rate limit - forged X-Forwarded-For from an untrusted peer does not bypass the limit`() {
        repeat(LIMIT) { index -> get("/api/v1/guide", "X-Forwarded-For" to "198.51.100.$index").statusCode.value() shouldBe 200 }

        val response = get("/api/v1/guide", "X-Forwarded-For" to "198.51.100.200")

        response.statusCode.value() shouldBe 429
        (response.headers.getFirst("Retry-After")!!.toLong() >= 1) shouldBe true
    }
}
