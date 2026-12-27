import 'dart:typed_data';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/storage/local_text.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/launch/data/launch_cache.dart';
import 'package:room_planner_ar/features/launch/data/launch_providers.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

import 'catalog_fixtures.dart';
import 'fake_connectivity.dart';
import 'launch_fixtures.dart';

/// Waits for something that happens in real time (sockets, files).
Future<void> until(bool Function() done, [String what = 'condition']) async {
  final watch = Stopwatch()..start();
  while (!done()) {
    if (watch.elapsed > const Duration(seconds: 10)) {
      fail('timed out waiting for $what');
    }
    await Future<void>.delayed(const Duration(milliseconds: 5));
  }
}

Future<void> settle() => Future<void>.delayed(const Duration(milliseconds: 50));

class MemoryText implements LocalText {
  MemoryText([this.value]);
  String? value;

  @override
  Future<String?> read() async => value;

  @override
  Future<void> write(String next) async => value = next;
}

/// The catalog over in-memory launch data. Create it inside a test.
class CatalogHarness {
  CatalogHarness({
    bool online = true,
    this.platform = AppPlatform.android,
    Map<LaunchPart, Uint8List>? bodies,
    MemoryLaunchCache? cache,
    String? storedRoom,
    List<Override> overrides = const [],
  }) : source = FakeConnectivitySource(online: online),
       cache = cache ?? MemoryLaunchCache(),
       remote = FakeLaunchRemote(bodies: bodies ?? catalogBodies()),
       room = MemoryText(storedRoom) {
    TestWidgetsFlutterBinding.ensureInitialized();
    container = ProviderContainer(
      overrides: [
        connectivitySourceProvider.overrideWithValue(source),
        appPlatformProvider.overrideWithValue(platform),
        launchCacheProvider.overrideWith(
          (ref) async => this.cache as LaunchCache,
        ),
        launchRemoteProvider.overrideWithValue(remote as LaunchRemote),
        selectedRoomStoreProvider.overrideWithValue(room),
        ...overrides,
      ],
    );
    container.listen(reconnectRetryProvider, (_, _) {});
    container.listen(isOnlineProvider, (_, _) {});
    addTearDown(() {
      container.dispose();
    });
  }

  final AppPlatform platform;
  final FakeConnectivitySource source;
  final MemoryLaunchCache cache;
  final FakeLaunchRemote remote;
  final MemoryText room;
  late final ProviderContainer container;

  Future<void> launch() async {
    await until(() => container.read(isOnlineProvider).hasValue);
    await container.read(launchLoaderProvider.notifier).start();
  }

  Future<void> connect(bool online) async {
    source.set(online: online);
    await until(() => container.read(isOnlineProvider).value == online);
  }
}
