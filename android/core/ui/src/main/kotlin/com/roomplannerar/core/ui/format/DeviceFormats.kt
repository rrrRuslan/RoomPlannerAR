package com.roomplannerar.core.ui.format

import android.content.Context
import android.content.res.Configuration
import android.icu.text.DateFormat
import android.icu.text.DateTimePatternGenerator
import android.icu.text.NumberFormat
import android.icu.text.SimpleDateFormat
import android.icu.util.TimeZone
import android.icu.util.ULocale
import android.os.LocaleList
import androidx.compose.runtime.Immutable
import androidx.core.app.LocaleManagerCompat
import androidx.core.os.LocaleListCompat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import android.text.format.DateFormat as AndroidDateFormat

/**
 * Numbers, dates and time as the device settings ask (`localization`). The language is always English: only the
 * [region] of the device locale, the 12/24-hour setting and the time [zone] come from the device.
 * The ICU formatters are created once per instance and are not thread-safe: use an instance on the main thread.
 */
@Immutable
data class DeviceFormats(
    val region: String,
    val is24Hour: Boolean,
    val zone: ZoneId,
) {
    private val integerFormat by lazy { NumberFormat.getInstance(formattingLocale(region)) }

    private val decimalFormat by lazy { NumberFormat.getInstance(formattingLocale(region)) }

    private val dateTimeFormat by lazy {
        SimpleDateFormat(dateTimePattern(), formattingLocale(region)).also {
            it.timeZone = TimeZone.getTimeZone(zone.id)
        }
    }

    fun number(
        value: Long,
    ): String = integerFormat.format(value)

    fun number(
        value: Double,
        minFractionDigits: Int = 0,
        maxFractionDigits: Int = 3,
    ): String {
        decimalFormat.minimumFractionDigits = minFractionDigits
        decimalFormat.maximumFractionDigits = maxFractionDigits
        return decimalFormat.format(value)
    }

    /** Full date and short time, like `Saturday, December 12, 2026 at 3:05 PM`. */
    fun dateTime(instant: Instant): String = dateTimeFormat.format(Date.from(instant))

    /** The CLDR pattern of the locale, with the time part replaced to follow the 12/24-hour setting. */
    internal fun dateTimePattern(): String {
        val locale = formattingLocale(region)
        val full = DateFormat.getDateTimeInstance(DateFormat.FULL, DateFormat.SHORT, locale) as SimpleDateFormat
        val localeTime = (DateFormat.getTimeInstance(DateFormat.SHORT, locale) as SimpleDateFormat).toPattern()
        val skeleton = if (is24Hour) "Hm" else "hm"
        val deviceTime = DateTimePatternGenerator.getInstance(locale).getBestPattern(skeleton)
        return full.toPattern().replace(localeTime, deviceTime)
    }
}

private val fallbackLocale = ULocale("en", "001")

internal val englishRegions: Set<String> by lazy {
    ULocale
        .getAvailableLocales()
        .filter { it.language == "en" && it.script.isEmpty() && it.variant.isEmpty() }
        .mapTo(mutableSetOf()) { it.country }
}

/** CLDR `en-<region>`, or `en-001` when there is no such data or no region. */
fun formattingLocale(region: String): ULocale =
    if (region.isNotEmpty() && region in englishRegions) ULocale("en", region) else fallbackLocale

/** Current device settings. The region is taken from the system locale, not from the locale of the resources. */
fun Context.deviceFormats(): DeviceFormats {
    val systemLocales = LocaleManagerCompat.getSystemLocales(this)
    return DeviceFormats(
        region = systemLocales[0]?.country.orEmpty(),
        is24Hour = AndroidDateFormat.is24HourFormat(withLocales(systemLocales)),
        zone = ZoneId.systemDefault(),
    )
}

// With no 12/24-hour choice in the settings, Android takes the habit of the context's locale. That may be the
// language chosen for the app ("en", no region), so the question is asked with the system locales.
private fun Context.withLocales(locales: LocaleListCompat): Context {
    if (locales.isEmpty) return this
    val configuration = Configuration(resources.configuration)
    configuration.setLocales(LocaleList.forLanguageTags(locales.toLanguageTags()))
    return createConfigurationContext(configuration)
}
