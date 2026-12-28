import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/guide/domain/guide.dart';
import 'package:room_planner_ar/features/guide/domain/guide_builder.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

part 'guide_controller.g.dart';

/// The guide over the launch data, fresh or cached. It asks for nothing:
/// loading and "Retry" belong to [LaunchLoader].
@riverpod
GuideState guide(Ref ref) {
  final json = ref.watch(
    launchLoaderProvider.select((s) => s.part(LaunchPart.guide).json),
  );
  if (json != null) {
    // Unknown or unreadable profile: no scan topics.
    final scans = ref.watch(scansAvailableProvider).value ?? false;
    final topics = [
      for (final topic in buildGuide(
        json,
        platform: ref.watch(appPlatformProvider).name,
        apiOrigin: ref.watch(assetOriginProvider),
      ))
        if (scans || topic.section != GuideSection.scans) topic,
    ];
    return topics.isEmpty
        ? const GuideState.empty()
        : GuideState.content(topics);
  }
  final (finished, offline) = ref.watch(
    launchLoaderProvider.select(
      (s) => (
        s.attempt == AttemptStatus.finished,
        s.part(LaunchPart.guide).failure == PartFailure.offline,
      ),
    ),
  );
  if (!finished) return const GuideState.loading();
  return offline ? const GuideState.offline() : const GuideState.error();
}

/// "Retry" of the offline and error states: one attempt of the launch loader.
/// Returns `false` when there is no connection (show the hint). After a server
/// error an attempt is made even so: it ends offline, and the menu then loads
/// by itself when the connection returns.
@Riverpod(keepAlive: true)
bool Function() guideRetry(Ref ref) => () {
  final online = ref.read(isOnlineProvider).value ?? true;
  if (online || ref.read(guideProvider) is! GuideOffline) {
    unawaited(ref.read(launchLoaderProvider.notifier).retry());
  }
  return online;
};
