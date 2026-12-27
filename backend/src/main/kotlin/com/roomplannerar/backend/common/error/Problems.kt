package com.roomplannerar.backend.common.error

import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import java.net.URI

/** Значення `code` зі схеми `Problem` у `contracts/openapi.yaml` (відомі значення) та код для 4xx поза контрактом. */
object ProblemCodes {
    const val NOT_FOUND = "not_found"
    const val RATE_LIMITED = "rate_limited"
    const val INTERNAL_ERROR = "internal_error"
    const val SERVICE_UNAVAILABLE = "service_unavailable"
    const val RANGE_NOT_SATISFIABLE = "range_not_satisfiable"
    const val METHOD_NOT_ALLOWED = "method_not_allowed"
    const val NOT_ACCEPTABLE = "not_acceptable"

    /** Контракт не описує 400 для публічних операцій; клієнт обробляє невідомий код за `status`. */
    const val BAD_REQUEST = "bad_request"
}

/** Побудова тіла Problem Details за контрактом: `type` — URN `urn:roomplannerar:problem:<code>`. */
object Problems {
    const val TYPE_PREFIX = "urn:roomplannerar:problem:"
    const val PROPERTY_CODE = "code"
    const val HEADER_NOSNIFF = "X-Content-Type-Options"
    const val NOSNIFF = "nosniff"

    fun detail(
        status: HttpStatusCode,
        code: String,
        detail: String,
    ): ProblemDetail {
        val body = ProblemDetail.forStatus(status)
        fill(body, status, code, detail)
        return body
    }

    fun fill(
        body: ProblemDetail,
        status: HttpStatusCode,
        code: String,
        detail: String,
    ) {
        body.type = URI.create(TYPE_PREFIX + code)
        body.title = HttpStatus.resolve(status.value())?.reasonPhrase ?: body.title
        body.detail = detail
        body.setProperty(PROPERTY_CODE, code)
    }
}
