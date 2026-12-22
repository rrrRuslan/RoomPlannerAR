package com.roomplannerar.backend.contract

import com.roomplannerar.backend.feature.launch.LaunchApiTestBase
import com.roomplannerar.backend.feature.launch.PATHS
import com.roomplannerar.backend.feature.launch.SeededLaunchData
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod

/**
 * Контрактні тести: кожна відповідь API перевіряється на відповідність `contracts/openapi.yaml`
 * (статус, заголовки, Content-Type, схема тіла). 429, 500 і 503 — у `LaunchRateLimitIT`, `LaunchInternalErrorIT`
 * і `LaunchInvalidConfigIT` (потрібні власні налаштування); порожній каталог — у `LaunchEmptyCatalogIT`.
 */
@SeededLaunchData
class ApiContractTest : LaunchApiTestBase() {
    @Test
    fun `app-launch - Launch data cache - 200 responses of all launch operations conform to openapi yaml`() {
        PATHS.values.forEach { path ->
            val response = get(path)

            response.statusCode.value() shouldBe 200
            assertContract(path, response)
        }
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - 304 responses conform to openapi yaml`() {
        PATHS.values.forEach { path ->
            val response = get(path, "If-None-Match" to get(path).headers.getFirst("ETag")!!)

            response.statusCode.value() shouldBe 304
            assertContract(path, response)
        }
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - HEAD responses conform to openapi yaml`() {
        PATHS.values.forEach { path ->
            val head = exchange(HttpMethod.HEAD, path)

            head.statusCode.value() shouldBe 200
            // HEAD без тіла: заголовки беремо з HEAD, схему тіла перевіряє GET того ж ресурсу.
            contract.assertResponse(path, "get", 200, head.headers, get(path).body)
        }
    }

    @Test
    fun `app-launch (non-functional) - error format - 405 and 406 bodies conform to the Problem schema`() {
        PATHS.values.forEach { path ->
            val notAllowed = exchange(HttpMethod.DELETE, path)
            val notAcceptable = get(path, "Accept" to "application/xml")

            contract.assertProblem(405, notAllowed.headers, notAllowed.body)
            contract.assertProblem(406, notAcceptable.headers, notAcceptable.body)
        }
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - contract examples that must be publishable satisfy their schemas`() {
        val examples = java.io.File("../contracts/examples")
        listOf(
            "catalog-menu" to "CatalogMenu",
            "catalog-tags" to "CatalogTags",
            "catalog-models" to "CatalogModels",
            "catalog-models-empty" to "CatalogModels",
            "client-config-versions-per-client" to "ClientConfig",
            "client-config-soft-update" to "ClientConfig",
            "client-config-minimum-above-recommended" to "ClientConfig",
            "problem-internal-error" to "Problem",
            "problem-not-found" to "Problem",
            "problem-range-not-satisfiable" to "Problem",
            "problem-rate-limited" to "Problem",
            "problem-service-unavailable" to "Problem",
        ).forEach { (file, schema) ->
            contract.assertValid(schema, objectMapper.readTree(examples.resolve("$file.json"))["value"])
        }
    }
}
