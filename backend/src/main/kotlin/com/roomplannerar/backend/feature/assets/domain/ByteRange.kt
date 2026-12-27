package com.roomplannerar.backend.feature.assets.domain

/** Що означає заголовок `Range` для файлу відомого розміру (контракт `getAsset`, RFC 9110 §14.1.2). */
sealed interface ByteRange {
    /** Заголовка немає або він невалідний чи задовгий: віддається весь файл. */
    data object Whole : ByteRange

    /** `first-pos` не менший за розмір, порожній суфікс або кілька діапазонів: 416. */
    data object Unsatisfiable : ByteRange

    data class Part(
        val first: Long,
        val last: Long,
    ) : ByteRange {
        val length: Long get() = last - first + 1
    }

    companion object {
        const val MAX_HEADER_LENGTH = 128
        private const val UNIT = "bytes="
        private val SPEC = Regex("^([0-9]*)-([0-9]*)$")

        fun parse(
            header: String?,
            size: Long,
        ): ByteRange {
            val specs =
                header
                    ?.takeIf { it.length <= MAX_HEADER_LENGTH && it.startsWith(UNIT, ignoreCase = true) }
                    ?.substring(UNIT.length)
                    ?.split(',')
                    ?.map { it.trim(' ', '\t') }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
            val ranges = specs.map { resolve(it, size) }
            return when {
                ranges.isEmpty() || null in ranges -> Whole
                ranges.size > 1 -> Unsatisfiable
                else -> checkNotNull(ranges.single())
            }
        }

        /** `null` — синтаксично невалідний діапазон. */
        private fun resolve(
            spec: String,
            size: Long,
        ): ByteRange? {
            val match = SPEC.matchEntire(spec) ?: return null
            val (first, last) = match.destructured
            val from = number(first)
            val to = number(last)
            return when {
                from == null -> to?.let { suffix(it, size) }
                to != null && to < from -> null
                from >= size -> Unsatisfiable
                else -> Part(from, minOf(to ?: Long.MAX_VALUE, size - 1))
            }
        }

        private fun suffix(
            length: Long,
            size: Long,
        ): ByteRange = if (length == 0L || size == 0L) Unsatisfiable else Part(maxOf(size - length, 0), size - 1)

        /** Порожньо — `null`; число, що не вміщається в `Long`, свідомо більше за будь-який файл. */
        private fun number(digits: String): Long? = if (digits.isEmpty()) null else digits.toLongOrNull() ?: Long.MAX_VALUE
    }
}
