import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_overlay.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_failure_views.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';
import '../../support/launch_app.dart';

Future<void> _show(
  WidgetTester tester,
  Widget view, {
  ThemeMode mode = ThemeMode.light,
  double textScale = 1,
  bool offline = false,
}) async {
  phoneSurface(tester, textScale: textScale);
  final source = FakeConnectivitySource(online: !offline);
  await tester.pumpWidget(
    ProviderScope(
      overrides: [connectivitySourceProvider.overrideWithValue(source)],
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: AppTheme.light(),
        darkTheme: AppTheme.dark(),
        themeMode: mode,
        supportedLocales: AppLocalizations.supportedLocales,
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        builder: (context, child) =>
            ConnectivityBannerOverlay(child: child ?? const SizedBox.shrink()),
        home: Scaffold(body: view),
      ),
    ),
  );
  await tester.pump();
  // The Lost banner shows after 2 s without connection; a frame later the
  // content has moved below it.
  await tester.pump(const Duration(seconds: 3));
  for (var i = 0; i < 5; i++) {
    await tester.pump(const Duration(milliseconds: 100));
  }
}

void main() {
  for (final mode in [ThemeMode.light, ThemeMode.dark]) {
    testWidgets(
      'appLaunch_launchErrorStateWithoutCachedCatalog_golden_${mode.name}',
      (tester) async {
        await _show(tester, const LaunchErrorView(), mode: mode);
        await expectLater(
          find.byType(Scaffold),
          matchesGoldenFile('goldens/launch_error_${mode.name}.png'),
        );
      },
    );

    testWidgets(
      'appLaunch_launchOfflineStateWithoutCachedCatalog_golden_${mode.name}',
      (tester) async {
        await _show(tester, const LaunchOfflineView(), mode: mode);
        await expectLater(
          find.byType(Scaffold),
          matchesGoldenFile('goldens/launch_offline_${mode.name}.png'),
        );
      },
    );
  }

  testWidgets(
    'appLaunch_launchScreensSupportLargeText_goldenErrorLargestFont',
    (tester) async {
      await _show(tester, const LaunchErrorView(), textScale: 2);
      await expectLater(
        find.byType(Scaffold),
        matchesGoldenFile('goldens/launch_error_largestFont.png'),
      );
      // Both actions are reachable by scrolling.
      await tester.scrollUntilVisible(
        find.text('Continue'),
        200,
        scrollable: find.byType(Scrollable).first,
      );
      expect(find.text('Continue'), findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_launchScreensSupportLargeText_goldenOfflineLargestFont',
    (tester) async {
      await _show(tester, const LaunchOfflineView(), textScale: 2);
      await expectLater(
        find.byType(Scaffold),
        matchesGoldenFile('goldens/launch_offline_largestFont.png'),
      );
    },
  );

  testWidgets(
    'appLaunch_launchScreensSupportLargeText_goldenOfflineWithLostBannerLargestFont',
    (tester) async {
      await _show(
        tester,
        const LaunchOfflineView(),
        textScale: 2,
        offline: true,
      );
      expect(find.text('Internet connection lost'), findsOneWidget);
      // The banner does not cover the icon or the title.
      final banner = tester.getRect(find.text('Internet connection lost'));
      final title = tester.getRect(find.text('No internet connection'));
      expect(title.top, greaterThan(banner.bottom));
      final icon = tester.getRect(find.byIcon(Icons.wifi_off).first);
      expect(icon.top, greaterThan(banner.bottom));
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/launch_offline_banner_largestFont.png'),
      );
    },
  );

  testWidgets(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_goldenRetryFeedback',
    (tester) async {
      await _show(tester, const LaunchOfflineView(), offline: true);
      await tester.tap(find.text('Retry'));
      await tester.pump(const Duration(milliseconds: 250));
      await expectLater(
        find.byType(Scaffold),
        matchesGoldenFile('goldens/launch_offline_retryFeedback.png'),
      );
      await tester.pump(const Duration(seconds: 5));
    },
  );
}
