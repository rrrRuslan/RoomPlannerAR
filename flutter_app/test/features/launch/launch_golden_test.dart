import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loading_view.dart';
import 'package:room_planner_ar/features/launch/presentation/splash_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/launch_app.dart';

Widget _app(Widget child, {ThemeMode mode = ThemeMode.light}) => MaterialApp(
  debugShowCheckedModeBanner: false,
  theme: AppTheme.light(),
  darkTheme: AppTheme.dark(),
  themeMode: mode,
  supportedLocales: AppLocalizations.supportedLocales,
  localizationsDelegates: AppLocalizations.localizationsDelegates,
  home: Scaffold(body: child),
);

void main() {
  testWidgets('appLaunch_brandedSplashOnColdStart_goldenLastFrame', (
    tester,
  ) async {
    phoneSurface(tester);
    final composition = await loadSplashComposition(tester);
    await tester.pumpWidget(
      _app(
        SplashView(
          composition: composition,
          firstLaunch: true,
          onFinished: ({required played}) {},
        ),
      ),
    );
    await tester.pump(const Duration(milliseconds: 5900));
    await expectLater(
      find.byType(SplashView),
      matchesGoldenFile('goldens/splash_lastFrame.png'),
    );
    await tester.pump(const Duration(seconds: 1));
  });

  testWidgets('appLaunch_brandedSplashOnColdStart_goldenStaticFallback', (
    tester,
  ) async {
    phoneSurface(tester);
    await tester.pumpWidget(
      _app(
        SplashView(
          composition: null,
          firstLaunch: true,
          onFinished: ({required played}) {},
        ),
      ),
    );
    await precacheSplashFrame(tester, find.byType(SplashView));
    await tester.pump(const Duration(milliseconds: 100));
    await expectLater(
      find.byType(SplashView),
      matchesGoldenFile('goldens/splash_staticFallback.png'),
    );
    await tester.pump(const Duration(seconds: 2));
  });

  testWidgets('appLaunch_brandedSplashOnColdStart_goldenReduceMotionHold', (
    tester,
  ) async {
    phoneSurface(tester);
    tester.platformDispatcher.accessibilityFeaturesTestValue =
        const FakeAccessibilityFeatures(disableAnimations: true);
    addTearDown(tester.platformDispatcher.clearAccessibilityFeaturesTestValue);
    await tester.pumpWidget(
      _app(
        SplashView(
          composition: await loadSplashComposition(tester),
          firstLaunch: true,
          onFinished: ({required played}) {},
        ),
      ),
    );
    await precacheSplashFrame(tester, find.byType(SplashView));
    await tester.pump(const Duration(milliseconds: 1250));
    // The same picture as the static fallback: one screen for both cases.
    await expectLater(
      find.byType(SplashView),
      matchesGoldenFile('goldens/splash_staticFallback.png'),
    );
    await tester.pump(const Duration(seconds: 2));
  });

  for (final mode in [ThemeMode.light, ThemeMode.dark]) {
    testWidgets('appLaunch_launchLoadingState_golden_${mode.name}', (
      tester,
    ) async {
      phoneSurface(tester);
      await tester.pumpWidget(_app(const LaunchLoadingView(), mode: mode));
      await tester.pump(const Duration(milliseconds: 100));
      await expectLater(
        find.byType(LaunchLoadingView),
        matchesGoldenFile('goldens/loading_${mode.name}.png'),
      );
    });
  }
}
