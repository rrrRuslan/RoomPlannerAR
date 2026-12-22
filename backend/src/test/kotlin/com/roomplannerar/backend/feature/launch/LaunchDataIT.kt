package com.roomplannerar.backend.feature.launch

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod

@SeededLaunchData
class LaunchDataIT : LaunchApiTestBase() {
    private fun clients(path: String = "/api/v1/client-config") = json(get(path))["clients"]

    @Test
    fun `app-launch - Forced update blocks the app - versions are set per client`() {
        val clients = clients()

        clients["androidNative"]["minVersion"].asText() shouldBe "2.1.0"
        clients["flutterIos"]["minVersion"].asText() shouldBe "1.4.0"
        clients["flutterAndroid"]["minVersion"].asText() shouldBe "1.4.0"
    }

    @Test
    fun `app-launch - Update action opens the store page - links only for native Android and Flutter iOS`() {
        val clients = clients()

        clients["androidNative"]["storeUrl"].asText() shouldBe "https://play.google.com/store/apps/details?id=com.roomplannerar.native"
        clients["flutterIos"]["storeUrl"].asText() shouldBe "https://apps.apple.com/app/id6740000000"
        clients["flutterAndroid"].has("storeUrl") shouldBe false
    }

    @Test
    fun `app-launch - Soft update can be postponed - recommended version comes from the backend per client`() {
        val clients = clients()

        clients["androidNative"]["recommendedVersion"].asText() shouldBe "2.2.0"
        clients["flutterIos"]["recommendedVersion"].asText() shouldBe "1.5.0"
        clients["flutterAndroid"]["recommendedVersion"].asText() shouldBe "1.5.0"
    }

    @Test
    fun `app-launch - Launch data cache - every launch document is served with ETag and revalidation Cache-Control`() {
        PATHS.values.forEach { path ->
            val response = get(path)

            response.statusCode.value() shouldBe 200
            response.headers.getFirst("ETag") shouldMatch "\"[0-9a-f]{32}\""
            response.headers.getFirst("Cache-Control") shouldBe "public, no-cache"
        }
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - each document has its own ETag`() {
        val etags = PATHS.values.map { get(it).headers.getFirst("ETag") }

        etags.toSet() shouldHaveSize PATHS.size
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - seeded catalog and guide are published`() {
        json(get("/api/v1/catalog/models"))["models"] shouldHaveSize 6
        json(get("/api/v1/catalog/menu"))["rooms"] shouldHaveSize 3
        json(get("/api/v1/catalog/tags"))["tags"] shouldHaveSize 7
        json(get("/api/v1/guide"))["topics"] shouldHaveSize 4
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - file URLs point to the configured API host`() {
        val urls = json(get("/api/v1/catalog/models")).findValues("url").map { it.asText() }

        urls.isNotEmpty() shouldBe true
        urls.all { it.startsWith("$ASSET_BASE/api/v1/assets/") } shouldBe true
    }

    @Test
    fun `localization - Backend content language - catalog and guide are English and Accept-Language is ignored`() {
        listOf("/api/v1/catalog/menu", "/api/v1/catalog/tags", "/api/v1/catalog/models", "/api/v1/guide").forEach { path ->
            val plain = get(path)
            val ukrainian = get(path, "Accept-Language" to "uk-UA,uk;q=0.9")

            plain.headers.getFirst("Content-Language") shouldBe "en"
            ukrainian.headers.getFirst("Content-Language") shouldBe "en"
            ukrainian.body shouldBe plain.body
        }
        get("/api/v1/client-config").headers.getFirst("Content-Language") shouldBe null
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - matching ETag gives 304 without a body`() {
        PATHS.values.forEach { path ->
            val etag = get(path).headers.getFirst("ETag")!!

            val response = get(path, "If-None-Match" to etag)

            response.statusCode.value() shouldBe 304
            response.body shouldBe null
            response.headers.getFirst("ETag") shouldBe etag
            response.headers.getFirst("Cache-Control") shouldBe "public, no-cache"
        }
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - weak tag list and star match under RFC 9110`() {
        val path = "/api/v1/guide"
        val etag = get(path).headers.getFirst("ETag")!!

        get(path, "If-None-Match" to "W/$etag").statusCode.value() shouldBe 304
        get(path, "If-None-Match" to "\"other\", W/$etag , \"another\"").statusCode.value() shouldBe 304
        get(path, "If-None-Match" to "*").statusCode.value() shouldBe 304
        exchange(HttpMethod.GET, path, "If-None-Match" to "\"other\"", "If-None-Match" to etag).statusCode.value() shouldBe 304
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - another ETag gives the full document`() {
        val response = get("/api/v1/guide", "If-None-Match" to "\"0123456789abcdef0123456789abcdef\"")

        response.statusCode.value() shouldBe 200
        response.body shouldNotBe null
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - invalid or overlong If-None-Match is ignored`() {
        val path = "/api/v1/catalog/menu"
        val etag = get(path).headers.getFirst("ETag")!!
        val overlong = (1..40).joinToString(", ") { "\"filler$it\"" } + ", $etag"

        get(path, "If-None-Match" to "garbage $etag").statusCode.value() shouldBe 200
        get(path, "If-None-Match" to etag.trim('"')).statusCode.value() shouldBe 200
        (overlong.length > 256) shouldBe true
        get(path, "If-None-Match" to overlong).statusCode.value() shouldBe 200
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - HEAD behaves as GET without a body`() {
        val etag = get("/api/v1/catalog/tags").headers.getFirst("ETag")

        val head = exchange(HttpMethod.HEAD, "/api/v1/catalog/tags")
        val conditional = exchange(HttpMethod.HEAD, "/api/v1/catalog/tags", "If-None-Match" to etag!!)

        head.statusCode.value() shouldBe 200
        head.headers.getFirst("ETag") shouldBe etag
        head.body shouldBe null
        conditional.statusCode.value() shouldBe 304
    }

    @Test
    fun `app-launch (non-functional) - error format - unsupported method gives 405 Problem Details`() {
        PATHS.values.forEach { path ->
            val response = exchange(HttpMethod.POST, path)

            response.statusCode.value() shouldBe 405
            json(response)["code"].asText() shouldBe "method_not_allowed"
            json(response)["type"].asText() shouldBe "urn:roomplannerar:problem:method_not_allowed"
            response.headers.getFirst("Allow") shouldNotBe null
            contract.assertProblem(405, response.headers, response.body)
        }
    }

    @Test
    fun `app-launch (non-functional) - error format - unsupported Accept gives 406 Problem Details`() {
        PATHS.values.forEach { path ->
            val response = get(path, "Accept" to "text/xml")

            response.statusCode.value() shouldBe 406
            json(response)["code"].asText() shouldBe "not_acceptable"
            contract.assertProblem(406, response.headers, response.body)
        }
    }
}
