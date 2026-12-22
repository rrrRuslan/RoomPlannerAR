import 'dart:io';

import 'package:path_provider/path_provider.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/network/dio_provider.dart';
import 'package:room_planner_ar/core/platform/backup_exclusion.dart';
import 'package:room_planner_ar/core/platform/monotonic_time.dart';
import 'package:room_planner_ar/features/launch/data/launch_cache.dart';
import 'package:room_planner_ar/features/launch/data/launch_prefs.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';

part 'launch_providers.g.dart';

/// Persistent private directory of the launch data (not the system cache
/// directory: the OS may clear it, and the offline data and the last known
/// minimum version would be lost), excluded from the iOS backup.
@Riverpod(keepAlive: true)
Future<Directory> launchDirectory(Ref ref) async {
  final support = await getApplicationSupportDirectory();
  final directory = Directory('${support.path}/launch');
  await directory.create(recursive: true);
  await excludeFromBackup(directory.path);
  return directory;
}

@Riverpod(keepAlive: true)
Future<LaunchCache> launchCache(Ref ref) async {
  final directory = await ref.watch(launchDirectoryProvider.future);
  final cache = FileLaunchCache(
    directory,
    origin: Uri.parse(apiBaseUrl).origin,
  );
  await cache.cleanUp();
  return cache;
}

@Riverpod(keepAlive: true)
Future<LaunchPrefs> launchPrefs(Ref ref) async =>
    FileLaunchPrefs(await ref.watch(launchDirectoryProvider.future));

@Riverpod(keepAlive: true)
LaunchRemote launchRemote(Ref ref) => DioLaunchRemote(ref.watch(dioProvider));

/// Wall clock, for the "Later" record only.
@Riverpod(keepAlive: true)
DateTime Function() launchNow(Ref ref) => DateTime.now;

/// Monotonic clock for the attempt deadline: keeps running while the device
/// sleeps and does not jump with the system clock (`design.md`, section 6).
/// Replaced in tests.
@Riverpod(keepAlive: true)
Duration Function() monotonicClock(Ref ref) => monotonicTimeIncludingSleep;
