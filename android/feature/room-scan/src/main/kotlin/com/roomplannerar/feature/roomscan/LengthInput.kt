package com.roomplannerar.feature.roomscan

import androidx.compose.runtime.Immutable
import com.roomplannerar.core.ar.scan.LengthUnits
import com.roomplannerar.core.ui.format.DeviceFormats
import kotlin.math.roundToInt

/**
 * A length as the user types it: meters in [main], or feet in [main] and inches in [inches]. The user may type a
 * point or a comma in any region: keyboards often offer only one of them, and thousands have no place here.
 */
@Immutable
data class LengthInput(
    val units: LengthUnits,
    val main: String,
    val inches: String = "",
) {
    /** Keeps only what can be a length. */
    fun withMain(text: String): LengthInput =
        copy(main = if (units == LengthUnits.METRIC) decimal(text) else digits(text, MAX_FEET_DIGITS))

    fun withInches(text: String): LengthInput = copy(inches = digits(text, MAX_INCH_DIGITS))

    /** Null when a field is empty or there are more than 11 inches. */
    fun meters(): Double? =
        if (units == LengthUnits.METRIC) {
            main.replace(',', '.').toDoubleOrNull()
        } else {
            val feet = main.toIntOrNull()
            val rest = inches.toIntOrNull()?.takeIf { it < INCHES_IN_FOOT }
            if (feet == null || rest == null) null else (feet * INCHES_IN_FOOT + rest) * METERS_IN_INCH
        }

    companion object {
        fun of(
            meters: Double,
            units: LengthUnits,
            formats: DeviceFormats,
        ): LengthInput =
            if (units == LengthUnits.METRIC) {
                LengthInput(units, decimal(formats.number(meters, minFractionDigits = 2, maxFractionDigits = 2)))
            } else {
                val total = inches(meters)
                LengthInput(units, "${total / INCHES_IN_FOOT}", "${total % INCHES_IN_FOOT}")
            }
    }
}

/** Whole inches, as the user sees them. */
internal fun inches(meters: Double): Int = (meters / METERS_IN_INCH).roundToInt()

internal const val INCHES_IN_FOOT = 12
internal const val METERS_IN_INCH = 0.0254
private const val MAX_FEET_DIGITS = 3
private const val MAX_INCH_DIGITS = 2
private const val MAX_DECIMAL_LENGTH = 6
private const val RADIX = 10

/** The digits of any script as 0-9. */
private fun digits(
    text: String,
    max: Int,
) = text
    .mapNotNull { Character.digit(it, RADIX).takeIf { digit -> digit >= 0 } }
    .take(max)
    .joinToString("")

/** Digits with one separator. */
private fun decimal(text: String): String {
    val separator = text.indexOfFirst { it in SEPARATORS }
    if (separator < 0) return digits(text, MAX_DECIMAL_LENGTH)
    val whole = digits(text.take(separator), MAX_DECIMAL_LENGTH)
    val sign = if (text[separator] == '.') '.' else ','
    return (whole + sign + digits(text.drop(separator), MAX_DECIMAL_LENGTH)).take(MAX_DECIMAL_LENGTH)
}

/** A point, a comma and the Arabic decimal separator. */
private const val SEPARATORS = ".,\u066B"
