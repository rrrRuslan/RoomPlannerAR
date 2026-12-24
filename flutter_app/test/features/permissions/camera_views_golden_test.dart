import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/permissions/presentation/camera_dialogs.dart';
import 'package:room_planner_ar/features/permissions/presentation/camera_explanation_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

Future<void> _golden(
  WidgetTester tester,
  Widget child,
  String name, {
  TargetPlatform platform = TargetPlatform.android,
  bool dark = false,
  double textScale = 1,
}) async {
  debugDefaultTargetPlatformOverride = platform;
  addTearDown(() => debugDefaultTargetPlatformOverride = null);
  tester.view.physicalSize = const Size(390 * 2, 844 * 2);
  tester.view.devicePixelRatio = 2;
  tester.platformDispatcher.textScaleFactorTestValue = textScale;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
  await tester.pumpWidget(
    MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: dark ? AppTheme.dark() : AppTheme.light(),
      supportedLocales: AppLocalizations.supportedLocales,
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      home: child,
    ),
  );
  await tester.pumpAndSettle();
  expect(tester.takeException(), isNull);
  await expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('goldens/$name.png'),
  );
}

void main() {
  const explanation = 'permissions_explanationPrecedesTheFirstSystemRequest';
  for (final (scenario, scans, platform, dark, scale) in [
    ('explanation', true, TargetPlatform.android, false, 1.0),
    ('explanation_dark', true, TargetPlatform.android, true, 1.0),
    ('explanation_largestFont', true, TargetPlatform.android, false, 2.0),
    ('explanationNoScans_ios', false, TargetPlatform.iOS, false, 1.0),
  ]) {
    testWidgets('${explanation}_${scenario}Golden', (tester) async {
      await _golden(
        tester,
        CameraExplanationView(scans: scans, onContinue: () {}),
        scenario,
        platform: platform,
        dark: dark,
        textScale: scale,
      );
    });
  }

  for (final dialog in CameraDialog.values) {
    for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
      for (final (suffix, dark, scale) in [
        ('', false, 1.0),
        if (dialog == CameraDialog.settings) ('_dark', true, 1.0),
        if (dialog == CameraDialog.settings) ('_largestFont', false, 2.0),
      ]) {
        final name = '${dialog.name}_${platform.name}$suffix';
        testWidgets(
          'permissions_deniedPermissionOffersAWayToSettings_${name}Golden',
          (tester) async {
            await _golden(
              tester,
              ColoredBox(
                color: const Color(0x80020203),
                child: CameraDialogView(
                  dialog: dialog,
                  onDismiss: () {},
                  onOpenSettings: () {},
                ),
              ),
              name,
              platform: platform,
              dark: dark,
              textScale: scale,
            );
          },
        );
      }
    }
  }
}
