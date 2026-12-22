package com.roomplannerar.backend.common.ratelimit

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Duration

class FixedWindowRateLimiterTest {
    private var now = 1_000_000L

    private fun limiter(
        max: Int = 2,
        keys: Int = 100,
    ) = FixedWindowRateLimiter(max, Duration.ofSeconds(10), keys) { now }

    @Test
    fun `app-launch (non-functional) - rate limit - requests over the limit are rejected with seconds until the window ends`() {
        val limiter = limiter()
        limiter.tryAcquire("a").allowed shouldBe true
        limiter.tryAcquire("a").allowed shouldBe true

        now += 2_500
        val rejected = limiter.tryAcquire("a")

        rejected.allowed shouldBe false
        rejected.retryAfterSeconds shouldBe 8
    }

    @Test
    fun `app-launch (non-functional) - rate limit - Retry-After is at least one second`() {
        val limiter = limiter(max = 1)
        limiter.tryAcquire("a")

        now += 9_999

        limiter.tryAcquire("a").retryAfterSeconds shouldBe 1
    }

    @Test
    fun `app-launch (non-functional) - rate limit - the counter resets when the window ends`() {
        val limiter = limiter(max = 1)
        limiter.tryAcquire("a")
        limiter.tryAcquire("a").allowed shouldBe false

        now += 10_000

        limiter.tryAcquire("a").allowed shouldBe true
    }

    @Test
    fun `app-launch (non-functional) - rate limit - clients are counted separately`() {
        val limiter = limiter(max = 1)
        limiter.tryAcquire("a")

        limiter.tryAcquire("b").allowed shouldBe true
    }

    @Test
    fun `app-launch (non-functional) - rate limit - memory for counters is bounded and the least recently used client is evicted`() {
        val limiter = limiter(max = 1, keys = 3)
        listOf("a", "b", "c", "d", "e").forEach { limiter.tryAcquire(it) }

        limiter.trackedKeys() shouldBe 3
        limiter.tryAcquire("e").allowed shouldBe false
        limiter.tryAcquire("a").allowed shouldBe true
    }

    @Test
    fun `app-launch (non-functional) - rate limit - invalid settings are rejected at startup`() {
        shouldThrow<IllegalArgumentException> { FixedWindowRateLimiter(0, Duration.ofSeconds(1), 1) }
        shouldThrow<IllegalArgumentException> { FixedWindowRateLimiter(1, Duration.ZERO, 1) }
        shouldThrow<IllegalArgumentException> { FixedWindowRateLimiter(1, Duration.ofSeconds(1), 0) }
    }

    @Test
    fun `app-launch (non-functional) - rate limit - only the first rejection in a window is flagged for logging`() {
        val limiter = limiter(max = 1)
        limiter.tryAcquire("a")

        limiter.tryAcquire("a").firstRejection shouldBe true
        limiter.tryAcquire("a").firstRejection shouldBe false

        now += 10_000
        limiter.tryAcquire("a")
        limiter.tryAcquire("a").firstRejection shouldBe true
    }
}
