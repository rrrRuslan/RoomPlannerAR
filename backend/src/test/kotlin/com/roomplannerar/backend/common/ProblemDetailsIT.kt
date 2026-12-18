package com.roomplannerar.backend.common

import com.roomplannerar.backend.IntegrationTestBase
import com.roomplannerar.backend.common.error.ApiException
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.context.annotation.Import
import org.springframework.http.HttpEntity
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

@Import(ProblemDetailsIT.ProbeController::class)
class ProblemDetailsIT : IntegrationTestBase() {
    @Autowired lateinit var rest: TestRestTemplate

    @Test
    fun `errors - Domain error is returned as Problem Details with code`() {
        val response = rest.getForEntity("/test-probe/domain-error", Map::class.java)

        response.statusCode.value() shouldBe 409
        response.headers.contentType shouldBe MediaType.APPLICATION_PROBLEM_JSON
        response.body?.get("code") shouldBe "probe_conflict"
        response.body?.get("status") shouldBe 409
        response.body?.get("title") shouldBe "Conflict"
        response.body?.get("detail") shouldBe "Probe conflict."
    }

    @Test
    fun `errors - Invalid request body yields validation_failed listing only field names`() {
        val request =
            HttpEntity(
                mapOf("name" to ""),
                org.springframework.http.HttpHeaders().apply {
                    contentType =
                        MediaType.APPLICATION_JSON
                },
            )

        val response = rest.postForEntity("/test-probe/validate", request, Map::class.java)

        response.statusCode.value() shouldBe 400
        response.body?.get("code") shouldBe "validation_failed"
        response.body?.get("fields") shouldBe listOf("name")
    }

    @Test
    fun `errors - Unknown route yields not_found Problem Details`() {
        val response = rest.getForEntity("/api/v1/does-not-exist", Map::class.java)

        response.statusCode shouldBe HttpStatus.NOT_FOUND
        response.headers.contentType shouldBe MediaType.APPLICATION_PROBLEM_JSON
        response.body?.get("code") shouldBe "not_found"
    }

    @Test
    fun `errors - Unexpected failure yields internal_error without leaking the message`() {
        val response = rest.getForEntity("/test-probe/boom", String::class.java)

        response.statusCode.value() shouldBe 500
        response.body.orEmpty() shouldNotContain "secret-user@example.com"
        response.body.orEmpty().contains("\"code\":\"internal_error\"") shouldBe true
    }

    data class ProbeBody(
        @field:NotBlank val name: String?,
    )

    @TestConfiguration
    @RestController
    class ProbeController {
        @GetMapping("/test-probe/domain-error")
        fun domainError(): Nothing = throw ApiException(HttpStatus.CONFLICT, "probe_conflict", "Probe conflict.")

        @PostMapping("/test-probe/validate")
        fun validate(
            @Valid @RequestBody body: ProbeBody,
        ): String = body.name.orEmpty()

        @GetMapping("/test-probe/boom")
        fun boom(): Nothing = error("failure for secret-user@example.com")
    }
}
