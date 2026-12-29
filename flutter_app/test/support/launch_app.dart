import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:lottie/lottie.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/app/router.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/core/platform/app_minimizer.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/storage/local_flag.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/launch/data/update_platform.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_overlay.dart';
import 'package:room_planner_ar/features/consent/data/consent_store.dart';
import 'package:room_planner_ar/features/launch/data/launch_cache.dart';
import 'package:room_planner_ar/features/onboarding/data/onboarding_mark.dart';
import 'package:room_planner_ar/features/launch/data/launch_prefs.dart';
import 'package:room_planner_ar/features/launch/data/launch_providers.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_screen.dart';
import 'package:room_planner_ar/features/launch/presentation/splash_screen.dart';
import 'package:room_planner_ar/features/launch/presentation/update_gate.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import 'fake_connectivity.dart';
import 'fake_consent.dart';
import 'fake_flag.dart';
import 'launch_fixtures.dart';

/// Records opened store links; [canOpen] decides which succeed.
class FakeStoreLauncher implements StoreLauncher {
  final opened = <Uri>[];
  bool Function(Uri url) canOpen = (_) => true;

  @override
  Future<bool> open(Uri url) async {
    final ok = canOpen(url);
    if (ok) opened.add(url);
    return ok;
  }
}

class FakeMinimizer implements AppMinimizer {
  int calls = 0;

  @override
  Future<void> moveToBackground() async => calls++;
}

/// Loads the real splash animation (`null` = "cannot be played").
Future<LottieComposition> loadSplashComposition(WidgetTester tester) async {
  final bytes = File('assets/animations/transition.json').readAsBytesSync();
  return (await tester.runAsync(() => LottieComposition.fromBytes(bytes)))!;
}

/// Decodes the static last frame of the splash (needs the real event loop).
Future<void> precacheSplashFrame(WidgetTester tester, Finder host) async {
  final context = tester.element(host);
  await tester.runAsync(
    () => precacheImage(const AssetImage(splashLastFrameAsset), context),
  );
}

/// The whole launch route in a router, with fakes for everything outside.
class LaunchApp {
  LaunchApp({
    bool online = true,
    MemoryLaunchPrefs? prefs,
    MemoryLaunchCache? cache,
    FakeLaunchRemote? remote,
    this.composition,
    this.installedVersion = '1.0.0',
    this.platform = AppPlatform.ios,
    this.appStoreId = '1234567890',
    this.themeMode = ThemeMode.light,
    this.extraOverrides = const [],
    MemoryConsentStore? consent,
    MemoryFlag? onboarding,
  }) : consent = consent ?? MemoryConsentStore.answered(),
       onboarding = onboarding ?? MemoryFlag(value: true),
       source = FakeConnectivitySource(online: online),
       prefs = prefs ?? MemoryLaunchPrefs(),
       cache = cache ?? MemoryLaunchCache(),
       remote = remote ?? FakeLaunchRemote();

  final FakeConnectivitySource source;
  final MemoryLaunchPrefs prefs;
  final MemoryLaunchCache cache;
  final FakeLaunchRemote remote;
  final LottieComposition? composition;
  final String? installedVersion;
  final AppPlatform platform;
  final String appStoreId;
  final launcher = FakeStoreLauncher();
  final ThemeMode themeMode;
  final List<Override> extraOverrides;

  /// Answered and completed unless a test says otherwise.
  final MemoryConsentStore consent;
  final MemoryFlag onboarding;
  final minimizer = FakeMinimizer();
  Duration elapsed = Duration.zero;
  int mainTaps = 0;
  ProviderContainer? container;
  late final GoRouter router;

  Future<void> advance(WidgetTester tester, Duration by) async {
    elapsed += by;
    await tester.pump(by);
  }

  Future<void> pump(WidgetTester tester) async {
    router = GoRouter(
      initialLocation: AppRoutes.launch,
      routes: [
        GoRoute(
          path: AppRoutes.launch,
          builder: (context, state) => const LaunchScreen(),
        ),
        GoRoute(
          path: '/second',
          builder: (context, state) =>
              const Scaffold(body: Center(child: Text('SECOND SCREEN'))),
        ),
        GoRoute(
          path: AppRoutes.gallery,
          builder: (context, state) => Scaffold(
            body: Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const Text('MAIN SCREEN'),
                  ElevatedButton(
                    key: const Key('mainButton'),
                    onPressed: () => mainTaps++,
                    child: const Text('Main action'),
                  ),
                ],
              ),
            ),
          ),
        ),
      ],
    );
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          connectivitySourceProvider.overrideWithValue(source),
          launchCacheProvider.overrideWith((ref) async => cache as LaunchCache),
          launchPrefsProvider.overrideWith((ref) async => prefs as LaunchPrefs),
          launchRemoteProvider.overrideWithValue(remote as LaunchRemote),
          monotonicClockProvider.overrideWithValue(() => elapsed),
          consentStoreProvider.overrideWithValue(consent),
          onboardingMarkProvider.overrideWithValue(onboarding),
          appMinimizerProvider.overrideWithValue(minimizer),
          splashCompositionProvider.overrideWith((ref) async => composition),
          installedVersionProvider.overrideWith(
            (ref) async => installedVersion,
          ),
          appPlatformProvider.overrideWithValue(platform),
          configuredAppStoreIdProvider.overrideWithValue(appStoreId),
          storeLauncherProvider.overrideWithValue(launcher),
          ...extraOverrides,
        ],
        child: Consumer(
          builder: (context, ref, _) {
            container = ProviderScope.containerOf(context);
            ref.watch(reconnectRetryProvider);
            return MaterialApp.router(
              debugShowCheckedModeBanner: false,
              theme: AppTheme.light(),
              darkTheme: AppTheme.dark(),
              themeMode: themeMode,
              routerConfig: router,
              supportedLocales: AppLocalizations.supportedLocales,
              localizationsDelegates: AppLocalizations.localizationsDelegates,
              builder: (context, child) => ConnectivityBannerOverlay(
                child: UpdateGate(child: child ?? const SizedBox.shrink()),
              ),
            );
          },
        ),
      ),
    );
    await tester.pump();
  }
}

/// Phone-sized surface with the given text scale.
void phoneSurface(
  WidgetTester tester, {
  double textScale = 1,
  double width = 390,
  double height = 844,
}) {
  tester.view.physicalSize = Size(width * 2, height * 2);
  tester.view.devicePixelRatio = 2;
  tester.platformDispatcher.textScaleFactorTestValue = textScale;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
}

/// Fakes for tests that start the real `RoomPlannerApp` (which opens on the
/// launch route): no files, no network, no animation file.
List<Override> hermeticLaunchOverrides({
  MemoryConsentStore? consent,
  LocalFlag? onboarding,
  MemoryLaunchCache? cache,
  FakeLaunchRemote? remote,
}) => [
  launchCacheProvider.overrideWith(
    (ref) async => (cache ?? MemoryLaunchCache()) as LaunchCache,
  ),
  launchPrefsProvider.overrideWith(
    (ref) async => MemoryLaunchPrefs(firstLaunchDone: true) as LaunchPrefs,
  ),
  launchRemoteProvider.overrideWithValue(
    (remote ?? FakeLaunchRemote()) as LaunchRemote,
  ),
  splashCompositionProvider.overrideWith((ref) async => null),
  installedVersionProvider.overrideWith((ref) async => '1.0.0'),
  consentStoreProvider.overrideWithValue(
    consent ?? MemoryConsentStore.answered(),
  ),
  onboardingMarkProvider.overrideWithValue(
    onboarding ?? MemoryFlag(value: true),
  ),
];

/// Repeat launch with the fallback splash: a tap skips it, then a few frames
/// let the loaded data and the next stage appear.
Future<void> startRepeatLaunch(WidgetTester tester, LaunchApp app) async {
  phoneSurface(tester);
  await app.pump(tester);
  await tester.pump(const Duration(milliseconds: 100));
  await tester.tapAt(const Offset(195, 400));
  await tester.pump();
  await tester.pump(const Duration(milliseconds: 50));
}

/// A warm cache holding every part, with the given client configuration.
MemoryLaunchCache warmCache(Map<String, dynamic> clientConfig) {
  final bodies = validBodies(clientConfig: clientConfig);
  return MemoryLaunchCache({
    for (final e in bodies.entries) e.key: storedPart(e.value),
  });
}

FakeLaunchRemote remoteWith(Map<String, dynamic> clientConfig) =>
    FakeLaunchRemote(bodies: validBodies(clientConfig: clientConfig));
