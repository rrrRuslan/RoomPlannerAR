import 'package:material_ui/material_ui.dart';

/// Spacing grid (4dp) from `docs/design/README.md`.
abstract final class AppSpacing {
  static const double xxs = 2;
  static const double xs = 4;
  static const double sm = 8;
  static const double md = 12;
  static const double lg = 16;
  static const double xl = 24;
  static const double xxl = 32;
  static const double xxxl = 48;
}

/// Corner radii; not part of the 4dp grid.
abstract final class AppRadius {
  static const double sm = 10;
  static const double md = 12;
  static const double lg = 28;
  static const double xl = 48;
  static const double full = 999;
}

/// Minimum touch target (dp).
const double kMinTouchTarget = 48;

/// Shadows from the design README.
abstract final class AppElevation {
  static const dialog = [
    BoxShadow(color: Color(0x3D000000), offset: Offset(0, 8), blurRadius: 24),
  ];
  static const floating = [
    BoxShadow(color: Color(0x33000000), offset: Offset(0, 4), blurRadius: 12),
  ];
}

/// Colours outside the Material 3 `ColorScheme` (design README, "Поза M3").
@immutable
class AppExtraColors extends ThemeExtension<AppExtraColors> {
  const AppExtraColors({
    required this.textAccent,
    required this.textAction,
    required this.textTertiary,
    required this.success,
    required this.glass,
    required this.onImage,
    required this.selectedTint,
    required this.surfaceElevated,
    required this.imageScrim,
    required this.onImageSecondary,
  });

  final Color textAccent;

  /// Text of a quiet action (a text button on a dialog or sheet): `textPrimary`
  /// in Light, where the yellow accent has too little contrast on white, and
  /// `textAccent` in Dark.
  final Color textAction;
  final Color textTertiary;
  final Color success;
  final Color glass;
  final Color onImage;
  final Color selectedTint;

  /// Dialogs, sheets, banners (also `ColorScheme.surfaceContainerHigh`).
  final Color surfaceElevated;

  /// Under text on a photo, so that it reads on any picture.
  final Color imageScrim;

  /// The second line of text on a photo.
  final Color onImageSecondary;

  static const light = AppExtraColors(
    textAccent: Color(0xFFE5A700),
    textAction: Color(0xFF020203),
    textTertiary: Color(0x4D3C3C43),
    success: Color(0xFF75DC64),
    glass: Color(0x33BBBBBB),
    onImage: Color(0xFFFFFFFF),
    selectedTint: Color(0x1AF8CC37),
    surfaceElevated: Color(0xFFFFFFFF),
    imageScrim: Color(0xB3020203),
    onImageSecondary: Color(0xCCFFFFFF),
  );

  static const dark = AppExtraColors(
    textAccent: Color(0xFFF8CC37),
    textAction: Color(0xFFF8CC37),
    textTertiary: Color(0x4DEBEBF5),
    success: Color(0xFF85BD7C),
    glass: Color(0x33BBBBBB),
    onImage: Color(0xFFFFFFFF),
    selectedTint: Color(0x1AF8CC37),
    surfaceElevated: Color(0xFF1C1C1E),
    imageScrim: Color(0xB3020203),
    onImageSecondary: Color(0xCCFFFFFF),
  );

  @override
  AppExtraColors copyWith({
    Color? textAccent,
    Color? textAction,
    Color? textTertiary,
    Color? success,
    Color? glass,
    Color? onImage,
    Color? selectedTint,
    Color? surfaceElevated,
    Color? imageScrim,
    Color? onImageSecondary,
  }) {
    return AppExtraColors(
      textAccent: textAccent ?? this.textAccent,
      textAction: textAction ?? this.textAction,
      textTertiary: textTertiary ?? this.textTertiary,
      success: success ?? this.success,
      glass: glass ?? this.glass,
      onImage: onImage ?? this.onImage,
      selectedTint: selectedTint ?? this.selectedTint,
      surfaceElevated: surfaceElevated ?? this.surfaceElevated,
      imageScrim: imageScrim ?? this.imageScrim,
      onImageSecondary: onImageSecondary ?? this.onImageSecondary,
    );
  }

  @override
  AppExtraColors lerp(ThemeExtension<AppExtraColors>? other, double t) {
    if (other is! AppExtraColors) return this;
    return AppExtraColors(
      textAccent: Color.lerp(textAccent, other.textAccent, t)!,
      textAction: Color.lerp(textAction, other.textAction, t)!,
      textTertiary: Color.lerp(textTertiary, other.textTertiary, t)!,
      success: Color.lerp(success, other.success, t)!,
      glass: Color.lerp(glass, other.glass, t)!,
      onImage: Color.lerp(onImage, other.onImage, t)!,
      selectedTint: Color.lerp(selectedTint, other.selectedTint, t)!,
      surfaceElevated: Color.lerp(surfaceElevated, other.surfaceElevated, t)!,
      imageScrim: Color.lerp(imageScrim, other.imageScrim, t)!,
      onImageSecondary: Color.lerp(
        onImageSecondary,
        other.onImageSecondary,
        t,
      )!,
    );
  }
}

extension AppThemeContext on BuildContext {
  AppExtraColors get extraColors =>
      Theme.of(this).extension<AppExtraColors>() ?? AppExtraColors.light;
}
