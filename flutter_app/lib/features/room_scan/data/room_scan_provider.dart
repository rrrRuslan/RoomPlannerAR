import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';

part 'room_scan_provider.g.dart';

/// The scan of the scan screen: opened once while the screen watches it and
/// closed on any exit.
@riverpod
RoomScan roomScan(Ref ref) {
  // The units stay for the whole scan (Android).
  final scan = ref
      .watch(arBridgeProvider)
      .openRoomScan(
        units: ref.read(deviceFormattingProvider).imperial
            ? ScanUnits.imperial
            : ScanUnits.metric,
      );
  ref.onDispose(() => unawaited(scan.close()));
  return scan;
}
