package com.roomplannerar.backend.common

import com.roomplannerar.backend.IntegrationTestBase
import com.roomplannerar.backend.common.error.ApiException
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import jakarta.validation.Valid
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.context.annotation.Import
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@ExtendWith(OutputCaptureExtension::class)
@Import(ProblemDetailsIT.ProbeController::class, ProblemDetailsIT.ValidatedProbeController::class)
class ProblemDetailsIT : IntegrationTestBase() {
    @Autowired lateinit var rest: TestRestTemplate

    private fun json() = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }

    private fun assertProblem(
        response: org.springframework.http.ResponseEntity<Map<*, *>>,
        status: Int,
        code: String,
    ) {
        response.statusCode.value() shouldBe status
        response.headers.contentType shouldBe MediaType.APPLICATION_PROBLEM_JSON
        response.body?.get("code") shouldBe code
        response.body?.get("status") shouldBe status
        response.body?.get("type") shouldBe "urn:roomplannerar:problem:$code"
        response.headers.getFirst("X-Content-Type-Options") shouldBe "nosniff"
    }

    @Test
    fun `skeleton - Domain error is returned as Problem Details with code`() {
        val response = rest.getForEntity("/test-probe/domain-error", Map::class.java)

        assertProblem(response, 409, "probe_conflict")
        response.body?.get("title") shouldBe "Conflict"
        response.body?.get("detail") shouldBe "Probe conflict."
    }

    @Test
    fun `skeleton - Invalid request body yields bad_request without echoing values`() {
        val response =
            rest.postForEntity("/test-probe/validate", HttpEntity(mapOf("name" to ""), json()), Map::class.java)

        assertProblem(response, 400, "bad_request")
        response.body?.containsKey("fields") shouldBe false
    }

    @Test
    fun `skeleton - Constraint violation on a validated parameter yields 400 not 500`() {
        val response = rest.getForEntity("/test-probe/validated-limit?limit=0", Map::class.java)

        assertProblem(response, 400, "bad_request")
    }

    @Test
    fun `skeleton - Method validation failure on a parameter yields bad_request`() {
        val response = rest.getForEntity("/test-probe/method-limit?limit=0", Map::class.java)

        assertProblem(response, 400, "bad_request")
    }

    @Test
    fun `skeleton - Parameter type mismatch yields bad_request without echoing the value`() {
        val response = rest.getForEntity("/test-probe/typed?n=leaky-value-123", Map::class.java)

        assertProblem(response, 400, "bad_request")
        response.body.toString() shouldNotContain "leaky-value-123"
    }

    @Test
    fun `skeleton - Unknown route yields not_found Problem Details`() {
        assertProblem(rest.getForEntity("/api/v1/does-not-exist", Map::class.java), 404, "not_found")
    }

    @Test
    fun `skeleton - Unsupported method yields Problem Details`() {
        val response = rest.postForEntity("/test-probe/domain-error", HttpEntity("{}", json()), Map::class.java)

        assertProblem(response, 405, "method_not_allowed")
    }

    @Test
    fun `skeleton - Unsupported media type yields Problem Details`() {
        val headers = HttpHeaders().apply { contentType = MediaType.TEXT_PLAIN }
        val response = rest.postForEntity("/test-probe/validate", HttpEntity("x", headers), Map::class.java)

        assertProblem(response, 415, "bad_request")
    }

    @Test
    fun `skeleton - Unexpected failure yields internal_error without leaking the message`() {
        val response = rest.getForEntity("/test-probe/boom", Map::class.java)

        assertProblem(response, 500, "internal_error")
        response.body.toString() shouldNotContain "secret-user@example.com"
    }

    @Test
    fun `skeleton - Unexpected failure is logged without the exception message`(output: CapturedOutput) {
        rest.getForEntity("/test-probe/boom-logged", Map::class.java)

        output.all shouldContain "Unhandled exception"
        output.all shouldContain "IllegalStateException"
        output.all shouldNotContain "logged-secret@example.com"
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

        @GetMapping("/test-probe/boom-logged")
        fun boomLogged(): Nothing = error("failure for logged-secret@example.com")

        @GetMapping("/test-probe/typed")
        fun typed(
            @RequestParam n: Int,
        ): Int = n

        @GetMapping("/test-probe/method-limit")
        fun methodLimit(
            @RequestParam @Min(1) limit: Int,
        ): Int = limit
    }

    /** `@Validated` на класі вмикає AOP-валідацію, як на згенерованих інтерфейсах: кидає ConstraintViolationException. */
    @TestConfiguration
    @RestController
    @Validated
    class ValidatedProbeController {
        @GetMapping("/test-probe/validated-limit")
        fun limit(
            @RequestParam @Min(1) limit: Int,
        ): Int = limit
    }
}
