package com.roomplannerar.backend.feature.launch

import com.roomplannerar.backend.feature.launch.domain.LaunchDataService
import com.roomplannerar.backend.feature.launch.domain.LaunchDocumentKind
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean

@SeededLaunchData
class LaunchInternalErrorIT : LaunchApiTestBase() {
    @MockitoSpyBean lateinit var service: LaunchDataService

    @Test
    fun `app-launch (non-functional) - error format - unexpected failure gives 500 Problem Details conforming to openapi yaml`() {
        doThrow(IllegalStateException("db password hunter2")).`when`(service).lookup(LaunchDocumentKind.GUIDE, null)

        val response = get("/api/v1/guide")

        response.statusCode.value() shouldBe 500
        json(response)["code"].asText() shouldBe "internal_error"
        response.body.orEmpty() shouldNotContain "hunter2"
        assertContract("/api/v1/guide", response)
    }
}
