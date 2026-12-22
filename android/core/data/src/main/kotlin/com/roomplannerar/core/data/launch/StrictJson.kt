package com.roomplannerar.core.data.launch

/**
 * Grammar check of RFC 8259 for a launch document, before any parsing (design.md, decision A6: the same documents are
 * accepted and rejected as by `jsonDecode` in Dart). The general parser is lenient (unquoted words, `NaN`, `01`,
 * comments, raw control characters in strings), so nothing is parsed before this check passes.
 * Iterative with a fixed-size stack: no recursion, the nesting is limited to [MAX_DEPTH].
 */
internal object StrictJson {
    /** Real launch documents nest less than 10 levels; deeper input is rejected cheaply. */
    const val MAX_DEPTH = 64

    private const val VALUE = 0
    private const val KEY = 1
    private const val AFTER_VALUE = 2
    private const val HEX_DIGITS = 4
    private const val SHORT_ESCAPES = "\"\\/bfnrt"

    @Suppress("CyclomaticComplexMethod", "ReturnCount", "LongMethod")
    fun isWellFormed(text: String): Boolean {
        val n = text.length
        val inObject = BooleanArray(MAX_DEPTH)
        var depth = 0
        var mode = VALUE
        var i = 0
        while (true) {
            i = skipWhitespace(text, i)
            when (mode) {
                VALUE -> {
                    if (i >= n) return false
                    when (text[i]) {
                        '{' -> {
                            if (depth == MAX_DEPTH) return false
                            inObject[depth++] = true
                            i = skipWhitespace(text, i + 1)
                            if (i < n && text[i] == '}') {
                                i++
                                depth--
                                mode = AFTER_VALUE
                            } else {
                                mode = KEY
                            }
                        }

                        '[' -> {
                            if (depth == MAX_DEPTH) return false
                            inObject[depth++] = false
                            i = skipWhitespace(text, i + 1)
                            if (i < n && text[i] == ']') {
                                i++
                                depth--
                                mode = AFTER_VALUE
                            }
                        }

                        else -> {
                            i = scalarEnd(text, i)
                            if (i < 0) return false
                            mode = AFTER_VALUE
                        }
                    }
                }

                KEY -> {
                    if (i >= n || text[i] != '"') return false
                    i = skipWhitespace(text, stringEnd(text, i).also { if (it < 0) return false })
                    if (i >= n || text[i] != ':') return false
                    i++
                    mode = VALUE
                }

                else -> {
                    if (depth == 0) return i == n
                    if (i >= n) return false
                    val closer = if (inObject[depth - 1]) '}' else ']'
                    when (text[i]) {
                        ',' -> {
                            i++
                            mode = if (inObject[depth - 1]) KEY else VALUE
                        }

                        closer -> {
                            i++
                            depth--
                        }

                        else -> {
                            return false
                        }
                    }
                }
            }
        }
    }

    private fun skipWhitespace(
        text: String,
        from: Int,
    ): Int {
        var i = from
        while (i < text.length && isWhitespace(text[i])) i++
        return i
    }

    private fun isWhitespace(c: Char) = c == ' ' || c == '\t' || c == '\n' || c == '\r'

    /** End index of the string, scalar literal or number starting at [start]; -1 when malformed. */
    private fun scalarEnd(
        text: String,
        start: Int,
    ): Int =
        when (text[start]) {
            '"' -> stringEnd(text, start)
            't' -> literalEnd(text, start, "true")
            'f' -> literalEnd(text, start, "false")
            'n' -> literalEnd(text, start, "null")
            else -> numberEnd(text, start)
        }

    private fun literalEnd(
        text: String,
        start: Int,
        literal: String,
    ): Int = if (text.startsWith(literal, start)) start + literal.length else -1

    @Suppress("ReturnCount")
    private fun stringEnd(
        text: String,
        start: Int,
    ): Int {
        var i = start + 1
        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' -> {
                    return i + 1
                }

                c < ' ' -> {
                    return -1
                }

                c == '\\' -> {
                    val next = text.getOrNull(i + 1) ?: return -1
                    if (next == 'u') {
                        if (i + 1 + HEX_DIGITS >= text.length) return -1
                        for (k in i + 2..i + 1 + HEX_DIGITS) if (!isHex(text[k])) return -1
                        i += 2 + HEX_DIGITS
                    } else if (next in SHORT_ESCAPES) {
                        i += 2
                    } else {
                        return -1
                    }
                }

                else -> {
                    i++
                }
            }
        }
        return -1
    }

    private fun isHex(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

    /** `-? (0 | [1-9][0-9]*) (. [0-9]+)? ([eE] [+-]? [0-9]+)?` */
    @Suppress("ReturnCount")
    private fun numberEnd(
        text: String,
        start: Int,
    ): Int {
        var i = start
        if (text.getOrNull(i) == '-') i++
        when (text.getOrNull(i)) {
            '0' -> i++
            in '1'..'9' -> i = digitsEnd(text, i)
            else -> return -1
        }
        if (text.getOrNull(i) == '.') {
            val end = digitsEnd(text, i + 1)
            if (end == i + 1) return -1
            i = end
        }
        if (text.getOrNull(i) == 'e' || text.getOrNull(i) == 'E') {
            i++
            if (text.getOrNull(i) == '+' || text.getOrNull(i) == '-') i++
            val end = digitsEnd(text, i)
            if (end == i) return -1
            i = end
        }
        return i
    }

    private fun digitsEnd(
        text: String,
        from: Int,
    ): Int {
        var i = from
        while (i < text.length && text[i] in '0'..'9') i++
        return i
    }
}
