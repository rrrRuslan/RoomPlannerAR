package com.roomplannerar.backend.common.ratelimit

/**
 * Межа одночасних запитів: на ключ клієнта й спільна. Памʼятає лише ключі з активними запитами, тож памʼять
 * обмежена спільною межею. Кожен [Outcome.ACQUIRED] треба звільнити рівно одним [release].
 */
class ConcurrencyLimiter(
    private val maxPerKey: Int,
    private val maxTotal: Int,
) {
    init {
        require(maxPerKey > 0) { "maxPerKey must be positive" }
        require(maxTotal >= maxPerKey) { "maxTotal must not be less than maxPerKey" }
    }

    enum class Outcome { ACQUIRED, KEY_LIMIT, TOTAL_LIMIT }

    private val perKey = HashMap<String, Int>()
    private var total = 0

    /** Межа ключа перевіряється першою: відмова клієнту не займає спільного місця. */
    @Synchronized
    fun tryAcquire(key: String): Outcome {
        val active = perKey[key] ?: 0
        return when {
            active >= maxPerKey -> Outcome.KEY_LIMIT
            total >= maxTotal -> Outcome.TOTAL_LIMIT
            else -> {
                perKey[key] = active + 1
                total++
                Outcome.ACQUIRED
            }
        }
    }

    @Synchronized
    fun release(key: String) {
        val active = checkNotNull(perKey[key]) { "release without tryAcquire" }
        if (active == 1) perKey.remove(key) else perKey[key] = active - 1
        total--
    }

    @Synchronized
    fun active(): Int = total

    @Synchronized
    fun trackedKeys(): Int = perKey.size
}
