import 'dart:async';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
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

Future<void> _settle(WidgetTester tester, [int frames = 5]) async {
  for (var i = 0; i < frames; i++) {
    await tester.pump(const Duration(milliseconds: 10));
  }
}

/// Remote whose answers the test releases one by one and that counts the
/// requests running at the same moment.
class _Gated {
  _Gated(this.remote) {
    remote.responder = (part, etag) {
      inFlight[part] = (inFlight[part] ?? 0) + 1;
      if ((inFlight[part] ?? 0) > maxInFlight) maxInFlight = inFlight[part]!;
      final gate = Completer<RemoteResult>();
      gates.putIfAbsent(part, () => []).add(gate);
      return gate.future.whenComplete(
        () => inFlight[part] = inFlight[part]! - 1,
      );
    };
  }

  final FakeLaunchRemote remote;
  final gates = <LaunchPart, List<Completer<RemoteResult>>>{};
  final inFlight = <LaunchPart, int>{};
  int maxInFlight = 0;

  void answer(LaunchPart part, RemoteResult result) {
    final open = gates[part]!.where((g) => !g.isCompleted);
    open.first.complete(result);
  }

  RemoteResult ok(LaunchPart part) =>
      RemoteOk(validBodies()[part]!, '"v-${part.name}"');
}

const _networkError = RemoteNetworkError();
const _others = [
  LaunchPart.menu,
  LaunchPart.models,
  LaunchPart.tags,
  LaunchPart.guide,
];

void main() {
  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_connectionLostAndRestoredDuringTheAttemptGivesOneRetry',
    (tester) async {
      final h = LaunchHarness();
      final gated = _Gated(h.remote);
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(gated.maxInFlight, 1);

      // Connection lost: four parts fail with a socket error.
      h.source.set(online: false);
      await _settle(tester);
      for (final part in _others) {
        gated.answer(part, _networkError);
      }
      await _settle(tester);
      // It returns while the fifth part is still in flight.
      h.source.set(online: true);
      await _settle(tester);
      gated.answer(LaunchPart.clientConfig, gated.ok(LaunchPart.clientConfig));
      await _settle(tester);

      // The restore during the attempt is not lost: one more attempt with the
      // four missing parts only, started after the first has ended.
      for (final part in _others) {
        expect(h.remote.count(part), 2, reason: part.name);
      }
      expect(h.remote.count(LaunchPart.clientConfig), 1);
      for (final part in _others) {
        gated.answer(part, gated.ok(part));
      }
      await _settle(tester);
      for (final part in LaunchPart.values) {
        expect(_snap(h).part(part).freshness, PartFreshness.fresh);
      }
      expect(gated.maxInFlight, 1, reason: 'never two attempts at once');
      expect(h.container.read(reconnectRetryProvider), isEmpty);

      // Nothing left over: "Retry" has nothing to load and starts no ghost.
      unawaited(_loader(h).retry());
      await _settle(tester);
      expect(h.remote.requests, hasLength(9));
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_restoreDuringAManualAttemptIsNotLost',
    (tester) async {
      final h = LaunchHarness();
      final gated = _Gated(h.remote);
      unawaited(_loader(h).start());
      await _settle(tester);
      for (final part in LaunchPart.values) {
        gated.answer(part, const RemoteStatus(500));
      }
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.menu).failure, PartFailure.server);

      // "Retry" by the user; the connection drops and returns inside it.
      unawaited(_loader(h).retry());
      await _settle(tester);
      expect(h.remote.requests, hasLength(10));
      h.source.set(online: false);
      await _settle(tester);
      for (final part in _others) {
        gated.answer(part, _networkError);
      }
      await _settle(tester);
      h.source.set(online: true);
      await _settle(tester);
      gated.answer(LaunchPart.clientConfig, gated.ok(LaunchPart.clientConfig));
      await _settle(tester);

      // A second "Retry" while the automatic retry runs joins it.
      for (final part in _others) {
        expect(h.remote.count(part), 3, reason: part.name);
      }
      unawaited(_loader(h).retry());
      await _settle(tester);
      expect(h.remote.requests, hasLength(14));
      for (final part in _others) {
        gated.answer(part, gated.ok(part));
      }
      await _settle(tester);
      expect(_snap(h).hasCatalog, isTrue);
      expect(gated.maxInFlight, 1);
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_responseAfterTheDeadlineIsDiscardedEvenIfTheTimerDidNotFire',
    (tester) async {
      final h = LaunchHarness();
      final gated = _Gated(h.remote);
      unawaited(_loader(h).start());
      await _settle(tester);
      // The app slept: the clock moved on, the timer has not fired.
      h.elapsed += const Duration(seconds: 11);
      for (final part in LaunchPart.values) {
        gated.answer(part, gated.ok(part));
      }
      await _settle(tester);
      for (final part in LaunchPart.values) {
        expect(_snap(h).part(part).freshness, PartFreshness.missing);
        expect(_snap(h).part(part).failure, PartFailure.server);
      }
      expect(_snap(h).attempt, AttemptStatus.finished);
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_failureReasonIgnoresALossThatEndedBeforeTheFailure',
    (tester) async {
      final h = LaunchHarness();
      final gated = _Gated(h.remote);
      unawaited(_loader(h).start());
      await _settle(tester);
      // A short loss before any failure.
      h.source.set(online: false);
      await _settle(tester);
      h.source.set(online: true);
      await _settle(tester);
      for (final part in LaunchPart.values) {
        gated.answer(part, _networkError);
      }
      await tester.pump(const Duration(milliseconds: 1100));
      await _settle(tester);
      for (final part in LaunchPart.values) {
        expect(_snap(h).part(part).failure, PartFailure.server);
      }
      expect(_snap(h).hasOfflineGap, isFalse);
      expect(h.container.read(reconnectRetryProvider), isEmpty);
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_failureReasonIsOfflineIfTheStateBecomesNoneBeforeTheAttemptEnds',
    (tester) async {
      final h = LaunchHarness();
      final gated = _Gated(h.remote);
      unawaited(_loader(h).start());
      await _settle(tester);
      // One socket error while the state is still "online"; its one-second
      // wait passes without a change.
      gated.answer(LaunchPart.menu, _networkError);
      await tester.pump(const Duration(milliseconds: 1100));
      // The platform reports the loss later, still inside the attempt.
      h.source.set(online: false);
      await _settle(tester);
      for (final part in LaunchPart.values.where((p) => p != LaunchPart.menu)) {
        gated.answer(part, gated.ok(part));
      }
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.menu).failure, PartFailure.offline);
      expect(_snap(h).hasOfflineGap, isTrue);
    },
  );

  testWidgets(
    'appLaunch_launchErrorStateWithoutCachedCatalog_noAutomaticRetryWhenOtherPartsFailedOffline',
    (tester) async {
      final h = LaunchHarness();
      final gated = _Gated(h.remote);
      unawaited(_loader(h).start());
      await _settle(tester);
      // The guide fails while the connection is gone; it returns, and then
      // the catalog fails with a server error.
      for (final part in [
        LaunchPart.clientConfig,
        LaunchPart.models,
        LaunchPart.tags,
      ]) {
        gated.answer(part, gated.ok(part));
      }
      h.source.set(online: false);
      await _settle(tester);
      gated.answer(LaunchPart.guide, _networkError);
      await _settle(tester);
      h.source.set(online: true);
      await _settle(tester);
      gated.answer(LaunchPart.menu, const RemoteStatus(500));
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.menu).failure, PartFailure.server);
      expect(_snap(h).part(LaunchPart.guide).failure, PartFailure.offline);
      expect(_snap(h).hasCatalog, isFalse);
      // The error screen does not retry by itself, though the connection
      // went and came back inside the attempt.
      expect(h.container.read(reconnectRetryProvider), isEmpty);
      expect(h.remote.count(LaunchPart.menu), 1);
      expect(h.remote.count(LaunchPart.guide), 1);
      final requests = h.remote.requests.length;
      h.source.set(online: true);
      await _settle(tester);
      expect(h.remote.requests, hasLength(requests));

      // A manual "Retry" decides again: now the catalog arrives, the guide
      // fails offline, and that is a reason to retry on reconnect.
      unawaited(_loader(h).retry());
      await _settle(tester);
      gated.answer(LaunchPart.menu, gated.ok(LaunchPart.menu));
      h.source.set(online: false);
      await _settle(tester);
      gated.answer(LaunchPart.guide, _networkError);
      await _settle(tester);
      expect(_snap(h).hasCatalog, isTrue);
      expect(h.container.read(reconnectRetryProvider), {launchReconnectKey});
    },
  );

  testWidgets(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_retryAfterTheConnectionReturnsWhenTheCatalogFailedOffline',
    (tester) async {
      final h = LaunchHarness(online: false);
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(_snap(h).catalogMissingBecauseOffline, isTrue);
      expect(h.container.read(reconnectRetryProvider), {launchReconnectKey});
      h.source.set(online: true);
      await _settle(tester);
      expect(_snap(h).hasCatalog, isTrue);
    },
  );

  testWidgets(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_retryAfterTheConnectionReturnsWithACachedCatalogAndOfflineGuide',
    (tester) async {
      final cache = MemoryLaunchCache({
        for (final e in validBodies().entries) e.key: storedPart(e.value),
      });
      final h = LaunchHarness(cache: cache);
      final gated = _Gated(h.remote);
      unawaited(_loader(h).start());
      await _settle(tester);
      for (final part in LaunchPart.values.where(
        (p) => p != LaunchPart.guide,
      )) {
        gated.answer(part, gated.ok(part));
      }
      h.source.set(online: false);
      await _settle(tester);
      gated.answer(LaunchPart.guide, _networkError);
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.guide).freshness, PartFreshness.cached);
      expect(_snap(h).part(LaunchPart.guide).failure, PartFailure.offline);
      // The catalog is there: the guide is retried once the connection is back.
      expect(h.container.read(reconnectRetryProvider), {launchReconnectKey});
      h.source.set(online: true);
      await _settle(tester);
      expect(h.remote.count(LaunchPart.guide), 2);
      expect(h.remote.count(LaunchPart.menu), 1);
      gated.answer(LaunchPart.guide, gated.ok(LaunchPart.guide));
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.guide).freshness, PartFreshness.fresh);
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_retryBeforeStartIsTheFirstAttempt',
    (tester) async {
      final h = LaunchHarness();
      unawaited(_loader(h).retry());
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(h.remote.requests, hasLength(5));
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(h.remote.requests, hasLength(5));
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_aRequestWaitsOnlyForTheCacheRecordOfItsOwnPart',
    (tester) async {
      final slow = Completer<void>();
      final cache = _SlowCache(
        {for (final e in validBodies().entries) e.key: storedPart(e.value)},
        LaunchPart.guide,
        slow.future,
      );
      final h = LaunchHarness(cache: cache);
      unawaited(_loader(h).start());
      await _settle(tester);
      // The guide record is still being read; the other four requests left.
      expect(h.remote.requests.map((r) => r.$1).toSet(), {
        LaunchPart.clientConfig,
        LaunchPart.menu,
        LaunchPart.models,
        LaunchPart.tags,
      });
      slow.complete();
      await _settle(tester);
      expect(h.remote.count(LaunchPart.guide), 1);
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_unknownConnectionStateIsAwaitedForASecondThenTreatedAsOnline',
    (tester) async {
      final never = Completer<void>(); // the platform does not answer
      final h = LaunchHarness(connectivity: _SlowConnectivity(never.future));
      unawaited(_loader(h).start());
      await tester.pump(const Duration(milliseconds: 900));
      expect(h.remote.requests, isEmpty, reason: 'still waiting');
      await tester.pump(const Duration(milliseconds: 200));
      await _settle(tester);
      // No false offline: the requests were sent and the data is fresh.
      expect(h.remote.requests, hasLength(5));
      expect(_snap(h).hasCatalog, isTrue);
      expect(_snap(h).hasOfflineGap, isFalse);
      never.complete();
      await _settle(tester);
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_connectionStateKnownWithinASecondIsUsed',
    (tester) async {
      final gate = Completer<void>();
      final h = LaunchHarness(
        connectivity: _SlowConnectivity(gate.future, online: false),
      );
      unawaited(_loader(h).start());
      await tester.pump(const Duration(milliseconds: 400));
      gate.complete();
      await _settle(tester);
      expect(h.remote.requests, isEmpty, reason: 'offline: nothing is sent');
      expect(_snap(h).catalogMissingBecauseOffline, isTrue);
    },
  );

  testWidgets(
    'appLaunch_launchErrorStateWithoutCachedCatalog_serverAnswerStaysServerEvenIfTheConnectionIsLostLaterInTheAttempt',
    (tester) async {
      final h = LaunchHarness();
      final gated = _Gated(h.remote);
      unawaited(_loader(h).start());
      await _settle(tester);
      // Four answers that are unusable, each in its own way.
      gated.answer(LaunchPart.menu, const RemoteStatus(500));
      gated.answer(LaunchPart.models, const RemoteStatus(429));
      gated.answer(LaunchPart.tags, const RemoteOversize());
      gated.answer(LaunchPart.guide, RemoteOk(Uint8List.fromList([1]), null));
      await _settle(tester);
      // The connection is lost afterwards, before the last part ends.
      h.source.set(online: false);
      await _settle(tester);
      gated.answer(LaunchPart.clientConfig, gated.ok(LaunchPart.clientConfig));
      await _settle(tester);
      for (final part in [
        LaunchPart.menu,
        LaunchPart.models,
        LaunchPart.tags,
        LaunchPart.guide,
      ]) {
        expect(
          _snap(h).part(part).failure,
          PartFailure.server,
          reason: part.name,
        );
      }
      expect(_snap(h).catalogMissingBecauseOffline, isFalse);
      expect(_snap(h).hasOfflineGap, isFalse);
      // So: the error screen, and no automatic retry.
      h.source.set(online: true);
      await _settle(tester);
      expect(h.remote.requests, hasLength(5));
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_304WithoutAStoredCopyIsAServerFailure',
    (tester) async {
      final h = LaunchHarness();
      final gated = _Gated(h.remote);
      unawaited(_loader(h).start());
      await _settle(tester);
      gated.answer(LaunchPart.menu, const RemoteNotModified());
      h.source.set(online: false);
      await _settle(tester);
      for (final part in LaunchPart.values.where((p) => p != LaunchPart.menu)) {
        gated.answer(part, gated.ok(part));
      }
      await _settle(tester);
      expect(_snap(h).part(LaunchPart.menu).failure, PartFailure.server);
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_anUnexpectedErrorStillEndsTheAttemptWithStoredCopies',
    (tester) async {
      final cache = MemoryLaunchCache({
        for (final e in validBodies().entries) e.key: storedPart(e.value),
      });
      var calls = 0;
      final h = LaunchHarness(
        cache: cache,
        // The third reading of the clock fails: inside the attempt.
        clock: () {
          if (++calls == 3) throw StateError('clock broke');
          return Duration.zero;
        },
      );
      unawaited(_loader(h).start());
      await _settle(tester);
      expect(_snap(h).attempt, AttemptStatus.finished);
      expect(_snap(h).attemptsFinished, 1);
      for (final part in LaunchPart.values) {
        expect(_snap(h).part(part).freshness, PartFreshness.cached);
        expect(_snap(h).part(part).failure, PartFailure.server);
        expect(_snap(h).part(part).json, isNotNull);
      }
      // "Retry" is possible afterwards (the clock works again).
      unawaited(_loader(h).retry());
      await _settle(tester);
      for (final part in LaunchPart.values) {
        expect(_snap(h).part(part).freshness, PartFreshness.fresh);
      }
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_aCacheReadStillRunningAfterTheDeadlineDoesNotHoldTheAttempt',
    (tester) async {
      final never = Completer<void>();
      final cache = _SlowCache(
        {for (final e in validBodies().entries) e.key: storedPart(e.value)},
        LaunchPart.guide,
        never.future,
      );
      final h = LaunchHarness(cache: cache);
      final gated = _Gated(h.remote);
      unawaited(_loader(h).start());
      await _settle(tester);
      for (final part in LaunchPart.values.where(
        (p) => p != LaunchPart.guide,
      )) {
        gated.answer(part, gated.ok(part));
      }
      await _settle(tester);
      expect(_snap(h).running, isTrue, reason: 'guide record is still read');
      await h.advance(
        tester,
        launchAttemptTimeout + const Duration(seconds: 1),
      );
      await _settle(tester);
      expect(_snap(h).attempt, AttemptStatus.finished);
      expect(_snap(h).part(LaunchPart.guide).freshness, PartFreshness.missing);
      expect(_snap(h).part(LaunchPart.menu).freshness, PartFreshness.fresh);
      never.complete();
    },
  );
}

class _SlowConnectivity extends FakeConnectivitySource {
  _SlowConnectivity(this._gate, {super.online});

  final Future<void> _gate;

  @override
  Future<bool> current() async {
    await _gate;
    return super.current();
  }
}

class _SlowCache extends MemoryLaunchCache {
  _SlowCache(super.initial, this._slowPart, this._gate);

  final LaunchPart _slowPart;
  final Future<void> _gate;

  @override
  Future<CachedPart?> read(LaunchPart part) async {
    if (part == _slowPart) await _gate;
    return super.read(part);
  }
}
