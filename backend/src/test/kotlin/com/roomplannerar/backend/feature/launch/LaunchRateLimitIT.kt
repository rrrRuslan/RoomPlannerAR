package com.roomplannerar.backend.feature.launch

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.test.context.TestPropertySource
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

private const val LIMIT = 3

/** Тестовий клієнт підключається з loopback, який налаштовано як довірений проксі. */
@SeededLaunchData
@TestPropertySource(
    properties = [
        "api.rate-limit.max-requests=$LIMIT",
        "api.rate-limit.window=PT1M",
        "api.rate-limit.trusted-proxies=127.0.0.1/32,::1/128",
    ],
)
class LaunchRateLimitIT : LaunchApiTestBase() {
    @LocalServerPort
    private var serverPort = 0

    private fun forwarded(vararg chain: String) = "X-Forwarded-For" to chain.joinToString(", ")

    @Test
    fun `app-launch (non-functional) - rate limit - requests over the limit get 429 with Retry-After`() {
        val client = forwarded("203.0.113.10")
        repeat(LIMIT) { get("/api/v1/guide", client).statusCode.value() shouldBe 200 }

        val response = get("/api/v1/guide", client)

        response.statusCode.value() shouldBe 429
        json(response)["code"].asText() shouldBe "rate_limited"
        json(response)["type"].asText() shouldBe "urn:roomplannerar:problem:rate_limited"
        val retryAfter = response.headers.getFirst("Retry-After")!!.toLong()
        (retryAfter in 1..60) shouldBe true
        response.body.orEmpty() shouldNotContain "203.0.113.10"
    }

    @Test
    fun `app-launch (non-functional) - rate limit - 429 response conforms to openapi yaml for every launch operation`() {
        PATHS.values.forEachIndexed { index, path ->
            val client = forwarded("203.0.113.${20 + index}")
            repeat(LIMIT) { get(path, client) }

            assertContract(path, get(path, client))
        }
    }

    @Test
    fun `app-launch (non-functional) - rate limit - the limit is per client address behind a trusted proxy`() {
        val first = forwarded("203.0.113.40")
        repeat(LIMIT + 1) { get("/api/v1/catalog/menu", first) }

        get("/api/v1/catalog/menu", first).statusCode.value() shouldBe 429
        get("/api/v1/catalog/menu", forwarded("203.0.113.41")).statusCode.value() shouldBe 200
    }

    @Test
    fun `app-launch (non-functional) - rate limit - a forged leftmost X-Forwarded-For entry does not bypass the limit`() {
        repeat(LIMIT) { index -> get("/api/v1/catalog/tags", forwarded("198.51.100.$index", "203.0.113.50")) }

        get("/api/v1/catalog/tags", forwarded("198.51.100.99", "203.0.113.50")).statusCode.value() shouldBe 429
    }

    @Test
    fun `app-launch (non-functional) - rate limit - health endpoint is not limited`() {
        val client = forwarded("203.0.113.60")
        repeat(LIMIT + 2) { rest.getForEntity("/actuator/health", String::class.java).statusCode.value() shouldBe 200 }
        get("/api/v1/guide", client).statusCode.value() shouldBe 200
    }

    @Test
    fun `app-launch (non-functional) - rate limit - encoded and parameterised paths do not bypass the limit`() {
        listOf("/%61pi/v1/guide", "/api;x=1/v1/guide", "/api/v1;x=1/guide").forEachIndexed { index, path ->
            val client = "203.0.113.${70 + index}"
            repeat(LIMIT) { rawStatus(path, client) }

            // The path either is limited or does not reach the operation at all.
            (rawStatus(path, client) == HTTP_OK) shouldBe false
        }
    }

    private fun rawStatus(
        path: String,
        client: String,
    ): Int {
        val request =
            HttpRequest
                .newBuilder(URI.create("http://localhost:$serverPort$path"))
                .header("X-Forwarded-For", client)
                .build()
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
    }
}

private const val HTTP_OK = 200
