package com.roomplannerar.backend.feature.launch.data

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * Налаштування стартових даних (`launch.*`, змінні середовища — в `application.yml` і `.env.example`).
 * Порожнє значення означає «не задано»: запис клієнта чи поле не потрапляє в `ClientConfig`.
 */
@ConfigurationProperties("launch")
data class LaunchProperties(
    /** Публічний HTTPS-хост API: URL файлів у документах мають вказувати на нього (правила імпорту `HttpsUrl`). */
    val publicBaseUrl: String = "",
    /** Видавати dev-набір каталогу й гайду з ресурсів замість порожніх (валідних) документів. Лише для dev і тестів. */
    val seedEnabled: Boolean = false,
    /** Каталог готових файлів (`ASSETS_DIR`, лише читання). Порожньо — каталог з репозиторію не публікується. */
    val assetsDir: String = "",
    /** Де лежать `catalog-*.json` і `assets.json`; тести підміняють на тимчасовий каталог. */
    val catalogLocation: String = "classpath:catalog",
    /** Як часто перечитувати джерело й публікувати змінені документи. */
    val refreshInterval: Duration = Duration.ofMinutes(1),
    /** `Retry-After` у 503, коли документ не опубліковано. */
    val unavailableRetryAfter: Duration = Duration.ofSeconds(DEFAULT_RETRY_AFTER_SECONDS),
    val clients: Clients = Clients(),
) {
    data class Clients(
        val androidNative: Policy = Policy(),
        val flutterIos: Policy = Policy(),
        val flutterAndroid: Policy = Policy(),
    )

    data class Policy(
        val minVersion: String = "",
        val recommendedVersion: String = "",
        val storeUrl: String = "",
    )

    private companion object {
        const val DEFAULT_RETRY_AFTER_SECONDS = 60L
    }
}
