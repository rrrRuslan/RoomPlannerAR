package com.roomplannerar.core.ui.text

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.IllegalFormatException
import java.util.Locale

// Parameterized and plural strings that survive a broken translation: when a translated pattern does not take the
// same parameters as the English original (or a plural form is missing), the English string is shown (`localization`).
// Numbers go in as text formatted by DeviceFormats (%s), so that they follow the device region.

private val placeholder = Regex("""%(?:(\d+)\$)?[-#+0,(<]*\d*(?:\.\d+)?([a-zA-Z%])""")

/** The parameters a format string takes, as "position:type"; the order in the text does not matter. */
fun formatParameters(pattern: String): Set<String> {
    var next = 1
    return placeholder
        .findAll(pattern)
        .filterNot { it.groupValues[2] == "%" || it.groupValues[2] == "n" }
        .map { match -> "${match.groupValues[1].ifEmpty { (next++).toString() }}:${match.groupValues[2]}" }
        .toSet()
}

fun Context.safeString(
    @StringRes id: Int,
    vararg args: Any,
): String {
    val english = english().getString(id)
    return formatOrNull(resources.getString(id), english, args) ?: english.formatEnglish(args)
}

fun Context.safeQuantityString(
    @PluralsRes id: Int,
    quantity: Int,
    vararg args: Any,
): String {
    val english = english()
    val translated =
        try {
            resources.getQuantityString(id, quantity)
        } catch (_: Resources.NotFoundException) {
            null // neither the needed form nor "other" is translated
        }
    // Quantity 0 selects the English "other" form, which takes all parameters.
    return translated?.let { formatOrNull(it, english.getQuantityString(id, 0), args) }
        ?: english.getQuantityString(id, quantity).formatEnglish(args)
}

@Composable
fun safeStringResource(
    @StringRes id: Int,
    vararg args: Any,
): String {
    LocalConfiguration.current // read again after a configuration change
    return LocalContext.current.safeString(id, *args)
}

@Composable
fun safePluralStringResource(
    @PluralsRes id: Int,
    quantity: Int,
    vararg args: Any,
): String {
    LocalConfiguration.current
    return LocalContext.current.safeQuantityString(id, quantity, *args)
}

private fun Context.english(): Resources {
    val configuration = Configuration(resources.configuration).apply { setLocale(Locale.ENGLISH) }
    return createConfigurationContext(configuration).resources
}

private fun String.formatEnglish(args: Array<out Any>) = String.format(Locale.ENGLISH, this, *args)

private fun formatOrNull(
    pattern: String,
    original: String,
    args: Array<out Any>,
): String? =
    if (formatParameters(pattern) != formatParameters(original)) {
        null
    } else {
        try {
            pattern.formatEnglish(args)
        } catch (_: IllegalFormatException) {
            null // e.g. a lone "%" in a translation
        }
    }
