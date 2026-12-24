package com.roomplannerar.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Tokens from docs/design/README.md ("Кольори"). Values are measured on the mockups; nothing is adjusted for contrast.

/** Colors that have no Material 3 role (README: `AppExtraColors`). */
@Immutable
data class AppExtraColors(
    val textAccent: Color,
    /** Text buttons: yellow on white has too little contrast, so Light uses the primary text color. */
    val textAction: Color,
    val textTertiary: Color,
    val success: Color,
    val glass: Color,
    val onImage: Color,
    /** The second line of text on a picture, and the shade under the text. */
    val onImageSecondary: Color,
    val imageScrim: Color,
    val selectedTint: Color,
    val surfaceElevated: Color,
    val separatorTranslucent: Color,
)

internal val LightExtraColors =
    AppExtraColors(
        textAccent = Color(0xFFE5A700),
        textAction = Color(0xFF020203),
        textTertiary = Color(0x4D3C3C43),
        success = Color(0xFF75DC64),
        glass = Color(0x33BBBBBB),
        onImage = Color(0xFFFFFFFF),
        onImageSecondary = Color(0xCCFFFFFF),
        imageScrim = Color(0xB3020203),
        selectedTint = Color(0x1AF8CC37),
        surfaceElevated = Color(0xFFFFFFFF),
        separatorTranslucent = Color(0x5C3C3C43),
    )

internal val DarkExtraColors =
    AppExtraColors(
        textAccent = Color(0xFFF8CC37),
        textAction = Color(0xFFF8CC37),
        textTertiary = Color(0x4DEBEBF5),
        success = Color(0xFF85BD7C),
        glass = Color(0x33BBBBBB),
        onImage = Color(0xFFFFFFFF),
        onImageSecondary = Color(0xCCFFFFFF),
        imageScrim = Color(0xB3020203),
        selectedTint = Color(0x1AF8CC37),
        surfaceElevated = Color(0xFF1C1C1E),
        separatorTranslucent = Color(0xA6545458),
    )

val LocalAppExtraColors = staticCompositionLocalOf { LightExtraColors }

internal val LightColorScheme: ColorScheme =
    lightColorScheme(
        primary = Color(0xFFFFC424),
        onPrimary = Color(0xFF020203),
        primaryContainer = Color(0x33F5BA1A),
        onPrimaryContainer = Color(0xFF020203),
        secondary = Color(0xFFD7D7DD),
        onSecondary = Color(0xFF020203),
        secondaryContainer = Color(0xFFE5E5EA),
        onSecondaryContainer = Color(0xFF020203),
        tertiary = Color(0xFFFFC424),
        onTertiary = Color(0xFF020203),
        background = Color(0xFFF2F2F7),
        onBackground = Color(0xFF020203),
        surface = Color(0xFFF2F2F7),
        onSurface = Color(0xFF020203),
        surfaceVariant = Color(0xFFE5E5EA),
        onSurfaceVariant = Color(0x993C3C43),
        surfaceContainerLowest = Color(0xFFF2F2F7),
        surfaceContainerLow = Color(0xFFF2F2F7),
        surfaceContainer = Color(0xFFE5E5EA),
        surfaceContainerHigh = Color(0xFFFFFFFF),
        surfaceContainerHighest = Color(0xFFD7D7DD),
        outline = Color(0x5C3C3C43),
        outlineVariant = Color(0xFFC6C6C8),
        error = Color(0xFFFF3838),
        onError = Color(0xFFFFFFFF),
        scrim = Color(0x80020203),
        inverseSurface = Color(0xFF020203),
        inverseOnSurface = Color(0xFFF2F2F7),
    )

internal val DarkColorScheme: ColorScheme =
    darkColorScheme(
        primary = Color(0xFFF8CC37),
        onPrimary = Color(0xFF020203),
        primaryContainer = Color(0x33FBE68D),
        onPrimaryContainer = Color(0xFFFFFFFF),
        secondary = Color(0xFF323235),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFF1C1C1E),
        onSecondaryContainer = Color(0xFFFFFFFF),
        tertiary = Color(0xFFF8CC37),
        onTertiary = Color(0xFF020203),
        background = Color(0xFF020203),
        onBackground = Color(0xFFFFFFFF),
        surface = Color(0xFF020203),
        onSurface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFF1C1C1E),
        onSurfaceVariant = Color(0x99EBEBF5),
        surfaceContainerLowest = Color(0xFF020203),
        surfaceContainerLow = Color(0xFF020203),
        surfaceContainer = Color(0xFF1C1C1E),
        surfaceContainerHigh = Color(0xFF1C1C1E),
        surfaceContainerHighest = Color(0xFF323235),
        outline = Color(0xA6545458),
        outlineVariant = Color(0xFF38383A),
        error = Color(0xFFFF6D6D),
        onError = Color(0xFF020203),
        scrim = Color(0x80020203),
        inverseSurface = Color(0xFFFFFFFF),
        inverseOnSurface = Color(0xFF020203),
    )
