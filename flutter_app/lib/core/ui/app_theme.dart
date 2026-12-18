import 'package:material_ui/material_ui.dart';

/// Base theme only. The design system (tokens, components) arrives with
/// KAN-57; replace the seed colour then.
abstract final class AppTheme {
  static ThemeData light() {
    return ThemeData(
      colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF3F51B5)),
      useMaterial3: true,
    );
  }
}
