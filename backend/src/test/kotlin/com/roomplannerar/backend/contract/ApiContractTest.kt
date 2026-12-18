package com.roomplannerar.backend.contract

import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.Test

/**
 * Заготовка контрактних тестів: кожна відповідь API перевіряється на відповідність `contracts/openapi.yaml`
 * (docs/PROJECT.md, розділ 9).
 *
 * TODO(KAN-50): після появи контракту підключити валідатор (напр. swagger-request-validator-mockmvc),
 * додати перевірку відповідей кожного ендпоінта (успіх і задокументовані помилки), зокрема формат Problem Details.
 */
@Disabled("TODO KAN-50: немає contracts/openapi.yaml")
class ApiContractTest {
    @Test
    fun `skeleton - Every response conforms to openapi yaml`() {
        // Реалізується разом з першими ендпоінтами.
    }
}
