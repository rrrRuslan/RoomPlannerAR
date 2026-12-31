import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../../support/icon_font.dart';
import '../../support/onboarding_app.dart';
import '../../support/one_time_app.dart';

Future<void> matches(String name) => expectLater(
  find.byType(MaterialApp),
  matchesGoldenFile('goldens/$name.png'),
);

void main() {
  setUpAll(loadIconFont);

  Future<void> open(
    WidgetTester tester, {
    required bool tips,
    TargetPlatform platform = TargetPlatform.android,
    ThemeMode themeMode = ThemeMode.light,
    double textScale = 1,
    double width = 390,
    double height = 844,
  }) async {
    // Without a guide the intro leads straight to the tips.
    final app = OnboardingApp(guide: false);
    await app.pump(
      tester,
      platform: platform,
      themeMode: themeMode,
      textScale: textScale,
      width: width,
      height: height,
    );
    await loadLogo(tester);
    if (tips) await app.tap(tester, 'Continue');
  }

  for (final (step, tips) in [('intro', false), ('tips', true)]) {
    for (final (suffix, mode) in [
      ('', ThemeMode.light),
      ('_dark', ThemeMode.dark),
    ]) {
      testWidgets('onboarding_golden_$step$suffix', (tester) async {
        await open(tester, tips: tips, themeMode: mode);
        await matches('$step$suffix');
      });
    }
    for (final (name, platform, scale) in [
      ('android', TargetPlatform.android, 2.0),
      ('ios', TargetPlatform.iOS, 3.1),
    ]) {
      testWidgets('onboarding_golden_${step}LargestFont_$name', (tester) async {
        await open(
          tester,
          tips: tips,
          platform: platform,
          textScale: scale,
          width: 320,
          height: 568,
        );
        await matches('${step}_largestFont_$name');
      });
    }
  }
}
