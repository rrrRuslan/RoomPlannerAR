package com.roomplannerar.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

// One scale for Android and iOS (docs/design/README.md, "Типографіка"). System font, letter spacing 0.
private fun style(
    size: TextUnit,
    lineHeight: TextUnit,
    weight: FontWeight,
) = TextStyle(
    fontFamily = FontFamily.Default,
    fontSize = size,
    lineHeight = lineHeight,
    fontWeight = weight,
    letterSpacing = 0.sp,
)

internal val AppTypography =
    Typography(
        displayMedium = style(34.sp, 41.sp, FontWeight.Bold),
        headlineLarge = style(28.sp, 34.sp, FontWeight.Bold),
        headlineMedium = style(22.sp, 28.sp, FontWeight.Bold),
        headlineSmall = style(20.sp, 25.sp, FontWeight.SemiBold),
        titleLarge = style(17.sp, 22.sp, FontWeight.SemiBold),
        titleMedium = style(16.sp, 21.sp, FontWeight.SemiBold),
        titleSmall = style(15.sp, 20.sp, FontWeight.SemiBold),
        bodyLarge = style(17.sp, 22.sp, FontWeight.Normal),
        bodyMedium = style(15.sp, 20.sp, FontWeight.Normal),
        bodySmall = style(13.sp, 18.sp, FontWeight.Normal),
        labelLarge = style(13.sp, 18.sp, FontWeight.SemiBold),
        labelMedium = style(12.sp, 16.sp, FontWeight.Medium),
        labelSmall = style(11.sp, 14.sp, FontWeight.SemiBold),
    )
