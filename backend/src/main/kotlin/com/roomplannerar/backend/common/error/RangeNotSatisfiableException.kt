package com.roomplannerar.backend.common.error

import org.springframework.http.HttpStatus

/** 416 `range_not_satisfiable` з `Content-Range: bytes *\/<size>` (контракт: `RangeNotSatisfiable`). */
class RangeNotSatisfiableException(
    val sizeBytes: Long,
) : ApiException(
        HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE,
        ProblemCodes.RANGE_NOT_SATISFIABLE,
        "The requested range is not satisfiable.",
    )
