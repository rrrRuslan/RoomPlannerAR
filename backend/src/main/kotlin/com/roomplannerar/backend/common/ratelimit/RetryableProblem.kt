package com.roomplannerar.backend.common.ratelimit

import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.common.error.Problems
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType

internal const val API_PREFIX = "/api/v1/"
internal const val ASSETS_PREFIX = "/api/v1/assets/"
internal const val FORWARDED_FOR = "X-Forwarded-For"

/** Problem Details з `Retry-After` з фільтра, куди `@RestControllerAdvice` не дістає. */
internal fun HttpServletResponse.writeRetryableProblem(
    objectMapper: ObjectMapper,
    status: HttpStatus,
    code: String,
    detail: String,
    retryAfterSeconds: Long,
) {
    this.status = status.value()
    setHeader(HttpHeaders.RETRY_AFTER, retryAfterSeconds.toString())
    setHeader(Problems.HEADER_NOSNIFF, Problems.NOSNIFF)
    contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
    outputStream.write(objectMapper.writeValueAsBytes(Problems.detail(status, code, detail)))
}
