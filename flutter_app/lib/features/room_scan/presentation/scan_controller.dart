import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/room_scan/data/room_scan_provider.dart';

part 'scan_controller.g.dart';

/// The state of the scan of the screen. The steps, their rules and the times
/// of the hints belong to the native side.
@riverpod
class ScanScreenController extends _$ScanScreenController {
  late RoomScan _scan;

  @override
  RoomScanState build() {
    _scan = ref.watch(roomScanProvider);
    final changes = _scan.states.listen((next) => state = next);
    ref.onDispose(() => unawaited(changes.cancel()));
    return _scan.state;
  }

  Future<void> start() => _scan.start();

  /// "Get Scan".
  Future<void> finish() => _scan.finish();

  /// Retry and Restart.
  Future<void> restart() => _scan.restart();
}
