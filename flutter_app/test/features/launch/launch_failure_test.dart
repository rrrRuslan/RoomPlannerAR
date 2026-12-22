import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loading_view.dart';

import '../../support/fake_connectivity.dart';
import '../../support/launch_app.dart';
import '../../support/launch_fixtures.dart';

Finder get _main => find.text('MAIN SCREEN');
Finder get _retry => find.text('Retry');
Finder get _continue => find.text('Continue');
Finder get _errorTitle => find.text('Something went wrong');
Finder get _offlineTitle => find.text('No internet connection');
Finder get _spinner => find.byType(CircularProgressIndicator);

LaunchApp _app({
  bool online = true,
  MemoryLaunchCache? cache,
  FakeLaunchRemote? remote,
  bool firstLaunchDone = true,
}) => LaunchApp(
  online: online,
  cache: cache,
  remote: remote,
  prefs: MemoryLaunchPrefs(firstLaunchDone: firstLaunchDone),
);

/// Repeat launch: skip the (fallback) splash by a tap.
Future<void> _start(WidgetTester tester, LaunchApp app) async {
  phoneSurface(tester);
  await app.pump(tester);
  await tester.pump(const Duration(milliseconds: 100));
  await tester.tapAt(const Offset(195, 400));
  await tester.pump();
  await tester.pump(const Duration(milliseconds: 50));
}

/// First launch: the (fallback) splash cannot be skipped; frames until its end.
Future<void> _waitForSplash(WidgetTester tester) async {
  for (var i = 0; i < 25; i++) {
    await tester.pump(const Duration(milliseconds: 100));
  }
}

FakeLaunchRemote _failing([RemoteResult? result]) =>
    FakeLaunchRemote()
      ..responder = (part, etag) async => result ?? const RemoteStatus(500);

void main() {
  testWidgets(
    'appLaunch_launchErrorStateWithoutCachedCatalog_serverErrorOnFirstLaunch',
    (tester) async {
      final app = _app(remote: _failing(), firstLaunchDone: false);
      phoneSurface(tester);
      await app.pump(tester);
      // First launch: the splash cannot be skipped; wait for its end.
      await _waitForSplash(tester);
      expect(_errorTitle, findsOneWidget);
      expect(
        find.text(
          'We could not load the app content. You can try again or continue without it.',
        ),
        findsOneWidget,
      );
      expect(_retry, findsOneWidget);
      expect(_continue, findsOneWidget);
      expect(_main, findsNothing);
    },
  );

  testWidgets(
    'appLaunch_launchErrorStateWithoutCachedCatalog_noAutomaticRetryOnServerError',
    (tester) async {
      final app = _app(remote: _failing());
      await _start(tester, app);
      expect(_errorTitle, findsOneWidget);
      await tester.pump(const Duration(minutes: 3));
      app.source.set(online: false);
      await tester.pump();
      app.source.set(online: true);
      await tester.pump(const Duration(seconds: 1));
      expect(app.remote.requests, hasLength(5));
      expect(_errorTitle, findsOneWidget);
    },
  );

  testWidgets('appLaunch_launchErrorStateWithoutCachedCatalog_retrySucceeds', (
    tester,
  ) async {
    final app = _app(remote: _failing());
    await _start(tester, app);
    final gate = Completer<void>();
    app.remote.responder = (part, etag) async {
      await gate.future;
      return RemoteOk(validBodies()[part]!, null);
    };
    await tester.tap(_retry);
    await tester.pump();
    // The loading indicator shows during the retry, with no buttons.
    expect(_spinner, findsOneWidget);
    expect(_retry, findsNothing);
    gate.complete();
    await tester.pumpAndSettle();
    expect(_main, findsOneWidget);
  });

  testWidgets(
    'appLaunch_launchErrorStateWithoutCachedCatalog_retryFailsAgainShowsTheErrorAndKeepsButtons',
    (tester) async {
      final app = _app(remote: _failing());
      await _start(tester, app);
      await tester.tap(_retry);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));
      expect(_errorTitle, findsOneWidget);
      expect(_retry, findsOneWidget);
      expect(_continue, findsOneWidget);
      await tester.tap(_retry);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));
      expect(_errorTitle, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_launchErrorStateWithoutCachedCatalog_continueWithoutCatalogOpensMain',
    (tester) async {
      final app = _app(remote: _failing());
      await _start(tester, app);
      await tester.tap(_continue);
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_launchErrorStateWithoutCachedCatalog_retryWithoutConnectionShowsOfflineState',
    (tester) async {
      final app = _app(remote: _failing());
      await _start(tester, app);
      app.source.set(online: false);
      await tester.pump();
      await tester.tap(_retry);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));
      expect(_offlineTitle, findsOneWidget);
      expect(_errorTitle, findsNothing);
    },
  );

  testWidgets(
    'appLaunch_launchErrorStateWithoutCachedCatalog_timeoutWithoutCacheShowsTheErrorState',
    (tester) async {
      final app = _app(
        remote: FakeLaunchRemote()
          ..responder = (part, etag) => Completer<RemoteResult>().future,
      );
      await _start(tester, app);
      expect(_spinner, findsOneWidget);
      await app.advance(tester, const Duration(seconds: 10));
      await tester.pump(const Duration(milliseconds: 50));
      expect(_errorTitle, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_timeoutDuringTheFirstLaunchSplashGoesStraightToTheErrorState',
    (tester) async {
      final app = LaunchApp(
        composition: await loadSplashComposition(tester),
        remote: FakeLaunchRemote()
          ..responder = (part, etag) => Completer<RemoteResult>().future,
      );
      phoneSurface(tester);
      await app.pump(tester);
      await app.advance(tester, const Duration(seconds: 6));
      await app.advance(tester, const Duration(seconds: 4)); // 10 s, splash on
      expect(_errorTitle, findsNothing);
      await tester.pump(const Duration(milliseconds: 100));
      await tester.pumpAndSettle();
      // The animation was never cut; the loading screen never showed.
      expect(_errorTitle, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_timeoutFallsBackToCachedDataAndOpensMain',
    (tester) async {
      final app = _app(
        cache: MemoryLaunchCache({
          for (final e in validBodies().entries) e.key: storedPart(e.value),
        }),
        remote: FakeLaunchRemote()
          ..responder = (part, etag) => Completer<RemoteResult>().future,
      );
      await _start(tester, app);
      await app.advance(tester, const Duration(seconds: 10));
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
      expect(_errorTitle, findsNothing);
    },
  );

  testWidgets(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_firstLaunchWithoutNetwork',
    (tester) async {
      final app = _app(online: false, firstLaunchDone: false);
      phoneSurface(tester);
      await app.pump(tester);
      await _waitForSplash(tester);
      expect(_offlineTitle, findsOneWidget);
      expect(
        find.text(
          'Internet connection is required to load models and guides. You can continue without them.',
        ),
        findsOneWidget,
      );
      expect(_retry, findsOneWidget);
      expect(_continue, findsOneWidget);
      expect(app.remote.requests, isEmpty);
    },
  );

  testWidgets(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_networkReturnsRetriesOnceWithLoadingState',
    (tester) async {
      final gate = Completer<RemoteResult>();
      final app = _app(online: false);
      await _start(tester, app);
      expect(_offlineTitle, findsOneWidget);
      app.remote.responder = (part, etag) => gate.future;
      app.source.set(online: true);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));
      expect(_spinner, findsOneWidget);
      app.remote.responder = null;
      gate.complete(const RemoteStatus(500));
      // (the five requests of the retry finish with the shared answer)
      await tester.pumpAndSettle();
      expect(app.remote.requests, hasLength(5));
    },
  );

  testWidgets(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_networkReturnsAndLoadSucceeds',
    (tester) async {
      final app = _app(online: false);
      await _start(tester, app);
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_automaticRetryFailsWithServerErrorShowsTheErrorState',
    (tester) async {
      final app = _app(online: false);
      await _start(tester, app);
      app.remote.responder = (part, etag) async => const RemoteStatus(503);
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(_errorTitle, findsOneWidget);
      expect(_continue, findsOneWidget);
      final requests = app.remote.requests.length;
      // Later restores do not start more attempts.
      app.source.set(online: false);
      await tester.pump();
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(app.remote.requests, hasLength(requests));
    },
  );

  testWidgets(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_retryWhileStillOfflineStaysWithFeedback',
    (tester) async {
      final app = _app(online: false);
      await _start(tester, app);
      await tester.tap(_retry);
      await tester.pump();
      expect(_offlineTitle, findsOneWidget);
      // Feedback: a spinner in the button and a snackbar.
      expect(_spinner, findsOneWidget);
      expect(
        find.text('Internet connection is still unavailable'),
        findsOneWidget,
      );
      await tester.pump(const Duration(milliseconds: 700));
      expect(_spinner, findsNothing);
      expect(_retry, findsOneWidget);
      expect(_offlineTitle, findsOneWidget);
      expect(_errorTitle, findsNothing);
      expect(app.remote.requests, isEmpty);
      // The loading screen never flashes while there is no connection.
      expect(find.byType(LaunchLoadingView), findsNothing);
      await tester.pump(const Duration(seconds: 5));
    },
  );

  testWidgets(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_continueOfflineOpensMain',
    (tester) async {
      final app = _app(online: false);
      await _start(tester, app);
      await tester.tap(_continue);
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_launchDataCache_offlineLaunchWithCacheGoesStraightToMain',
    (tester) async {
      final app = _app(
        online: false,
        cache: MemoryLaunchCache({
          for (final e in validBodies().entries) e.key: storedPart(e.value),
        }),
      );
      await _start(tester, app);
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
      expect(_offlineTitle, findsNothing);
    },
  );

  testWidgets(
    'appLaunch_androidBackOnLaunchScreens_backOnTheLaunchErrorScreen',
    (tester) async {
      final app = _app(remote: _failing());
      await _start(tester, app);
      await tester.binding.handlePopRoute();
      await tester.pump();
      expect(app.minimizer.calls, 1);
      // The same state with both buttons after the return.
      expect(_errorTitle, findsOneWidget);
      expect(_retry, findsOneWidget);
      expect(_continue, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_androidBackOnLaunchScreens_backOnTheLaunchOfflineScreen',
    (tester) async {
      final app = _app(online: false);
      await _start(tester, app);
      await tester.binding.handlePopRoute();
      await tester.pump();
      expect(app.minimizer.calls, 1);
      expect(_offlineTitle, findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_launchErrorStateWithoutCachedCatalog_noAutomaticRetryWhenOtherPartsFailedOffline',
    (tester) async {
      final gates = {
        for (final part in LaunchPart.values) part: Completer<RemoteResult>(),
      };
      final app = _app(
        remote: FakeLaunchRemote()
          ..responder = (part, etag) => gates[part]!.future,
      );
      await _start(tester, app);
      for (final part in [
        LaunchPart.clientConfig,
        LaunchPart.models,
        LaunchPart.tags,
      ]) {
        gates[part]!.complete(RemoteOk(validBodies()[part]!, '"v"'));
      }
      // The guide fails while the connection is gone; it returns and the
      // catalog then fails with a server error.
      app.source.set(online: false);
      await tester.pump(const Duration(milliseconds: 50));
      gates[LaunchPart.guide]!.complete(const RemoteNetworkError());
      await tester.pump(const Duration(milliseconds: 50));
      app.source.set(online: true);
      await tester.pump(const Duration(milliseconds: 50));
      gates[LaunchPart.menu]!.complete(const RemoteStatus(500));
      await tester.pump(const Duration(milliseconds: 300));
      expect(_errorTitle, findsOneWidget);
      expect(app.remote.requests, hasLength(5));

      // The same after "Continue": the connection coming and going starts
      // no attempt.
      await tester.tap(_continue);
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
      app.source.set(online: false);
      await tester.pump(const Duration(milliseconds: 100));
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(app.remote.requests, hasLength(5));
    },
  );

  testWidgets(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_connectionReturnsWhileMinimisedGivesExactlyOneAutomaticAttempt',
    (tester) async {
      final app = _app(online: false);
      await _start(tester, app);
      expect(_offlineTitle, findsOneWidget);
      expect(app.remote.requests, isEmpty);
      // The app is minimised from the offline screen; the connection returns
      // there, and nothing is delivered to the app (as in the background).
      goToBackground(tester);
      await tester.pump();
      app.source.setSilently(online: true);
      app.source.set(online: true);
      await tester.pump(const Duration(seconds: 3));
      expect(
        app.remote.requests,
        isEmpty,
        reason: 'no attempt while the app is in the background',
      );
      // Back in the foreground: exactly one attempt of the five parts.
      goToForeground(tester);
      await tester.pumpAndSettle();
      expect(app.remote.requests, hasLength(5));
      for (final part in LaunchPart.values) {
        expect(app.remote.count(part), 1, reason: part.name);
      }
      expect(_main, findsOneWidget);
      // And the registry is empty: no second attempt later.
      app.source.set(online: false);
      await tester.pump(const Duration(milliseconds: 100));
      app.source.set(online: true);
      await tester.pumpAndSettle();
      expect(app.remote.requests, hasLength(5));
    },
  );
}
