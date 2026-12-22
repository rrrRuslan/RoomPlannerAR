package com.roomplannerar.backend.common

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

/** Умовні запити, 503 і 406 на тестових ендпоінтах (ліміт частоти вимкнено великим значенням). */
@Import(HttpLayerProbes::class)
@TestPropertySource(properties = ["api.rate-limit.max-requests=100000"])
class HttpLayerIT : IntegrationTestBase() {
    @Autowired lateinit var rest: TestRestTemplate

    private fun get(
        path: String,
        vararg headers: Pair<String, String>,
    ): ResponseEntity<String> {
        val h = HttpHeaders()
        headers.forEach { (name, value) -> h.add(name, value) }
        return rest.exchange(URI.create(rest.rootUri + path), HttpMethod.GET, HttpEntity<String>(h), String::class.java)
    }

    private val path = "/api/v1/test-probe/etag"

    @Test
    fun `app-launch (non-functional) - conditional requests - valid If-None-Match gives 304 with ETag and Cache-Control`() {
        val response = get(path, "If-None-Match" to PROBE_ETAG)

        response.statusCode.value() shouldBe 304
        response.body shouldBe null
        response.headers.getFirst("ETag") shouldBe PROBE_ETAG
        response.headers.getFirst("Cache-Control") shouldBe "public, no-cache"
        get(path, "If-None-Match" to "W/$PROBE_ETAG").statusCode.value() shouldBe 304
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - junk or overlong If-None-Match gives 200`() {
        get(path, "If-None-Match" to "junk $PROBE_ETAG").statusCode.value() shouldBe 200
        get(path, "If-None-Match" to PROBE_ETAG.trim('"')).statusCode.value() shouldBe 200
        val overlong = (1..40).joinToString(", ") { "\"filler$it\"" } + ", $PROBE_ETAG"
        (overlong.length > 256) shouldBe true
        get(path, "If-None-Match" to overlong).statusCode.value() shouldBe 200
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - several If-None-Match header lines are combined`() {
        get(path, "If-None-Match" to "\"other\"", "If-None-Match" to PROBE_ETAG).statusCode.value() shouldBe 304
        get(path, "If-None-Match" to "\"other\"", "If-None-Match" to "junk").statusCode.value() shouldBe 200
    }

    @Test
    fun `app-launch (non-functional) - error format - 503 carries Retry-After and problem json`() {
        val response = get("/api/v1/test-probe/unavailable")

        response.statusCode.value() shouldBe 503
        response.headers.getFirst("Retry-After") shouldBe "30"
        response.headers.getFirst("X-Content-Type-Options") shouldBe "nosniff"
        response.headers.contentType shouldBe MediaType.APPLICATION_PROBLEM_JSON
        response.body!!.contains("\"code\":\"service_unavailable\"") shouldBe true
    }

    @Test
    fun `app-launch (non-functional) - error format - unsupported Accept gives 406 problem json`() {
        val response = get(path, "Accept" to "text/csv")

        response.statusCode.value() shouldBe 406
        response.headers.contentType shouldBe MediaType.APPLICATION_PROBLEM_JSON
        response.headers.getFirst("X-Content-Type-Options") shouldBe "nosniff"
        response.body!!.contains("\"code\":\"not_acceptable\"") shouldBe true
    }
}
