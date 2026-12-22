package com.roomplannerar.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** Material 3 theme built from the design tokens in docs/design/README.md. */
@Composable
fun RoomPlannerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalAppExtraColors provides if (darkTheme) DarkExtraColors else LightExtraColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/** Colors outside the Material 3 roles: `AppTheme.extraColors.success` etc. */
object AppTheme {
    val extraColors: AppExtraColors
        @Composable
        get() = LocalAppExtraColors.current
}
