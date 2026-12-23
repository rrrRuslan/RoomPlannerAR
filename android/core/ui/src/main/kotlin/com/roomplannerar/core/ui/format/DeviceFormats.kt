package com.roomplannerar.core.ui.format

import android.content.Context
import android.icu.text.DateFormat
import android.icu.text.DateTimePatternGenerator
import android.icu.text.NumberFormat
import android.icu.text.SimpleDateFormat
import android.icu.util.TimeZone
import android.icu.util.ULocale
import androidx.compose.runtime.Immutable
import androidx.core.app.LocaleManagerCompat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import android.text.format.DateFormat as AndroidDateFormat

/**
 * Numbers, dates and time as the device settings ask (`localization`). The language is always English: only the
 * [region] of the device locale, the 12/24-hour setting and the time [zone] come from the device.
 */
@Immutable
data class DeviceFormats(
    val region: String,
    val is24Hour: Boolean,
    val zone: ZoneId,
) {
    fun number(
        value: Long,
    ): String = NumberFormat.getInstance(formattingLocale(region)).format(value)

    fun number(
        value: Double,
        minFractionDigits: Int = 0,
        maxFractionDigits: Int = 3,
    ): String {
        val format = NumberFormat.getInstance(formattingLocale(region))
        format.minimumFractionDigits = minFractionDigits
        format.maximumFractionDigits = maxFractionDigits
        return format.format(value)
    }

    /** Full date and short time, like `Saturday, December 12, 2026 at 3:05 PM`. */
    fun dateTime(instant: Instant): String {
        val locale = formattingLocale(region)
        // The CLDR pattern of the locale, with the time part replaced to follow the 12/24-hour setting.
        val pattern = (DateFormat.getDateTimeInstance(DateFormat.FULL, DateFormat.SHORT, locale) as SimpleDateFormat)
        val localeTime = (DateFormat.getTimeInstance(DateFormat.SHORT, locale) as SimpleDateFormat).toPattern()
        val skeleton = if (is24Hour) "Hm" else "hm"
        val deviceTime = DateTimePatternGenerator.getInstance(locale).getBestPattern(skeleton)
        val format = SimpleDateFormat(pattern.toPattern().replace(localeTime, deviceTime), locale)
        format.timeZone = TimeZone.getTimeZone(zone.id)
        return format.format(Date.from(instant))
    }
}

private val fallbackLocale = ULocale("en", "001")

private val englishRegions: Set<String> by lazy {
    ULocale
        .getAvailableLocales()
        .filter { it.language == "en" && it.script.isEmpty() && it.variant.isEmpty() }
        .mapTo(mutableSetOf()) { it.country }
}

/** CLDR `en-<region>`, or `en-001` when there is no such data or no region. */
fun formattingLocale(region: String): ULocale =
    if (region.isNotEmpty() && region in englishRegions) ULocale("en", region) else fallbackLocale

/** Current device settings. The region is taken from the system locale, not from the locale of the resources. */
fun Context.deviceFormats(): DeviceFormats =
    DeviceFormats(
        region = LocaleManagerCompat.getSystemLocales(this)[0]?.country.orEmpty(),
        is24Hour = AndroidDateFormat.is24HourFormat(this),
        zone = ZoneId.systemDefault(),
    )
