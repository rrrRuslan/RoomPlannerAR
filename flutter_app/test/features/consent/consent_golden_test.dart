import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/analytics/collection.dart';
import 'package:room_planner_ar/features/consent/data/consent_store.dart';
import 'package:room_planner_ar/features/consent/presentation/consent_screen.dart';

import '../../support/fake_consent.dart';
import '../../support/one_time_app.dart';

Future<void> matches(String name) => expectLater(
  find.byType(MaterialApp),
  matchesGoldenFile('goldens/$name.png'),
);

void main() {
  Future<void> open(
    WidgetTester tester, {
    TargetPlatform platform = TargetPlatform.android,
    ThemeMode themeMode = ThemeMode.light,
    double textScale = 1,
    double width = 390,
    double height = 844,
    bool failing = false,
  }) async {
    await pumpOneTime(
      tester,
      ConsentScreen(onDone: () {}),
      overrides: [
        consentStoreProvider.overrideWithValue(
          MemoryConsentStore()..failWrites = failing,
        ),
        collectionControlProvider.overrideWithValue(FakeCollection()),
      ],
      platform: platform,
      themeMode: themeMode,
      textScale: textScale,
      width: width,
      height: height,
    );
    await loadLogo(tester);
    if (failing) {
      // With a large font the actions are at the end of the scroll.
      await tester.ensureVisible(find.text('Allow'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Allow'));
      await tester.pumpAndSettle();
      expect(find.text('Continue'), findsOneWidget);
    }
  }

  for (final (suffix, mode) in [
    ('', ThemeMode.light),
    ('_dark', ThemeMode.dark),
  ]) {
    testWidgets('analytics_golden_consent$suffix', (tester) async {
      await open(tester, themeMode: mode);
      await matches('consent$suffix');
    });
    for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
      testWidgets('analytics_golden_saveFailed_${platform.name}$suffix', (
        tester,
      ) async {
        await open(tester, themeMode: mode, platform: platform, failing: true);
        await matches('consent_saveFailed_${platform.name}$suffix');
      });
    }
  }

  for (final (name, platform, scale) in [
    ('android', TargetPlatform.android, 2.0),
    ('ios', TargetPlatform.iOS, 3.1),
  ]) {
    testWidgets('analytics_golden_consentLargestFont_$name', (tester) async {
      await open(
        tester,
        platform: platform,
        textScale: scale,
        width: 320,
        height: 568,
      );
      await matches('consent_largestFont_$name');
    });
    testWidgets('analytics_golden_saveFailedLargestFont_$name', (tester) async {
      await open(
        tester,
        platform: platform,
        textScale: scale,
        width: 320,
        height: 568,
        failing: true,
      );
      await matches('consent_saveFailed_largestFont_$name');
    });
  }

  testWidgets('analytics_golden_consentLargestFont_smallIphone', (
    tester,
  ) async {
    await open(
      tester,
      platform: TargetPlatform.iOS,
      textScale: 3.1,
      width: 375,
      height: 667,
    );
    await matches('consent_largestFont_ios_375');
  });
}
