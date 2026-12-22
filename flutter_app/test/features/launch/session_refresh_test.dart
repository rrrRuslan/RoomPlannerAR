import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_view.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';
import 'package:room_planner_ar/features/launch/presentation/blocking_deferral.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

import '../../support/launch_app.dart';
import '../../support/launch_fixtures.dart';

Finder get _main => find.text('MAIN SCREEN');
Finder get _forced => find.text('Update required');
Finder get _spinner => find.byType(CircularProgressIndicator);

Map<String, dynamic> _ios({String? min, String? recommended}) =>
    clientConfigJson(flutterIosMin: min, flutterIosRecommended: recommended);

LaunchSnapshot _snapshot(LaunchApp app) =>
    app.container!.read(launchLoaderProvider);

BlockingDeferral _deferral(LaunchApp app) =>
    app.container!.read(blockingDeferralProvider.notifier);

/// Offline start on a warm cache ends on the main screen; then the
/// connection returns and the background attempt gets [fresh].
Future<LaunchApp> _sessionOnCache(
  WidgetTester tester, {
  required Map<String, dynamic> cached,
  required Map<String, dynamic> fresh,
  String installed = '2.0.5',
}) async {
  final app = LaunchApp(
    online: false,
    installedVersion: installed,
    prefs: MemoryLaunchPrefs(firstLaunchDone: true),
    cache: warmCache(cached),
    remote: remoteWith(fresh),
  );
  await startRepeatLaunch(tester, app);
  await tester.pumpAndSettle();
  expect(_main, findsOneWidget);
  return app;
}

void main() {
  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_refreshAfterConnectionReturnsRunsOnceInTheBackground',
    (tester) async {
      final app = await _sessionOnCache(
        tester,
        cached: _ios(),
        fresh: _ios(min: '1.0.0'),
      );
      expect(app.remote.requests, isEmpty);
      app.source.set(online: true);
      await tester.pump();
      // No loading screen: the main screen stays under the refresh.
      expect(_spinner, findsNothing);
      expect(_main, findsOneWidget);
      await tester.pumpAndSettle();
      expect(app.remote.requests, hasLength(5));
      for (final part in LaunchPart.values) {
        expect(_snapshot(app).part(part).freshness, PartFreshness.fresh);
      }
      // The cache was refreshed with the new data.
      expect(app.cache.writes, 5);
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_catalogAppearsAfterContinueOffline',
    (tester) async {
      final app = LaunchApp(
        online: false,
        prefs: MemoryLaunchPrefs(firstLaunchDone: true),
      );
      await startRepeatLaunch(tester, app);
      expect(find.text('No internet connection'), findsOneWidget);
      await tester.tap(find.text('Continue'));
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
      expect(_snapshot(app).hasCatalog, isFalse);
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(_snapshot(app).hasCatalog, isTrue);
      expect(_main, findsOneWidget); // no restart, no screen change
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_refreshFailsKeepsCachedDataWithoutAnError',
    (tester) async {
      final app = await _sessionOnCache(tester, cached: _ios(), fresh: _ios());
      app.remote.responder = (part, etag) async => const RemoteStatus(500);
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
      expect(find.text('Something went wrong'), findsNothing);
      expect(_snapshot(app).hasCatalog, isTrue);
      // No second automatic attempt in this session.
      final requests = app.remote.requests.length;
      app.source.set(online: false);
      await tester.pump();
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(app.remote.requests, hasLength(requests));
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_noRefreshAfterAServerErrorLaunch',
    (tester) async {
      final app = LaunchApp(
        prefs: MemoryLaunchPrefs(firstLaunchDone: true),
        cache: warmCache(_ios()),
        remote: FakeLaunchRemote()
          ..responder = (part, etag) async => const RemoteStatus(503),
      );
      await startRepeatLaunch(tester, app);
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
      app.remote.responder = null;
      app.source.set(online: false);
      await tester.pump();
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(app.remote.requests, hasLength(5)); // only the launch attempt
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateDuringARegularScreen',
    (tester) async {
      final app = await _sessionOnCache(
        tester,
        cached: _ios(),
        fresh: _ios(min: '2.1.0'),
      );
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(_forced, findsOneWidget);
      // The screen below is not reachable by touch.
      await tester.tap(
        find.byKey(const Key('mainButton')),
        warnIfMissed: false,
      );
      expect(app.mainTaps, 0);
    },
  );

  testWidgets(
    'appLaunch_forcedUpdateBlocksTheApp_bannerIgnoresTheTopBarOfTheCoveredScreen',
    (tester) async {
      final app = await _sessionOnCache(
        tester,
        cached: _ios(),
        fresh: _ios(min: '3.0.0'),
      );
      // The covered screen has a 56 dp top bar, like the gallery.
      app.container!
          .read(bannerInsetStackProvider.notifier)
          .publish(
            'covered screen',
            const BannerInsetData(extent: kToolbarHeight),
            current: true,
          );
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(_forced, findsOneWidget);
      app.source.set(online: false);
      await tester.pump(const Duration(seconds: 5));
      await tester.pumpAndSettle();
      final banner = find.byType(ConnectivityBannerView);
      expect(banner, findsOneWidget);
      expect(tester.getTopLeft(banner).dy, 8);
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateCannotBeBypassedWithBack',
    (tester) async {
      final app = await _sessionOnCache(
        tester,
        cached: _ios(),
        fresh: _ios(min: '2.1.0'),
      );
      unawaited(app.router.push('/second'));
      await tester.pumpAndSettle();
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(_forced, findsOneWidget);
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      expect(_forced, findsOneWidget);
      expect(find.text('SECOND SCREEN', skipOffstage: false), findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateIsDeferredDuringAnArSession',
    (tester) async {
      final app = await _sessionOnCache(
        tester,
        cached: _ios(),
        fresh: _ios(min: '2.1.0'),
      );
      final hold = _deferral(app).acquire(DeferralReason.arSession);
      app.source.set(online: true);
      await tester.pumpAndSettle();
      // The session is not interrupted.
      expect(_forced, findsNothing);
      await tester.tap(find.byKey(const Key('mainButton')));
      expect(app.mainTaps, 1);
      // The result was saved (or discarded): the screen shows at once.
      hold.release();
      await tester.pump();
      expect(_forced, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateIsDeferredDuringDesignEditing',
    (tester) async {
      final app = await _sessionOnCache(
        tester,
        cached: _ios(),
        fresh: _ios(min: '2.1.0'),
      );
      final editing = _deferral(app).acquire(DeferralReason.designEditing);
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(_forced, findsNothing);
      editing.release();
      await tester.pump();
      expect(_forced, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateIsDeferredInTheCatalogOpenedFromTheEditor',
    (tester) async {
      final app = await _sessionOnCache(
        tester,
        cached: _ios(),
        fresh: _ios(min: '2.1.0'),
      );
      // Editor open, catalog opened over it.
      final editing = _deferral(app).acquire(DeferralReason.designEditing);
      final catalog = _deferral(app).acquire(DeferralReason.catalogFromEditor);
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(_forced, findsNothing);
      // Back in the editor: still editing, still no blocking screen.
      catalog.release();
      await tester.pump();
      expect(_forced, findsNothing);
      // Leaving the editor: now.
      editing.release();
      await tester.pump();
      expect(_forced, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_noSoftUpdateMidSession',
    (tester) async {
      final app = await _sessionOnCache(
        tester,
        cached: _ios(),
        fresh: _ios(min: '2.0.0', recommended: '2.5.0'),
      );
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(find.text('Update available'), findsNothing);
      expect(_forced, findsNothing);
      expect(_main, findsOneWidget);
      expect(app.prefs.later, isNull);
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_loadedForcedConfigurationBlocksEvenBeforeAnyDeferralIsKnown',
    (tester) async {
      // Without any feature reporting "busy" the default is to show at once.
      final app = await _sessionOnCache(
        tester,
        cached: _ios(),
        fresh: _ios(min: '9.0.0'),
      );
      expect(app.container!.read(blockingDeferralProvider), isEmpty);
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(_forced, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_deferralsOfTwoOwnersWithTheSameReasonDoNotReleaseEachOther',
    (tester) async {
      final app = await _sessionOnCache(
        tester,
        cached: _ios(),
        fresh: _ios(min: '2.1.0'),
      );
      final first = _deferral(app).acquire(DeferralReason.arSession);
      final second = _deferral(app).acquire(DeferralReason.arSession);
      app.source.set(online: true);
      await tester.pumpAndSettle();
      first.release();
      first.release(); // twice is harmless
      await tester.pump();
      expect(_forced, findsNothing, reason: 'the second owner still holds');
      second.release();
      await tester.pump();
      expect(_forced, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_screensUnderTheBlockingScreenAreOutOfFocus',
    (tester) async {
      final app = await _sessionOnCache(
        tester,
        cached: _ios(),
        fresh: _ios(min: '2.1.0'),
      );
      // The button of the screen below, by the nearest focus node.
      FocusNode buttonNode() =>
          Focus.of(tester.element(find.text('Main action')));
      expect(buttonNode().canRequestFocus, isTrue);
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(_forced, findsOneWidget);
      expect(buttonNode().canRequestFocus, isFalse);
      buttonNode().requestFocus();
      await tester.pump();
      expect(buttonNode().hasPrimaryFocus, isFalse);
    },
  );
}
