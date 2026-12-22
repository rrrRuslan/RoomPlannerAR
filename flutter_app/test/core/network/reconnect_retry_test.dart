import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';

import '../../support/fake_connectivity.dart';

class _Harness {
  _Harness(this.source) {
    container = ProviderContainer(
      overrides: [connectivitySourceProvider.overrideWithValue(source)],
    );
    container.listen(reconnectRetryProvider, (_, _) {});
  }

  final FakeConnectivitySource source;
  late final ProviderContainer container;

  ReconnectRetry get retry => container.read(reconnectRetryProvider.notifier);
}

Future<_Harness> _start(WidgetTester tester, {bool online = false}) async {
  final h = _Harness(FakeConnectivitySource(online: online));
  addTearDown(h.container.dispose);
  await tester.pump();
  return h;
}

void main() {
  testWidgets(
    'connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_catalogLoadsAfterConnectionReturns',
    (tester) async {
      final h = await _start(tester);
      var calls = 0;
      h.retry.register('catalog', () => calls++);
      expect(h.container.read(reconnectRetryProvider), {'catalog'});
      expect(calls, 0);
      h.source.set(online: true);
      await tester.pump();
      expect(calls, 1);
      expect(h.container.read(reconnectRetryProvider), isEmpty);
    },
  );

  testWidgets(
    'connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_nothingFailedBeforeLossMeansNoRequests',
    (tester) async {
      final h = await _start(tester, online: true);
      h.source.set(online: false);
      await tester.pump();
      h.source.set(online: true);
      await tester.pump();
      expect(h.container.read(reconnectRetryProvider), isEmpty);
      // Nothing registered, so nothing ran; the registry stayed empty.
    },
  );

  testWidgets(
    'connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_sameDataOnSeveralScreensIsRequestedOnce',
    (tester) async {
      final h = await _start(tester);
      var calls = 0;
      // Two screens waiting for the same data register the same key.
      h.retry
        ..register('catalog', () => calls++)
        ..register('catalog', () => calls++);
      h.source.set(online: true);
      await tester.pump();
      expect(calls, 1);
    },
  );

  testWidgets(
    'connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_eachRestoreRunsOnlyWhatIsPending',
    (tester) async {
      final h = await _start(tester);
      final ran = <String>[];
      h.retry
        ..register('a', () => ran.add('a'))
        ..register('b', () => ran.add('b'));
      h.source.set(online: true);
      await tester.pump();
      expect(ran, unorderedEquals(['a', 'b']));
      // Second loss and restore: the loads succeeded, nothing is repeated.
      h.source.set(online: false);
      await tester.pump();
      h.source.set(online: true);
      await tester.pump();
      expect(ran, hasLength(2));
    },
  );

  testWidgets(
    'connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_failedRetryDoesNotLoop',
    (tester) async {
      final h = await _start(tester);
      var calls = 0;
      h.retry.register('catalog', () {
        calls++;
        throw Exception(
          'server down',
        ); // owner shows error, does not re-register
      });
      h.source.set(online: true);
      await tester.pump();
      await tester.pump(const Duration(seconds: 30));
      expect(calls, 1);
      expect(h.container.read(reconnectRetryProvider), isEmpty);
      // Still connected: no further automatic attempts.
      h.source.set(online: true);
      await tester.pump();
      expect(calls, 1);
    },
  );

  testWidgets(
    'connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_dropAgainRegistersForNextRestore',
    (tester) async {
      final h = await _start(tester);
      var calls = 0;
      void failOffline() {
        calls++;
        h.retry.register('catalog', failOffline); // failed offline again
      }

      h.retry.register('catalog', failOffline);
      h.source.set(online: true);
      await tester.pump();
      expect(calls, 1);
      h.source.set(online: false);
      await tester.pump();
      h.source.set(online: true);
      await tester.pump();
      expect(calls, 2);
    },
  );

  testWidgets(
    'connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_restoredInBackgroundRetriesOnReturn',
    (tester) async {
      final h = await _start(tester);
      var calls = 0;
      h.retry.register('catalog', () => calls++);
      goToBackground(tester);
      await tester.pump();
      h.source.set(online: true);
      await tester.pump();
      expect(calls, 0);
      goToForeground(tester);
      await tester.pump();
      expect(calls, 1);
    },
  );

  testWidgets(
    'connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_unregisteredLoadIsNotRetried',
    (tester) async {
      final h = await _start(tester);
      var calls = 0;
      h.retry
        ..register('catalog', () => calls++)
        ..unregister('catalog');
      h.source.set(online: true);
      await tester.pump();
      expect(calls, 0);
    },
  );

  testWidgets(
    'connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_registeredAfterRestoreStartsAtOnceOncePerRestore',
    (tester) async {
      final h = await _start(tester, online: true);
      h.source.set(online: false);
      await tester.pump();
      h.source.set(online: true); // restored while the request was in flight
      await tester.pump();
      var calls = 0;
      void failOffline() {
        calls++;
        h.retry.register('catalog', failOffline); // fails offline again
      }

      // The request fails (offline) only now, after the restore.
      h.retry.register('catalog', failOffline);
      await tester.pump();
      expect(calls, 1); // started at once, not at the next restore
      await tester.pump(const Duration(seconds: 30));
      expect(calls, 1); // same restore: no second attempt, no loop
      expect(h.container.read(reconnectRetryProvider), {'catalog'});
      h.source.set(online: false);
      await tester.pump();
      h.source.set(online: true);
      await tester.pump();
      expect(calls, 2); // next restore allows one more
    },
  );

  testWidgets(
    'connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_keyRunningDuringRestoreRunsAfterCurrentAttempt',
    (tester) async {
      final h = await _start(tester);
      final gate = Completer<void>();
      var second = 0;
      h.retry.register('catalog', () async {
        await gate.future; // still in flight when the connection flaps
        h.retry.register('catalog', () => second++);
      });
      h.source.set(online: true);
      await tester.pump();
      h.source.set(online: false);
      await tester.pump();
      h.source.set(online: true); // second restore during the running attempt
      await tester.pump();
      expect(second, 0); // not concurrent with the running attempt
      gate.complete();
      await tester.pump();
      await tester.pump();
      expect(second, 1); // not lost: started after the current attempt
    },
  );
}
