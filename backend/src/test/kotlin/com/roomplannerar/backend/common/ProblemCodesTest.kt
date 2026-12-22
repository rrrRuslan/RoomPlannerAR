package com.roomplannerar.backend.common

import com.roomplannerar.backend.common.error.ProblemCodes
import com.roomplannerar.backend.common.error.Problems
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus

class ProblemCodesTest {
    @Test
    fun `skeleton - Problem type is the URN from the contract`() {
        val body = Problems.detail(HttpStatus.TOO_MANY_REQUESTS, ProblemCodes.RATE_LIMITED, "Slow down.")

        body.type.toString() shouldBe "urn:roomplannerar:problem:rate_limited"
        body.title shouldBe "Too Many Requests"
        body.properties?.get("code") shouldBe "rate_limited"
    }
}
