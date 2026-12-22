import 'dart:async';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/launch/data/launch_cache.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

import '../../support/fake_connectivity.dart';
import '../../support/launch_fixtures.dart';
import '../../support/launch_harness.dart';

LaunchSnapshot _snap(LaunchHarness h) => h.container.read(launchLoaderProvider);
LaunchLoader _loader(LaunchHarness h) =>
    h.container.read(launchLoaderProvider.notifier);

MemoryLaunchCache _cacheWith(Map<LaunchPart, Uint8List> bodies) =>
    MemoryLaunchCache({
      for (final e in bodies.entries)
        e.key: CachedPart(body: e.value, etag: '"cached-${e.key.name}"'),
    });

Future<void> _settle(WidgetTester tester) async {
  for (var i = 0; i < 5; i++) {
    await tester.pump(const Duration(milliseconds: 10));
  }
}

void main() {
  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_everyOperationCalledOncePerAttempt',
    (tester) async {
      final h = LaunchHarness();
      unawaited(_loader(h).start());
      await _settle(tester);
      for (final part in LaunchPart.values) {
        expect(h.remote.count(part), 1, reason: part.operationId);
        expect(_snap(h).part(part).freshness, PartFreshness.fresh);
      }
      // A second start in the same process (e.g. after backgrounding) is a
      // no-op.
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(h.remote.requests, hasLength(5));
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_retryWhileRunningJoinsTheAttempt',
    (tester) async {
      final gate = Completer<RemoteResult>();
      final h = LaunchHarness(remote: FakeLaunchRemote());
      h.remote.responder = (part, etag) => gate.future;
      unawaited(_loader(h).start());
      await _settle(tester);
      unawaited(_loader(h).retry());
      await _settle(tester);
      expect(h.remote.requests, hasLength(5));
      gate.complete(const RemoteStatus(500));
      await _settle(tester);
      expect(h.remote.requests, hasLength(5));
    },
  );

  testWidgets('appLaunch_launchDataCache_successfulLoadRefreshesTheCache', (
    tester,
  ) async {
    final h = LaunchHarness(cache: _cacheWith(validBodies(emptyCatalog: true)));
    unawaited(_loader(h).start());
    await _settle(tester);
    expect(h.cache.writes, 5);
    expect(h.cache.records[LaunchPart.models]!.etag, '"v1-models"');
    expect(
      h.cache.records[LaunchPart.models]!.body,
      validBodies()[LaunchPart.models],
    );
  });

  testWidgets('appLaunch_launchDataCache_sendsStoredEtagAndTreats304AsFresh', (
    tester,
  ) async {
    final h = LaunchHarness(cache: _cacheWith(validBodies()));
    h.remote.responder = (part, etag) async => const RemoteNotModified();
    unawaited(_loader(h).start());
    await _settle(tester);
    expect(h.remote.requests.map((r) => r.$2), everyElement(isNotNull));
    for (final part in LaunchPart.values) {
      expect(_snap(h).part(part).freshness, PartFreshness.fresh);
      expect(_snap(h).part(part).json, isNotNull);
    }
    expect(h.cache.writes, 0);
  });

  testWidgets('appLaunch_launchDataCache_serverErrorWithCacheKeepsCachedData', (
    tester,
  ) async {
    final h = LaunchHarness(cache: _cacheWith(validBodies()));
    h.remote.responder = (part, etag) async => const RemoteStatus(503);
    unawaited(_loader(h).start());
    await _settle(tester);
    final snap = _snap(h);
    expect(snap.hasCatalog, isTrue);
    for (final part in LaunchPart.values) {
      expect(snap.part(part).freshness, PartFreshness.cached);
      expect(snap.part(part).failure, PartFailure.server);
    }
    expect(h.cache.writes, 0);
  });

  testWidgets(
    'appLaunch_launchDataCache_offlineLaunchWithCacheSendsNoRequests',
    (tester) async {
      final h = LaunchHarness(online: false, cache: _cacheWith(validBodies()));
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(h.remote.requests, isEmpty);
      expect(_snap(h).hasCatalog, isTrue);
      expect(_snap(h).part(LaunchPart.menu).failure, PartFailure.offline);
    },
  );

  testWidgets(
    'appLaunch_launchDataCache_corruptedCachedPartIsTreatedAsAbsentAndRestUsed',
    (tester) async {
      final bodies = validBodies();
      final cache = _cacheWith(bodies);
      cache.records[LaunchPart.guide] = CachedPart(
        body: Uint8List.fromList([1, 2, 3]),
        etag: '"broken"',
      );
      final h = LaunchHarness(cache: cache);
      h.remote.responder = (part, etag) async {
        // A damaged record has no ETag: its request is unconditional.
        if (part == LaunchPart.guide) expect(etag, isNull);
        return const RemoteStatus(500);
      };
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.guide).freshness, PartFreshness.missing);
      expect(_snap(h).part(LaunchPart.menu).freshness, PartFreshness.cached);
      expect(_snap(h).hasCatalog, isTrue);
    },
  );

  testWidgets(
    'appLaunch_launchDataPartsAreValidatedIndependently_oneInvalidPartTakesItsCachedCopy',
    (tester) async {
      final fresh = validBodies(emptyCatalog: true);
      fresh[LaunchPart.guide] = jsonBytes({'topics': 'broken'});
      final h = LaunchHarness(
        cache: _cacheWith(validBodies()),
        remote: FakeLaunchRemote(bodies: fresh),
      );
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.menu).freshness, PartFreshness.fresh);
      expect(_snap(h).part(LaunchPart.guide).freshness, PartFreshness.cached);
      // The valid parts replaced the cache; the invalid one did not.
      expect(h.cache.records[LaunchPart.menu]!.body, fresh[LaunchPart.menu]);
      expect(
        h.cache.records[LaunchPart.guide]!.body,
        validBodies()[LaunchPart.guide],
      );
    },
  );

  testWidgets(
    'appLaunch_launchDataPartsAreValidatedIndependently_invalidPartWithoutCacheIsMissingCatalogStays',
    (tester) async {
      final fresh = validBodies();
      fresh[LaunchPart.guide] = jsonBytes({'oops': 1});
      final h = LaunchHarness(remote: FakeLaunchRemote(bodies: fresh));
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.guide).freshness, PartFreshness.missing);
      expect(_snap(h).hasCatalog, isTrue);
    },
  );

  testWidgets(
    'appLaunch_launchDataPartsAreValidatedIndependently_validEmptyCatalogIsFreshAndCached',
    (tester) async {
      final h = LaunchHarness(
        cache: _cacheWith(validBodies()),
        remote: FakeLaunchRemote(bodies: validBodies(emptyCatalog: true)),
      );
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.models).freshness, PartFreshness.fresh);
      expect(
        h.cache.records[LaunchPart.models]!.body,
        validBodies(emptyCatalog: true)[LaunchPart.models],
      );
    },
  );

  testWidgets(
    'appLaunch_launchDataPartsAreValidatedIndependently_oversizedResponseIsInvalidAndNotCached',
    (tester) async {
      final h = LaunchHarness(cache: _cacheWith(validBodies()));
      h.remote.responder = (part, etag) async => part == LaunchPart.tags
          ? const RemoteOversize()
          : RemoteOk(validBodies()[part]!, '"n"');
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.tags).freshness, PartFreshness.cached);
      expect(h.cache.records[LaunchPart.tags]!.etag, '"cached-tags"');
    },
  );

  testWidgets(
    'appLaunch_launchDataCache_cacheWriteFailureDoesNotFailTheLaunch',
    (tester) async {
      final h = LaunchHarness();
      h.cache.failWrites = true;
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(_snap(h).hasCatalog, isTrue);
      expect(_snap(h).part(LaunchPart.menu).freshness, PartFreshness.fresh);
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_timeoutFallsBackToCachedDataAfterTenSeconds',
    (tester) async {
      final h = LaunchHarness(cache: _cacheWith(validBodies()));
      h.remote.responder = (part, etag) => Completer<RemoteResult>().future;
      unawaited(_loader(h).start());
      await h.advance(tester, const Duration(seconds: 9));
      expect(_snap(h).running, isTrue);
      await h.advance(tester, const Duration(seconds: 1));
      await _settle(tester);
      expect(_snap(h).running, isFalse);
      expect(_snap(h).part(LaunchPart.models).freshness, PartFreshness.cached);
      expect(_snap(h).part(LaunchPart.models).failure, PartFailure.server);
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_timeoutWithoutCacheLeavesCatalogMissingAsServerFailure',
    (tester) async {
      final h = LaunchHarness();
      h.remote.responder = (part, etag) => Completer<RemoteResult>().future;
      unawaited(_loader(h).start());
      await h.advance(tester, const Duration(seconds: 10));
      await _settle(tester);
      final snap = _snap(h);
      expect(snap.hasCatalog, isFalse);
      expect(snap.catalogMissingBecauseOffline, isFalse);
      expect(snap.part(LaunchPart.menu).failure, PartFailure.server);
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_deadlineIsCheckedOnTheMonotonicClockAfterBackground',
    (tester) async {
      final h = LaunchHarness();
      h.remote.responder = (part, etag) => Completer<RemoteResult>().future;
      unawaited(_loader(h).start());
      await _settle(tester);
      goToBackground(tester);
      // The device slept: the monotonic clock moved, the timer did not fire.
      h.elapsed += const Duration(seconds: 12);
      goToForeground(tester);
      await _settle(tester);
      expect(_snap(h).running, isFalse);
      expect(_snap(h).catalogMissingBecauseOffline, isFalse);
    },
  );

  testWidgets(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_offlineWithoutCacheSendsNoRequestsAndReportsOffline',
    (tester) async {
      final h = LaunchHarness(online: false);
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(h.remote.requests, isEmpty);
      expect(_snap(h).catalogMissingBecauseOffline, isTrue);
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_retryWhileStillOfflineSendsNothingAndStaysOffline',
    (tester) async {
      final h = LaunchHarness(online: false);
      unawaited(_loader(h).start());
      await _settle(tester);
      await _loader(h).retry();
      await _settle(tester);
      expect(h.remote.requests, isEmpty);
      expect(_snap(h).running, isFalse);
      expect(_snap(h).catalogMissingBecauseOffline, isTrue);
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_missingConnectionIsRetriedOnceAfterItReturns',
    (tester) async {
      final h = LaunchHarness(online: false);
      unawaited(_loader(h).start());
      await _settle(tester);
      h.source.set(online: true);
      await _settle(tester);
      expect(h.remote.requests, hasLength(5));
      expect(_snap(h).hasCatalog, isTrue);
      // Successful parts are not requested again.
      h.source.set(online: false);
      await _settle(tester);
      h.source.set(online: true);
      await _settle(tester);
      expect(h.remote.requests, hasLength(5));
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_serverErrorIsNotRetriedAutomatically',
    (tester) async {
      final h = LaunchHarness();
      h.remote.responder = (part, etag) async => const RemoteStatus(500);
      unawaited(_loader(h).start());
      await _settle(tester);
      await tester.pump(const Duration(minutes: 5));
      h.source.set(online: false);
      await _settle(tester);
      h.source.set(online: true);
      await _settle(tester);
      expect(h.remote.requests, hasLength(5));
      // "Retry" does request again, only the parts that are not fresh.
      h.remote.responder = null;
      await _loader(h).retry();
      await _settle(tester);
      expect(h.remote.requests, hasLength(10));
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_refreshAfterReconnectRequestsOnlyMissingParts',
    (tester) async {
      final h = LaunchHarness(cache: _cacheWith(validBodies()));
      h.remote.responder = (part, etag) async => part == LaunchPart.guide
          ? const RemoteStatus(500)
          : RemoteOk(validBodies()[part]!, '"n"');
      // Starts offline, so nothing is fresh.
      h.source.set(online: false);
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(h.remote.requests, isEmpty);
      h.source.set(online: true);
      await _settle(tester);
      expect(h.remote.requests, hasLength(5));
      expect(_snap(h).part(LaunchPart.guide).failure, PartFailure.server);
      // The server failure is not retried after the next restore.
      h.source.set(online: false);
      await _settle(tester);
      h.source.set(online: true);
      await _settle(tester);
      expect(h.remote.requests, hasLength(5));
    },
  );

  testWidgets(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_lostConnectionAgainWaitsForNextRestore',
    (tester) async {
      final h = LaunchHarness(online: false);
      unawaited(_loader(h).start());
      await _settle(tester);
      // The connection returns but requests fail with network errors while
      // the platform reports it lost again.
      h.remote.responder = (part, etag) async {
        h.source.set(online: false);
        return const RemoteNetworkError();
      };
      h.source.set(online: true);
      await _settle(tester);
      expect(_snap(h).hasOfflineGap, isTrue);
      h.remote.responder = null;
      h.source.set(online: true);
      await _settle(tester);
      expect(_snap(h).hasCatalog, isTrue);
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_networkErrorWhileOnlineIsAServerFailure',
    (tester) async {
      // iPhone in a Wi-Fi without internet: the platform says "online".
      final h = LaunchHarness();
      h.remote.responder = (part, etag) async => const RemoteNetworkError();
      unawaited(_loader(h).start());
      await tester.pump(const Duration(seconds: 2));
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.menu).failure, PartFailure.server);
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_networkErrorFollowedByLostConnectionIsOffline',
    (tester) async {
      final h = LaunchHarness();
      h.remote.responder = (part, etag) async {
        scheduleMicrotask(() => h.source.set(online: false));
        return const RemoteNetworkError();
      };
      unawaited(_loader(h).start());
      await tester.pump(const Duration(milliseconds: 100));
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.menu).failure, PartFailure.offline);
    },
  );
}
