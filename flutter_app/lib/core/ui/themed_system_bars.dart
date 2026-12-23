import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

/// Status bar icons readable on the background of the current theme, for every
/// screen. A screen with its own `AnnotatedRegion` (the splash) or app bar
/// still decides for itself.
class ThemedSystemBars extends StatelessWidget {
  const ThemedSystemBars({required this.child, super.key});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    final dark = Theme.of(context).brightness == Brightness.dark;
    return AnnotatedRegion<SystemUiOverlayStyle>(
      // Only the status bar: the navigation bar stays as the platform has it.
      value: SystemUiOverlayStyle(
        statusBarBrightness: dark ? Brightness.dark : Brightness.light,
        statusBarIconBrightness: dark ? Brightness.light : Brightness.dark,
      ),
      child: child,
    );
  }
}
