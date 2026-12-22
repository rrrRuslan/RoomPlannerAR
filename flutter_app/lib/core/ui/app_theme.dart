import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';

/// Theme built from the design tokens in `docs/design/README.md`.
abstract final class AppTheme {
  static ThemeData light() => _build(
    const ColorScheme(
      brightness: Brightness.light,
      primary: Color(0xFFFFC424),
      onPrimary: Color(0xFF020203),
      primaryContainer: Color(0x33F5BA1A),
      onPrimaryContainer: Color(0xFF020203),
      secondary: Color(0xFFD7D7DD),
      onSecondary: Color(0xFF020203),
      secondaryContainer: Color(0xFFE5E5EA),
      onSecondaryContainer: Color(0xFF020203),
      tertiary: Color(0xFFFFC424),
      onTertiary: Color(0xFF020203),
      error: Color(0xFFFF3838),
      onError: Color(0xFFFFFFFF),
      surface: Color(0xFFF2F2F7),
      onSurface: Color(0xFF020203),
      onSurfaceVariant: Color(0x993C3C43),
      surfaceContainerLowest: Color(0xFFF2F2F7),
      surfaceContainerLow: Color(0xFFF2F2F7),
      surfaceContainer: Color(0xFFE5E5EA),
      surfaceContainerHigh: Color(0xFFFFFFFF),
      surfaceContainerHighest: Color(0xFFD7D7DD),
      outline: Color(0x5C3C3C43),
      outlineVariant: Color(0xFFC6C6C8),
      scrim: Color(0x80020203),
      inverseSurface: Color(0xFF020203),
      onInverseSurface: Color(0xFFF2F2F7),
      surfaceTint: Color(0x00000000),
    ),
    AppExtraColors.light,
  );

  static ThemeData dark() => _build(
    const ColorScheme(
      brightness: Brightness.dark,
      primary: Color(0xFFF8CC37),
      onPrimary: Color(0xFF020203),
      primaryContainer: Color(0x33FBE68D),
      onPrimaryContainer: Color(0xFFFFFFFF),
      secondary: Color(0xFF323235),
      onSecondary: Color(0xFFFFFFFF),
      secondaryContainer: Color(0xFF1C1C1E),
      onSecondaryContainer: Color(0xFFFFFFFF),
      tertiary: Color(0xFFF8CC37),
      onTertiary: Color(0xFF020203),
      error: Color(0xFFFF6D6D),
      onError: Color(0xFF020203),
      surface: Color(0xFF020203),
      onSurface: Color(0xFFFFFFFF),
      onSurfaceVariant: Color(0x99EBEBF5),
      surfaceContainerLowest: Color(0xFF020203),
      surfaceContainerLow: Color(0xFF020203),
      surfaceContainer: Color(0xFF1C1C1E),
      surfaceContainerHigh: Color(0xFF1C1C1E),
      surfaceContainerHighest: Color(0xFF323235),
      outline: Color(0xA6545458),
      outlineVariant: Color(0xFF38383A),
      scrim: Color(0x80020203),
      inverseSurface: Color(0xFFFFFFFF),
      onInverseSurface: Color(0xFF020203),
      surfaceTint: Color(0x00000000),
    ),
    AppExtraColors.dark,
  );

  static ThemeData _build(ColorScheme scheme, AppExtraColors extra) {
    final shapeLg = RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(AppRadius.lg),
    );
    return ThemeData(
      useMaterial3: true,
      colorScheme: scheme,
      scaffoldBackgroundColor: scheme.surface,
      textTheme: _textTheme(scheme.onSurface),
      extensions: [extra],
      appBarTheme: AppBarTheme(
        backgroundColor: scheme.surface,
        foregroundColor: scheme.onSurface,
        surfaceTintColor: Colors.transparent,
        scrolledUnderElevation: 0,
        elevation: 0,
      ),
      cardTheme: CardThemeData(
        color: scheme.surfaceContainerHigh,
        elevation: 0,
        shape: shapeLg,
      ),
      dialogTheme: DialogThemeData(
        backgroundColor: scheme.surfaceContainerHigh,
        shape: shapeLg,
      ),
      elevatedButtonTheme: ElevatedButtonThemeData(
        style: ElevatedButton.styleFrom(
          backgroundColor: scheme.primary,
          foregroundColor: scheme.onPrimary,
          minimumSize: const Size(kMinTouchTarget, kMinTouchTarget),
          padding: const EdgeInsets.symmetric(
            horizontal: AppSpacing.xl,
            vertical: AppSpacing.md,
          ),
          shape: shapeLg,
          elevation: 0,
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
          backgroundColor: scheme.primary,
          foregroundColor: scheme.onPrimary,
          minimumSize: const Size(kMinTouchTarget, kMinTouchTarget),
          padding: const EdgeInsets.symmetric(
            horizontal: AppSpacing.xl,
            vertical: AppSpacing.md,
          ),
          shape: shapeLg,
        ),
      ),
      snackBarTheme: SnackBarThemeData(
        behavior: SnackBarBehavior.floating,
        backgroundColor: extra.surfaceElevated,
        contentTextStyle: TextStyle(color: scheme.onSurface),
        actionTextColor: extra.textAccent,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppRadius.md),
        ),
      ),
      progressIndicatorTheme: ProgressIndicatorThemeData(color: scheme.primary),
      dividerColor: scheme.outlineVariant,
    );
  }

  /// One scale for both platforms; system font (no `fontFamily`).
  static TextTheme _textTheme(Color color) {
    TextStyle s(double size, double lineHeight, FontWeight weight) => TextStyle(
      color: color,
      fontSize: size,
      height: lineHeight / size,
      fontWeight: weight,
      letterSpacing: 0,
    );
    return TextTheme(
      displayMedium: s(34, 41, FontWeight.w700),
      headlineLarge: s(28, 34, FontWeight.w700),
      headlineMedium: s(22, 28, FontWeight.w700),
      headlineSmall: s(20, 25, FontWeight.w600),
      titleLarge: s(17, 22, FontWeight.w600),
      titleMedium: s(16, 21, FontWeight.w600),
      titleSmall: s(15, 20, FontWeight.w600),
      bodyLarge: s(17, 22, FontWeight.w400),
      bodyMedium: s(15, 20, FontWeight.w400),
      bodySmall: s(13, 18, FontWeight.w400),
      labelLarge: s(13, 18, FontWeight.w600),
      labelMedium: s(12, 16, FontWeight.w500),
      labelSmall: s(11, 14, FontWeight.w600),
    );
  }
}
