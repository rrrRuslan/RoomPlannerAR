package com.roomplannerar.backend.feature.launch

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

@InvalidClientConfig
class LaunchInvalidConfigIT : LaunchApiTestBase() {
    @Test
    fun `app-launch - Launch data parts are validated independently - invalid client config is not published`() {
        val response = get("/api/v1/client-config")

        response.statusCode.value() shouldBe 503
        json(response)["code"].asText() shouldBe "service_unavailable"
        response.headers.getFirst("Retry-After") shouldBe "45"
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - invalid client config does not break the other parts`() {
        listOf("/api/v1/catalog/menu", "/api/v1/catalog/tags", "/api/v1/catalog/models", "/api/v1/guide").forEach { path ->
            get(path).statusCode.value() shouldBe 200
        }
        json(get("/api/v1/catalog/models"))["models"] shouldHaveSize 6
    }

    @Test
    fun `app-launch (non-functional) - error format - 503 response conforms to openapi yaml`() {
        val response = get("/api/v1/client-config")

        assertContract("/api/v1/client-config", response)
    }
}
