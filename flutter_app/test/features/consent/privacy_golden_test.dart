import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/consent/domain/consent.dart';

import '../../support/guide_screens.dart';
import '../../support/icon_font.dart';
import '../../support/privacy.dart';

Future<void> _golden(
  WidgetTester tester,
  String name, {
  bool granted = false,
  bool online = true,
  bool failed = false,
  ThemeMode themeMode = ThemeMode.light,
  TargetPlatform platform = TargetPlatform.android,
  double textScale = 1,
  double width = 390,
  double height = 844,
}) async {
  final screens = GuideScreens(
    online: online,
    platform: platform,
    themeMode: themeMode,
  );
  screens.consent.record = ConsentRecord(granted: granted);
  await screens.pump(
    tester,
    textScale: textScale,
    width: width,
    height: height,
  );
  await openPrivacy(tester);
  if (!online) {
    await tester.pump(const Duration(seconds: 2));
    await settleGuide(tester);
  }
  if (failed) {
    screens.consent.failWrites = true;
    await tester.tap(find.text('Analytics and crash reports'));
    await settleGuide(tester);
  }
  await expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('goldens/$name.png'),
  );
}

void main() {
  setUpAll(loadIconFont);

  for (final (suffix, mode) in [
    ('', ThemeMode.light),
    ('_dark', ThemeMode.dark),
  ]) {
    testWidgets('analytics_golden_privacyOff$suffix', (tester) async {
      await _golden(tester, 'privacy_off$suffix', themeMode: mode);
    });
    testWidgets('analytics_golden_privacyOn$suffix', (tester) async {
      await _golden(
        tester,
        'privacy_on$suffix',
        granted: true,
        themeMode: mode,
      );
    });
    testWidgets('analytics_golden_privacySaveFailed$suffix', (tester) async {
      await _golden(
        tester,
        'privacy_saveFailed$suffix',
        granted: true,
        failed: true,
        themeMode: mode,
      );
    });
    testWidgets('analytics_golden_privacyOffline$suffix', (tester) async {
      await _golden(
        tester,
        'privacy_offline$suffix',
        online: false,
        themeMode: mode,
      );
    });
  }

  testWidgets('analytics_golden_privacyIos', (tester) async {
    await _golden(
      tester,
      'privacy_on_ios',
      granted: true,
      platform: TargetPlatform.iOS,
    );
  });

  for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
    testWidgets('analytics_golden_privacyLargestFont_${platform.name}', (
      tester,
    ) async {
      await _golden(
        tester,
        'privacy_largestFont_${platform.name.toLowerCase()}',
        platform: platform,
        textScale: platform == TargetPlatform.iOS ? 3.2 : 2,
        width: 320,
        height: 568,
      );
    });
  }
}
