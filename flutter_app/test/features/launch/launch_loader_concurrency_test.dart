import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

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
}
