package com.roomplannerar.backend.common.error

import jakarta.validation.ConstraintViolationException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import java.net.URI

/**
 * Єдиний формат помилок: Problem Details (RFC 9457) з полями `type`, `title`, `status`, `detail`, `code`
 * (схема `Problem` у `contracts/openapi.yaml`, PR #48). Відповідь має Content-Type `application/problem+json`.
 *
 * Серед кодів схеми `Problem` у контракті є `not_found` та `internal_error`. Решта тимчасова:
 * TODO(KAN-50): `bad_request` для невалідного запиту (у контракті немає відповіді 400), для 405/406/415
 * та інших 4xx, а також формат `type` (`/problems/<code>` взято зі схеми) — узгодити з architect і
 * замінити, коли з'являться відповідні ендпоінти.
 * TODO(security): після додавання Spring Security `AccessDeniedException` і `AuthenticationException`
 * мають оброблятися окремо (401/403), інакше широкий `Exception`-обробник віддасть 500.
 *
 * `detail` завжди нейтральний: тексти винятків Spring містять імена параметрів і введені значення.
 */
@RestControllerAdvice
class ProblemDetailsHandler : ResponseEntityExceptionHandler() {
    @ExceptionHandler(ApiException::class)
    fun handleApi(ex: ApiException): ResponseEntity<Any> = problem(ex.status, ex.code, ex.detail)

    /** Порушення валідації параметрів (`@Validated` на згенерованих інтерфейсах) — це 400, а не 500. */
    @ExceptionHandler(ConstraintViolationException::class)
    fun handleConstraintViolation(ex: ConstraintViolationException): ResponseEntity<Any> {
        log.info("Request validation failed: {}", ex.javaClass.name)
        return problem(HttpStatus.BAD_REQUEST, CODE_BAD_REQUEST, DETAIL_VALIDATION)
    }

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(ex: Exception): ResponseEntity<Any> {
        log.error("Unhandled exception: {}", describeWithoutMessages(ex))
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, CODE_INTERNAL_ERROR, DETAIL_INTERNAL)
    }

    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val detail = body as? ProblemDetail ?: ProblemDetail.forStatus(statusCode)
        fill(detail, statusCode, defaultCode(statusCode), neutralDetail(statusCode))
        return super.handleExceptionInternal(ex, detail, headers, statusCode, request)
    }

    private fun problem(
        status: HttpStatus,
        code: String,
        detail: String,
    ): ResponseEntity<Any> {
        val body = ProblemDetail.forStatus(status)
        fill(body, status, code, detail)
        return ResponseEntity.status(status).body(body)
    }

    private fun fill(
        body: ProblemDetail,
        status: HttpStatusCode,
        code: String,
        detail: String,
    ) {
        body.type = URI.create("/problems/$code")
        body.title = HttpStatus.resolve(status.value())?.reasonPhrase ?: body.title
        body.detail = detail
        body.setProperty(PROPERTY_CODE, code)
    }

    private fun defaultCode(status: HttpStatusCode): String =
        when {
            status.value() == HttpStatus.NOT_FOUND.value() -> CODE_NOT_FOUND
            status.is5xxServerError -> CODE_INTERNAL_ERROR
            else -> CODE_BAD_REQUEST
        }

    private fun neutralDetail(status: HttpStatusCode): String =
        when {
            status.value() == HttpStatus.NOT_FOUND.value() -> DETAIL_NOT_FOUND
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
        const val PROPERTY_CODE = "code"
        const val CODE_BAD_REQUEST = "bad_request"
        const val CODE_NOT_FOUND = "not_found"
        const val CODE_INTERNAL_ERROR = "internal_error"
        const val DETAIL_VALIDATION = "Request validation failed."
        const val DETAIL_INTERNAL = "Internal server error."
        const val DETAIL_NOT_FOUND = "Resource not found."
        const val DETAIL_BAD_REQUEST = "Bad request."
        private const val MAX_CAUSES = 5
        private const val MAX_FRAMES = 15
        private val log = LoggerFactory.getLogger(ProblemDetailsHandler::class.java)
    }
}
