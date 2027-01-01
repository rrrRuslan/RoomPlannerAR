package com.roomplannerar.feature.roomscan

import android.icu.text.BreakIterator
import java.util.Locale

internal const val MIN_NAME_LENGTH = 3
internal const val MAX_NAME_LENGTH = 30

/** `room-scan`, "Scan name": characters as the user sees them, so an emoji is one. */
internal fun nameLength(name: String): Int = name.characterEnds().count()

/** Without line breaks, which a pasted text may have, and not longer than the limit. */
internal fun limitName(text: String): String {
    val line = text.replace(LineBreaks, " ")
    val end = line.characterEnds().elementAtOrNull(MAX_NAME_LENGTH - 1) ?: line.length
    return line.substring(0, end)
}

private val LineBreaks = Regex("\\R")

private fun String.characterEnds(): Sequence<Int> {
    val characters = BreakIterator.getCharacterInstance(Locale.ROOT)
    characters.setText(this)
    return generateSequence { characters.next().takeIf { it != BreakIterator.DONE } }
}
