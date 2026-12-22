package com.roomplannerar.backend.common.error

import org.springframework.http.HttpStatus

/** 503 `service_unavailable` з `Retry-After` (контракт: відповідь `ServiceUnavailable`). */
class ServiceUnavailableException(
    val retryAfterSeconds: Long,
    detail: String = "The service is temporarily unavailable. Retry after $retryAfterSeconds seconds.",
) : ApiException(HttpStatus.SERVICE_UNAVAILABLE, ProblemCodes.SERVICE_UNAVAILABLE, detail)
