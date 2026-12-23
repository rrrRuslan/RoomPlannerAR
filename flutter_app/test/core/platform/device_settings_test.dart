import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';

void main() {
  const name = 'localization_localeAwareDateAndTimeFormatting';

  for (final platform in [TargetPlatform.iOS, TargetPlatform.android]) {
    testWidgets('${name}_settingsChangedWhileRunning_${platform.name}', (
      tester,
    ) async {
      debugDefaultTargetPlatformOverride = platform;
      // Flutter reports another region than the native side: the latter wins.
      tester.platformDispatcher.localesTestValue = const [Locale('en', 'GB')];
      addTearDown(tester.platformDispatcher.clearLocalesTestValue);
      var region = 'US';
      var use24 = false;
      final messenger = tester.binding.defaultBinaryMessenger;
      messenger.setMockMethodCallHandler(
        DeviceSettingsSource.channel,
        (_) async => {'region': region, 'use24HourFormat': use24},
      );
      addTearDown(
        () => messenger.setMockMethodCallHandler(
          DeviceSettingsSource.channel,
          null,
        ),
      );
      try {
        final container = ProviderContainer();
        addTearDown(container.dispose);
        container.listen(deviceFormattingProvider, (_, _) {});
        await tester.pump();
        expect(container.read(deviceFormattingProvider).localeName, 'en_US');

        region = 'DE';
        use24 = true;
        for (final state in [
          AppLifecycleState.inactive,
          AppLifecycleState.resumed,
        ]) {
          tester.binding.handleAppLifecycleStateChanged(state);
          await tester.pump();
        }
        final formats = container.read(deviceFormattingProvider);
        expect(formats.localeName, 'en_DE');
        expect(formats.use24HourFormat, isTrue);
      } finally {
        debugDefaultTargetPlatformOverride = null;
      }
    });
  }

  for (final platform in [TargetPlatform.iOS, TargetPlatform.android]) {
    for (final (scenario, region) in [
      ('regionWithoutEnglishData', 'UA'),
      ('unknownRegion', ''),
    ]) {
      testWidgets('${name}_${scenario}_${platform.name}', (tester) async {
        debugDefaultTargetPlatformOverride = platform;
        // The native region wins over the one Flutter reports.
        tester.platformDispatcher.localesTestValue = const [Locale('en', 'US')];
        addTearDown(tester.platformDispatcher.clearLocalesTestValue);
        final messenger = tester.binding.defaultBinaryMessenger;
        messenger.setMockMethodCallHandler(
          DeviceSettingsSource.channel,
          (_) async => {'region': region, 'use24HourFormat': false},
        );
        addTearDown(
          () => messenger.setMockMethodCallHandler(
            DeviceSettingsSource.channel,
            null,
          ),
        );
        try {
          final container = ProviderContainer();
          addTearDown(container.dispose);
          container.listen(deviceFormattingProvider, (_, _) {});
          await tester.pump();
          final formats = container.read(deviceFormattingProvider);
          expect(formats.localeName, 'en_001');
          expect(formats.formatNumber(3.25), '3.25');
          expect(
            formats.formatTime(DateTime(2026, 12, 12, 15, 5)),
            contains('pm'),
          );
        } finally {
          debugDefaultTargetPlatformOverride = null;
        }
      });
    }
  }

  testWidgets('${name}_withoutNativeSideUsesTheFlutterSettings', (
    tester,
  ) async {
    tester.platformDispatcher.localesTestValue = const [Locale('uk', 'DE')];
    tester.platformDispatcher.alwaysUse24HourFormatTestValue = true;
    addTearDown(tester.platformDispatcher.clearAllTestValues);
    final container = ProviderContainer();
    addTearDown(container.dispose);
    container.listen(deviceFormattingProvider, (_, _) {});
    await tester.pump();
    final formats = container.read(deviceFormattingProvider);
    expect(formats.localeName, 'en_DE');
    expect(formats.use24HourFormat, isTrue);
  });
}
