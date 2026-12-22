package com.roomplannerar.backend.common

import com.roomplannerar.backend.common.error.ServiceUnavailableException
import com.roomplannerar.backend.common.http.IfNoneMatch
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RestController

const val PROBE_ETAG = "\"probe-etag\""

/** Тестові ендпоінти під `/api/v1/` для перевірки HTTP-шару (фільтри, Problem Details) до появи справжніх операцій. */
@TestConfiguration
@RestController
class HttpLayerProbes {
    @GetMapping("/api/v1/test-probe/etag", produces = ["application/json"])
    fun etag(
        @RequestHeader(HttpHeaders.IF_NONE_MATCH, required = false) ifNoneMatch: String?,
    ): ResponseEntity<String> {
        val builder = ResponseEntity.status(if (IfNoneMatch.matches(ifNoneMatch, PROBE_ETAG)) HttpStatus.NOT_MODIFIED else HttpStatus.OK)
        builder.header(HttpHeaders.ETAG, PROBE_ETAG).header(HttpHeaders.CACHE_CONTROL, "public, no-cache")
        return if (ifNoneMatch != null && IfNoneMatch.matches(ifNoneMatch, PROBE_ETAG)) builder.build() else builder.body("{}")
    }

    @GetMapping("/api/v1/test-probe/unavailable")
    fun unavailable(): Nothing = throw ServiceUnavailableException(retryAfterSeconds = 30)
}
