package com.roomplannerar.backend.common.ratelimit

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * Налаштування ліміту частоти для `/api/v1/` (змінні середовища — в `application.yml` і `.env.example`).
 * Файли (`/api/v1/assets/`) мають власний ліміт [assetsMaxRequests], решта API — [maxRequests]; вікно, довірені
 * проксі й [maxTrackedClients] спільні. Лічильників два, кожен тримає до [maxTrackedClients] адрес.
 */
@ConfigurationProperties("api.rate-limit")
data class RateLimitProperties(
    val maxRequests: Int = DEFAULT_MAX_REQUESTS,
    val assetsMaxRequests: Int = DEFAULT_ASSETS_MAX_REQUESTS,
    val window: Duration = Duration.ofMinutes(1),
    val maxTrackedClients: Int = DEFAULT_MAX_CLIENTS,
    /** CIDR довірених проксі, чий `X-Forwarded-For` враховується; порожньо — заголовок ігнорується. */
    val trustedProxies: List<String> = emptyList(),
) {
    private companion object {
        const val DEFAULT_MAX_REQUESTS = 120
        const val DEFAULT_ASSETS_MAX_REQUESTS = 600
        const val DEFAULT_MAX_CLIENTS = 10_000
    }
}
