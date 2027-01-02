package com.roomplannerar.feature.roomscan

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.LocaleManagerCompat
import com.roomplannerar.core.ar.scan.LengthUnits
import com.roomplannerar.core.ui.format.DeviceFormats
import com.roomplannerar.core.ui.format.deviceFormats
import com.roomplannerar.core.ui.format.rememberDeviceFormats
import com.roomplannerar.core.ui.text.safeString
import java.util.Locale

/** What the region of the device asks for (`localization`). */
data class DeviceLengths(
    val units: LengthUnits,
    val formats: DeviceFormats,
)

/** The settings of this moment; they may change while the app runs. */
fun interface DeviceLengthsReader {
    fun read(): DeviceLengths
}

internal fun Context.deviceLengths(formats: DeviceFormats = deviceFormats()) =
    DeviceLengths(lengthUnits(LocaleManagerCompat.getSystemLocales(this)[0]), formats)

/**
 * `localization`, "Measurement system follows the device region". The setting of Android ("Regional preferences",
 * where the phone has it) comes in the locale as `-u-ms-...` and goes before the region.
 */
internal fun lengthUnits(locale: Locale?): LengthUnits {
    val isImperial =
        when (locale?.getUnicodeLocaleType("ms")) {
            "ussystem" -> true
            "metric", "uksystem" -> false
            else -> locale?.country in ImperialRegions
        }
    return if (isImperial) LengthUnits.IMPERIAL else LengthUnits.METRIC
}

private val ImperialRegions = setOf("US", "LR", "MM")

/** `localization`, "Measurement display formats": `3.46 m` or `11 ft 4 in`. */
class LengthFormat(
    private val context: Context,
    private val lengths: DeviceLengths,
) {
    fun length(meters: Double?): String =
        when {
            meters == null || !meters.isFinite() || meters < 0 -> context.safeString(R.string.room_scan_no_value)
            lengths.units == LengthUnits.METRIC -> context.safeString(R.string.room_scan_meters, number(meters))
            else -> feetAndInches(inches(meters))
        }

    /** Of an opening: `0.90 × 2.10 m` or `2 ft 11 in × 6 ft 11 in`. */
    fun size(
        width: Double,
        height: Double,
    ): String =
        if (lengths.units == LengthUnits.METRIC) {
            context.safeString(R.string.room_scan_size_metric, number(width), number(height))
        } else {
            context.safeString(R.string.room_scan_size_imperial, length(width), length(height))
        }

    /** The message about the limits of a height: `Enter a height from 1.50 to 6.00 m`. */
    fun heightRange(limits: ClosedRange<Double>): String {
        val isMetric = lengths.units == LengthUnits.METRIC
        val min = if (isMetric) number(limits.start) else length(limits.start)
        return context.safeString(R.string.room_scan_height_range, min, length(limits.endInclusive))
    }

    private fun number(meters: Double) = lengths.formats.number(meters, minFractionDigits = 2, maxFractionDigits = 2)

    private fun feetAndInches(total: Int): String {
        val feet = total / INCHES_IN_FOOT
        val inches = lengths.formats.number((total % INCHES_IN_FOOT).toLong())
        return if (feet == 0) {
            context.safeString(R.string.room_scan_inches, inches)
        } else {
            context.safeString(R.string.room_scan_feet_inches, lengths.formats.number(feet.toLong()), inches)
        }
    }
}

/** Follows the changes of the region; [units] are those of a scan that is going on, or null for the current ones. */
@Composable
internal fun rememberLengthFormat(units: LengthUnits?): LengthFormat {
    val context = LocalContext.current
    val formats = rememberDeviceFormats()
    return remember(context, formats, units) {
        val current = context.deviceLengths(formats)
        LengthFormat(context, if (units == null) current else current.copy(units = units))
    }
}
