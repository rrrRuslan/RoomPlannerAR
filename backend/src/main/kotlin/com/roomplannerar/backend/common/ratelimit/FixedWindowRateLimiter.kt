package com.roomplannerar.backend.common.ratelimit

import java.time.Duration

/**
 * Лічильник «фіксоване вікно» за ключем (адресою клієнта) з обмеженою памʼяттю: не більше [maxKeys] ключів,
 * найдавніше використані витісняються (LRU). Прострочені вікна скидаються при наступному зверненні до ключа.
 *
 * Обмеження: витіснення LRU скидає лічильник витісненого ключа, тож власник великого пулу адрес (наприклад, IPv6 /48
 * дає 65 536 ключів /64) може витісняти власні ключі й обходити ліміт; це закриє розподілений лімітер (Redis, ADR-003).
 *
 * Не розподілений: кожен екземпляр бекенду рахує окремо (Redis додається окремим тікетом, ADR-003).
 */
class FixedWindowRateLimiter(
    private val maxRequests: Int,
    private val window: Duration,
    private val maxKeys: Int,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    init {
        require(maxRequests > 0) { "maxRequests must be positive" }
        require(!window.isZero && !window.isNegative) { "window must be positive" }
        require(maxKeys > 0) { "maxKeys must be positive" }
    }

    /** Результат: [allowed] або через скільки секунд (щонайменше 1) вікно закінчиться. */
    data class Decision(
        val allowed: Boolean,
        val retryAfterSeconds: Long,
        /** Перша відмова ключа в поточному вікні: привід для одного запису в журналі на вікно. */
        val firstRejection: Boolean = false,
    )

    private class Counter(
        val windowEnd: Long,
        var count: Int,
        var rejected: Boolean = false,
    )

    private val windowMillis = window.toMillis()

    private val counters =
        object : LinkedHashMap<String, Counter>(INITIAL_CAPACITY, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Counter>): Boolean = size > maxKeys
        }

    @Synchronized
    fun tryAcquire(key: String): Decision {
        val now = nowMillis()
        val current = counters[key]?.takeIf { it.windowEnd > now } ?: Counter(now + windowMillis, 0).also { counters[key] = it }
        if (current.count >= maxRequests) {
            val first = !current.rejected
            current.rejected = true
            return Decision(allowed = false, retryAfterSeconds = secondsUntil(current.windowEnd - now), firstRejection = first)
        }
        current.count++
        return Decision(allowed = true, retryAfterSeconds = 0)
    }

    @Synchronized
    fun trackedKeys(): Int = counters.size

    private fun secondsUntil(millis: Long): Long = maxOf(1L, (millis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND)

    private companion object {
        const val INITIAL_CAPACITY = 16
        const val LOAD_FACTOR = 0.75f
        const val MILLIS_PER_SECOND = 1000L
    }
}
