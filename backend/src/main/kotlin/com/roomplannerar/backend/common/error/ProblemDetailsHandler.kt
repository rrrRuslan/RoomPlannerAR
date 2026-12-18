package com.roomplannerar.backend.common.error

import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

/**
 * Єдиний формат помилок: Problem Details (RFC 9457) з полями `type`, `title`, `status`, `detail`, `code`
 * (docs/PROJECT.md, розділ 8). Відповідь має Content-Type `application/problem+json`.
 *
 * Коди нижче тимчасові, доки `contracts/openapi.yaml` (KAN-50) не задокументує перелік кодів помилок.
 */
@RestControllerAdvice
class ProblemDetailsHandler : ResponseEntityExceptionHandler() {
    @ExceptionHandler(ApiException::class)
    fun handleApi(ex: ApiException): ResponseEntity<Any> = problem(ex.status, ex.code, ex.detail)

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(ex: Exception): ResponseEntity<Any> {
        // Лише клас винятку, без повідомлення: воно може містити персональні дані.
        log.error("Unhandled exception: {}", ex.javaClass.name, ex)
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, CODE_INTERNAL_ERROR, "Internal server error.")
    }

    override fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any> {
        // Імена полів безпечні, значення в відповідь не потрапляють.
        val fields =
            ex.bindingResult.fieldErrors
                .map { it.field }
                .distinct()
        val body = problemDetail(HttpStatus.BAD_REQUEST, CODE_VALIDATION_FAILED, "Request validation failed.")
        body.setProperty("fields", fields)
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body)
    }

    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val detail = body as? ProblemDetail ?: ProblemDetail.forStatus(statusCode)
        detail.setProperty(PROPERTY_CODE, defaultCode(statusCode))
        return super.handleExceptionInternal(ex, detail, headers, statusCode, request)
    }

    private fun problem(
        status: HttpStatus,
        code: String,
        detail: String,
    ): ResponseEntity<Any> = ResponseEntity.status(status).body(problemDetail(status, code, detail))

    private fun problemDetail(
        status: HttpStatus,
        code: String,
        detail: String,
    ): ProblemDetail =
        ProblemDetail.forStatusAndDetail(status, detail).apply {
            title = status.reasonPhrase
            setProperty(PROPERTY_CODE, code)
        }

    private fun defaultCode(status: HttpStatusCode): String =
        when (status.value()) {
            HttpStatus.BAD_REQUEST.value() -> CODE_VALIDATION_FAILED
            HttpStatus.NOT_FOUND.value() -> CODE_NOT_FOUND
            HttpStatus.METHOD_NOT_ALLOWED.value() -> CODE_METHOD_NOT_ALLOWED
            HttpStatus.NOT_ACCEPTABLE.value(), HttpStatus.UNSUPPORTED_MEDIA_TYPE.value() -> CODE_UNSUPPORTED
            else -> if (status.is5xxServerError) CODE_INTERNAL_ERROR else CODE_BAD_REQUEST
        }

    companion object {
        const val PROPERTY_CODE = "code"
        const val CODE_VALIDATION_FAILED = "validation_failed"
        const val CODE_NOT_FOUND = "not_found"
        const val CODE_METHOD_NOT_ALLOWED = "method_not_allowed"
        const val CODE_UNSUPPORTED = "unsupported_media"
        const val CODE_BAD_REQUEST = "bad_request"
        const val CODE_INTERNAL_ERROR = "internal_error"
        private val log = LoggerFactory.getLogger(ProblemDetailsHandler::class.java)
    }
}
