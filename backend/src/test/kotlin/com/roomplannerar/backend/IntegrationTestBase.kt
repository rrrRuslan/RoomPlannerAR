package com.roomplannerar.backend

import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Testcontainers

/** Основа інтеграційних тестів: справжній PostgreSQL 16 у Testcontainers (не H2). Один контейнер на весь прогін. */
@Testcontainers
// Контексти кешуються між класами: малий пул не вичерпує зʼєднання спільного PostgreSQL.
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["spring.datasource.hikari.maximum-pool-size=2"],
)
abstract class IntegrationTestBase {
    companion object {
        @ServiceConnection
        @JvmStatic
        val postgres: PostgreSQLContainer<*> = PostgreSQLContainer("postgres:16-alpine").also { it.start() }
    }
}
