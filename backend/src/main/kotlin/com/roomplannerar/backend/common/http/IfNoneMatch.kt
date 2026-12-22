package com.roomplannerar.backend.common.http

/**
 * Розбір і порівняння `If-None-Match` за RFC 9110 §13.1.2 (слабке порівняння, як для GET).
 *
 * Контракт: значення довше за [MAX_LENGTH] символів або синтаксично невалідне ігнорується (відповідь 200),
 * а не відхиляється. Підтримуються `*`, список через кому, слабкі теги `W/"..."`.
 */
object IfNoneMatch {
    const val MAX_LENGTH = 256

    private const val OPAQUE = """"[\x21\x23-\x7E\x80-\xFF]*""""
    private const val ENTITY_TAG = """(?:W/)?$OPAQUE"""
    private val HEADER = Regex("""^[ \t]*(?:\*|$ENTITY_TAG(?:[ \t]*,[ \t]*$ENTITY_TAG)*)[ \t]*$""")
    private val TAG = Regex(ENTITY_TAG)

    /** Валідне значення чи `null`, якщо заголовок слід ігнорувати. */
    fun sanitize(header: String?): String? = header?.takeIf { it.length <= MAX_LENGTH && HEADER.matches(it) }

    /** `true`, якщо поточний [etag] (сильний, у лапках) збігається з будь-яким тегом валідного заголовка або це `*`. */
    fun matches(
        header: String?,
        etag: String,
    ): Boolean {
        val valid = sanitize(header)
        return valid != null && (valid.trim() == "*" || TAG.findAll(valid).any { it.value.removePrefix("W/") == etag })
    }
}
