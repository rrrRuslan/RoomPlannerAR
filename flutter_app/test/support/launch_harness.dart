import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/launch/data/launch_cache.dart';
import 'package:room_planner_ar/features/launch/data/launch_providers.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';

import 'fake_connectivity.dart';
import 'launch_fixtures.dart';

/// Everything the launch loader needs, with in-memory fakes and a clock the
/// test moves together with `tester.pump`.
class LaunchHarness {
  LaunchHarness({
    bool online = true,
    FakeConnectivitySource? connectivity,
    this.clock,
    MemoryLaunchCache? cache,
    FakeLaunchRemote? remote,
    this.extraOverrides = const [],
  }) : source = connectivity ?? FakeConnectivitySource(online: online),
       cache = cache ?? MemoryLaunchCache(),
       remote = remote ?? FakeLaunchRemote();

  final FakeConnectivitySource source;
  final MemoryLaunchCache cache;
  final FakeLaunchRemote remote;
  final List<Override> extraOverrides;

  /// Replaces the fake clock (to break it on purpose).
  final Duration Function()? clock;
  Duration elapsed = Duration.zero;

  late final ProviderContainer container = () {
    final c = ProviderContainer(
      overrides: [
        connectivitySourceProvider.overrideWithValue(source),
        launchCacheProvider.overrideWith((ref) async => cache as LaunchCache),
        launchRemoteProvider.overrideWithValue(remote as LaunchRemote),
        monotonicClockProvider.overrideWithValue(clock ?? () => elapsed),
        ...extraOverrides,
      ],
    );
    // Shared "retry after reconnect" mechanism, as the app root keeps it.
    c.listen(reconnectRetryProvider, (_, _) {});
    c.listen(isOnlineProvider, (_, _) {});
    addTearDown(c.dispose);
    return c;
  }();

  /// Moves the fake clock and the test timers by [by].
  Future<void> advance(WidgetTester tester, Duration by) async {
    elapsed += by;
    await tester.pump(by);
  }
}
