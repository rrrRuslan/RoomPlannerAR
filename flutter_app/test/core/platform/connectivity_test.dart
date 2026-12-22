import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';

import '../../support/fake_connectivity.dart';

ProviderContainer _container(FakeConnectivitySource source) {
  final container = ProviderContainer(
    overrides: [connectivitySourceProvider.overrideWithValue(source)],
  );
  addTearDown(container.dispose);
  // Keep the stream provider alive and collect what screens would see.
  container.listen(isOnlineProvider, (_, _) {});
  return container;
}

void main() {
  testWidgets(
    'connectivity_connectionStateIsTracked_channelErrorRequeriesCurrentVerdict',
    (tester) async {
      final source = _ErrorEventSource();
      final container = ProviderContainer(
        overrides: [connectivitySourceProvider.overrideWithValue(source)],
      );
      addTearDown(container.dispose);
      container.listen(isOnlineProvider, (_, _) {});
      await tester.pump();
      source.online = false;
      source.controller.addError(PlatformException(code: 'x'));
      await tester.pump();
      expect(source.calls, 2);
      expect(container.read(isOnlineProvider).value, isFalse);
    },
  );

  testWidgets('connectivity_connectionStateIsTracked_launchWithConnection', (
    tester,
  ) async {
    final container = _container(FakeConnectivitySource());
    await tester.pump();
    expect(container.read(isOnlineProvider).value, isTrue);
  });

  testWidgets('connectivity_connectionStateIsTracked_launchWithoutConnection', (
    tester,
  ) async {
    final container = _container(FakeConnectivitySource(online: false));
    await tester.pump();
    expect(container.read(isOnlineProvider).value, isFalse);
  });

  testWidgets(
    'connectivity_connectionStateIsTracked_switchingNetworksWithoutLosingAccess',
    (tester) async {
      // The default-network callback reports Wi-Fi -> mobile as the new
      // verdict "online" again: the state never becomes offline.
      final source = FakeConnectivitySource();
      final container = _container(source);
      final seen = <bool>[];
      container.listen(
        isOnlineProvider,
        (_, next) => seen.add(next.requireValue),
      );
      await tester.pump();
      source.set(online: true);
      await tester.pump();
      expect(container.read(isOnlineProvider).value, isTrue);
      expect(seen, isNot(contains(false)));
    },
  );

  testWidgets('connectivity_connectionStateIsTracked_everyChangeIsPublished', (
    tester,
  ) async {
    final source = FakeConnectivitySource();
    final container = _container(source);
    await tester.pump();
    final seen = <bool>[];
    container.listen(
      isOnlineProvider,
      (_, next) => seen.add(next.requireValue),
    );
    source.set(online: false);
    await tester.pump();
    source.set(online: true);
    await tester.pump();
    expect(seen, [false, true]);
  });

  testWidgets(
    'connectivity_connectionStateIsTracked_stateChangedWhileInBackground',
    (tester) async {
      final source = FakeConnectivitySource();
      final container = _container(source);
      await tester.pump();
      goToBackground(tester);
      await tester.pump();
      // Nothing is pushed in the background; the loss is found on return.
      source.setSilently(online: false);
      await tester.pump();
      expect(container.read(isOnlineProvider).value, isTrue);
      goToForeground(tester);
      await tester.pump();
      expect(container.read(isOnlineProvider).value, isFalse);
    },
  );

  testWidgets('connectivity_connectionStateIsTracked_oneStateForAllListeners', (
    tester,
  ) async {
    final source = FakeConnectivitySource();
    final container = _container(source);
    await tester.pump();
    source.set(online: false);
    await tester.pump();
    // Two "screens" read the same provider and see the same value; the source
    // is queried once at launch, not once per reader.
    expect(container.read(isOnlineProvider).value, isFalse);
    expect(container.read(isOnlineProvider).value, isFalse);
    expect(source.currentCalls, 1);
  });

  testWidgets(
    'connectivity_connectionStateIsTracked_unreadablePlatformAssumesOnline',
    (tester) async {
      final container = ProviderContainer(
        overrides: [
          connectivitySourceProvider.overrideWithValue(_ThrowingSource()),
        ],
      );
      addTearDown(container.dispose);
      container.listen(isOnlineProvider, (_, _) {});
      await tester.pump();
      expect(container.read(isOnlineProvider).value, isTrue);
    },
  );

  // The platform verdict itself is native (see core/platform/connectivity.dart);
  // these tests cover the Dart side of the channel for each platform with the
  // verdicts the native code returns in the two spec scenarios.
  for (final (platform, name, verdict, expected) in [
    (
      TargetPlatform.android,
      'androidNetworkWithoutInternetAccess',
      false, // NET_CAPABILITY_VALIDATED missing
      false,
    ),
    (
      TargetPlatform.iOS,
      'iosNetworkWithoutInternetAccess',
      true, // NWPath satisfied: iOS does not report "no internet"
      true,
    ),
  ]) {
    testWidgets('connectivity_connectionStateIsTracked_$name', (tester) async {
      debugDefaultTargetPlatformOverride = platform;
      const channel = MethodChannel('com.roomplannerar.flutter/connectivity');
      final messenger = tester.binding.defaultBinaryMessenger;
      messenger.setMockMethodCallHandler(
        channel,
        (call) async => call.method == 'current' ? verdict : null,
      );
      bool? online;
      try {
        online = await tester.runAsync(
          const PlatformConnectivitySource().current,
        );
      } finally {
        messenger.setMockMethodCallHandler(channel, null);
        debugDefaultTargetPlatformOverride = null;
      }
      expect(online, expected);
    });
  }
}

class _ErrorEventSource implements ConnectivitySource {
  final controller = StreamController<bool>.broadcast();
  bool online = true;
  int calls = 0;

  @override
  Future<bool> current() async {
    calls++;
    return online;
  }

  @override
  Stream<bool> get changes => controller.stream;
}

class _ThrowingSource implements ConnectivitySource {
  @override
  Future<bool> current() async => throw PlatformException(code: 'x');

  @override
  Stream<bool> get changes => const Stream.empty();
}
