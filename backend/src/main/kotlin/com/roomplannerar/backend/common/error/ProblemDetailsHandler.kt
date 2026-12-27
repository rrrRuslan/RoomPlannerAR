package com.roomplannerar.backend.common.error

import jakarta.validation.ConstraintViolationException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

/**
 * Єдиний формат помилок: Problem Details (RFC 9457) з полями `type` (URN), `title`, `status`, `detail`, `code`
 * (схема `Problem` у `contracts/openapi.yaml`). Відповідь має Content-Type `application/problem+json`
 * і `X-Content-Type-Options: nosniff`, як вимагають відповіді помилок контракту.
 *
 * Коди з контракту: `not_found`, `range_not_satisfiable`, `internal_error`, `service_unavailable`,
 * `method_not_allowed`, `not_acceptable` (`rate_limited` віддає фільтр ліміту частоти). Для інших 4xx
 * (400, 415: у публічних операціях v1 їх не буває, контракт їх не описує) лишається `bad_request`;
 * клієнт обробляє невідомий код за `status`.
 * TODO(security): після додавання Spring Security `AccessDeniedException` і `AuthenticationException`
 * мають оброблятися окремо (401/403), інакше широкий `Exception`-обробник віддасть 500.
 *
 * `detail` завжди нейтральний: тексти винятків Spring містять імена параметрів і введені значення.
 */
@RestControllerAdvice
class ProblemDetailsHandler : ResponseEntityExceptionHandler() {
    @ExceptionHandler(ApiException::class)
    fun handleApi(ex: ApiException): ResponseEntity<Any> {
        val headers = HttpHeaders()
        if (ex is ServiceUnavailableException) headers.set(HttpHeaders.RETRY_AFTER, ex.retryAfterSeconds.toString())
        if (ex is RangeNotSatisfiableException) headers.set(HttpHeaders.CONTENT_RANGE, "bytes */${ex.sizeBytes}")
        return problem(ex.status, ex.code, ex.detail, headers)
    }

    /** Порушення валідації параметрів (`@Validated` на згенерованих інтерфейсах) — це 400, а не 500. */
    @ExceptionHandler(ConstraintViolationException::class)
    fun handleConstraintViolation(ex: ConstraintViolationException): ResponseEntity<Any> {
        log.info("Request validation failed: {}", ex.javaClass.name)
        return problem(HttpStatus.BAD_REQUEST, ProblemCodes.BAD_REQUEST, DETAIL_VALIDATION)
    }

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(ex: Exception): ResponseEntity<Any> {
        log.error("Unhandled exception: {}", describeWithoutMessages(ex))
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, ProblemCodes.INTERNAL_ERROR, DETAIL_INTERNAL)
    }

    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val detail = body as? ProblemDetail ?: ProblemDetail.forStatus(statusCode)
        Problems.fill(detail, statusCode, defaultCode(statusCode), neutralDetail(statusCode))
        return super.handleExceptionInternal(ex, detail, withProblemHeaders(headers), statusCode, request)
    }

    private fun problem(
        status: HttpStatus,
        code: String,
        detail: String,
        headers: HttpHeaders = HttpHeaders(),
    ): ResponseEntity<Any> =
        ResponseEntity
            .status(status)
            .headers(withProblemHeaders(headers))
            .body(Problems.detail(status, code, detail))

    /** `Content-Type` задається явно: при `Accept`, який клієнт не може обробити (406), тіло теж має бути problem+json. */
    private fun withProblemHeaders(source: HttpHeaders): HttpHeaders {
        val headers = HttpHeaders()
        headers.putAll(source)
        headers.contentType = MediaType.APPLICATION_PROBLEM_JSON
        headers.set(Problems.HEADER_NOSNIFF, Problems.NOSNIFF)
        return headers
    }

    private fun defaultCode(status: HttpStatusCode): String =
        when {
            status.value() == HttpStatus.NOT_FOUND.value() -> ProblemCodes.NOT_FOUND
            status.value() == HttpStatus.METHOD_NOT_ALLOWED.value() -> ProblemCodes.METHOD_NOT_ALLOWED
            status.value() == HttpStatus.NOT_ACCEPTABLE.value() -> ProblemCodes.NOT_ACCEPTABLE
            status.is5xxServerError -> ProblemCodes.INTERNAL_ERROR
            else -> ProblemCodes.BAD_REQUEST
        }

    private fun neutralDetail(status: HttpStatusCode): String =
        when {
            status.value() == HttpStatus.NOT_FOUND.value() -> DETAIL_NOT_FOUND
            status.value() == HttpStatus.METHOD_NOT_ALLOWED.value() -> DETAIL_METHOD_NOT_ALLOWED
            status.value() == HttpStatus.NOT_ACCEPTABLE.value() -> DETAIL_NOT_ACCEPTABLE
            status.is5xxServerError -> DETAIL_INTERNAL
            else -> DETAIL_BAD_REQUEST
        }

    /**
     * Опис винятку для логу без текстів повідомлень: вони можуть містити персональні дані
     * (значення з БД, введені користувачем). Лише класи ланцюжка причин і перші кадри стека.
     */
    private fun describeWithoutMessages(ex: Throwable): String {
        val chain = generateSequence(ex) { it.cause }.take(MAX_CAUSES).joinToString(" <- ") { it.javaClass.name }
        val frames = ex.stackTrace.take(MAX_FRAMES).joinToString(" | ") { "${it.className}.${it.methodName}:${it.lineNumber}" }
        return "$chain at [$frames]"
    }

    companion object {
        const val DETAIL_VALIDATION = "Request validation failed."
        const val DETAIL_INTERNAL = "Internal server error."
        const val DETAIL_NOT_FOUND = "Resource not found."
        const val DETAIL_BAD_REQUEST = "Bad request."
        const val DETAIL_METHOD_NOT_ALLOWED = "The HTTP method is not supported for this resource."
        const val DETAIL_NOT_ACCEPTABLE = "The requested media type is not supported."
        private const val MAX_CAUSES = 5
        private const val MAX_FRAMES = 15
        private val log = LoggerFactory.getLogger(ProblemDetailsHandler::class.java)
    }
}
