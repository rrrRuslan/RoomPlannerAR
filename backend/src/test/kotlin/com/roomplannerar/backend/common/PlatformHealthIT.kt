package com.roomplannerar.backend.common

import com.roomplannerar.backend.IntegrationTestBase
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.jdbc.core.JdbcTemplate

class PlatformHealthIT : IntegrationTestBase() {
    @Autowired lateinit var rest: TestRestTemplate

    @Autowired lateinit var jdbc: JdbcTemplate

    @Test
    fun `platform - Application context starts against PostgreSQL`() {
        jdbc.queryForObject("SELECT 1", Int::class.java) shouldBe 1
    }

    @Test
    fun `platform - Flyway applies the baseline migration on startup`() {
        val applied =
            jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success",
                Int::class.java,
            )
        applied shouldBe 1
    }

    @Test
    fun `platform - Health endpoint reports UP without exposing details`() {
        val response = rest.getForEntity("/actuator/health", Map::class.java)

        response.statusCode.value() shouldBe 200
        response.body shouldBe mapOf("status" to "UP", "groups" to listOf("liveness", "readiness"))
    }
}
