package com.roomplannerar.backend.common.error

import org.springframework.http.HttpStatus

/**
 * Доменна помилка, яку [ProblemDetailsHandler] перетворює на Problem Details (RFC 9457).
 *
 * [code] — стабільний машинозчитуваний код (поле `code` у відповіді); значення мають збігатися
 * з тими, що задокументовані в `contracts/openapi.yaml`. [detail] не повинен містити персональних даних.
 */
open class ApiException(
    val status: HttpStatus,
    val code: String,
    val detail: String,
    cause: Throwable? = null,
) : RuntimeException(detail, cause)
