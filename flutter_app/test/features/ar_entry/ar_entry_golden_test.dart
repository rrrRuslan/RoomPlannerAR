import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/ar_entry/domain/ar_entry_state.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_entry_overlay.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

Future<void> _golden(
  WidgetTester tester,
  ArEntryState state,
  String name, {
  TargetPlatform platform = TargetPlatform.android,
  bool dark = false,
  double textScale = 1,
}) async {
  debugDefaultTargetPlatformOverride = platform;
  tester.view.physicalSize = const Size(390 * 2, 844 * 2);
  tester.view.devicePixelRatio = 2;
  tester.platformDispatcher.textScaleFactorTestValue = textScale;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
  await tester.pumpWidget(
    ProviderScope(
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: dark ? AppTheme.dark() : AppTheme.light(),
        supportedLocales: AppLocalizations.supportedLocales,
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        home: ArEntryOverlay(
          state: state,
          onCancel: () {},
          onRetry: () {},
          onContinue: () {},
          onOpenSettings: () {},
          onGotIt: () {},
        ),
      ),
    ),
  );
  // A retry spins for ever.
  await tester.pump(const Duration(milliseconds: 300));
  expect(tester.takeException(), isNull);
  await expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('goldens/$name.png'),
  );
  debugDefaultTargetPlatformOverride = null;
}

void main() {
  const detection = 'deviceSupport_onDeviceArSupportDetection';
  const services = 'deviceSupport_arcoreServicesInstallAndUpdateOnAndroid';
  const device = 'deviceSupport_unsupportedDeviceState';
  for (final (requirement, scenario, state) in [
    for (final reason in ArBlock.values)
      (
        switch (reason) {
          ArBlock.offline || ArBlock.checkFailed => detection,
          ArBlock.servicesOffline || ArBlock.servicesFailed => services,
          ArBlock.unsupported => device,
        },
        reason.name,
        ArEntryState.blocked(reason),
      ),
    (
      detection,
      'retrying',
      const ArEntryState.blocked(ArBlock.offline, retrying: true),
    ),
    (services, 'servicesDeclined', const ArEntryState.servicesDeclined()),
  ]) {
    testWidgets('${requirement}_${scenario}Golden', (tester) async {
      await _golden(tester, state, scenario);
    });
  }

  for (final (scenario, dark, scale) in [
    ('unsupported_dark', true, 1.0),
    ('unsupported_largestFont', false, 2.0),
  ]) {
    testWidgets('${device}_${scenario}Golden', (tester) async {
      await _golden(
        tester,
        const ArEntryState.blocked(ArBlock.unsupported),
        scenario,
        dark: dark,
        textScale: scale,
      );
    });
  }

  const warning = 'onboarding_lowerAccuracyWarningBeforeTheFirstArSession';
  for (final (scenario, platform, dark, scale) in [
    ('warning_android', TargetPlatform.android, false, 1.0),
    ('warning_ios', TargetPlatform.iOS, false, 1.0),
    ('warning_dark', TargetPlatform.android, true, 1.0),
    ('warning_largestFont', TargetPlatform.android, false, 2.0),
  ]) {
    testWidgets('${warning}_${scenario}Golden', (tester) async {
      await _golden(
        tester,
        const ArEntryState.lowerAccuracyWarning(),
        scenario,
        platform: platform,
        dark: dark,
        textScale: scale,
      );
    });
  }
}
