package com.roomplannerar.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Placeholder palette. The real design system (tokens, typography, components) arrives with KAN-57.
private val LightColors =
    lightColorScheme(
        primary = Color(0xFF3B5BA9),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF575E71),
        background = Color(0xFFFAF8FF),
        onBackground = Color(0xFF1A1B20),
        surface = Color(0xFFFAF8FF),
        onSurface = Color(0xFF1A1B20),
        error = Color(0xFFBA1A1A),
    )

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFFB2C5FF),
        onPrimary = Color(0xFF002B73),
        secondary = Color(0xFFBFC6DC),
        background = Color(0xFF121318),
        onBackground = Color(0xFFE3E2E9),
        surface = Color(0xFF121318),
        onSurface = Color(0xFFE3E2E9),
        error = Color(0xFFFFB4AB),
    )

@Composable
fun RoomPlannerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
