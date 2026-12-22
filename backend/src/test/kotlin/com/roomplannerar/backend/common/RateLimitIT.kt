package com.roomplannerar.backend.common

import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.IntegrationTestBase
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.context.annotation.Import
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.test.context.TestPropertySource
import java.net.URI

/** Ліміт 2 запити за вікно; тестовий клієнт з loopback налаштований як довірений проксі, клієнтів розрізняє `X-Forwarded-For`. */
@Import(HttpLayerProbes::class)
@TestPropertySource(
    properties = [
        "api.rate-limit.max-requests=2",
        "api.rate-limit.window=PT1M",
        "api.rate-limit.trusted-proxies=127.0.0.1/32,::1/128",
    ],
)
class RateLimitIT : IntegrationTestBase() {
    @Autowired lateinit var rest: TestRestTemplate

    @Autowired lateinit var mapper: ObjectMapper

    private fun get(
        path: String,
        client: String,
    ): ResponseEntity<String> {
        val h = HttpHeaders().apply { add("X-Forwarded-For", client) }
        return rest.exchange(URI.create(rest.rootUri + path), HttpMethod.GET, HttpEntity<String>(h), String::class.java)
    }

    private val path = "/api/v1/test-probe/etag"

    @Test
    fun `app-launch (non-functional) - rate limit - request over the limit gets 429 with contract headers and body`() {
        get(path, "203.0.113.1").statusCode.value() shouldBe 200
        get(path, "203.0.113.1").statusCode.value() shouldBe 200

        val response = get(path, "203.0.113.1")

        response.statusCode.value() shouldBe 429
        val retryAfter = response.headers.getFirst("Retry-After")!!.toLong()
        (retryAfter in 1..60) shouldBe true
        response.headers.getFirst("X-Content-Type-Options") shouldBe "nosniff"
        response.headers.contentType shouldBe MediaType.APPLICATION_PROBLEM_JSON
        val body = mapper.readTree(response.body)
        body["code"].asText() shouldBe "rate_limited"
        body["type"].asText() shouldBe "urn:roomplannerar:problem:rate_limited"
        body["status"].asInt() shouldBe 429
        body.has("properties") shouldBe false
    }

    @Test
    fun `app-launch (non-functional) - rate limit - requests outside api v1 are not counted`() {
        repeat(5) { get("/actuator/health", "203.0.113.2").statusCode.value() shouldBe 200 }
        get(path, "203.0.113.2").statusCode.value() shouldBe 200
    }

    @Test
    fun `app-launch (non-functional) - rate limit - an encoded path or path parameters do not bypass the limit`() {
        get(path, "203.0.113.3")
        get("/%61pi/v1/test-probe/etag", "203.0.113.3").statusCode.value() shouldBe 200

        get("/api/v1;x=1/test-probe/etag", "203.0.113.3").statusCode.value() shouldBe 429
    }

    @Test
    fun `app-launch (non-functional) - rate limit - a forged address that is not an IP does not reach the resolver and uses the proxy`() {
        repeat(2) { get(path, "999.1.1.1") }

        get(path, "999.1.1.1").statusCode.value() shouldBe 429
    }
}
