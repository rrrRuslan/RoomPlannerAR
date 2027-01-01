import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/room_scan/data/room_scan_provider.dart';

part 'scan_controller.g.dart';

const kGuidedProcessingTime = Duration(seconds: 1);

/// The state of the scan of the screen. The steps, their rules and the times
/// of the hints belong to the native side.
@riverpod
class ScanScreenController extends _$ScanScreenController {
  late RoomScan _scan;

  /// "Processing scan" of a guided scan is on the screen.
  Timer? _processing;

  @override
  RoomScanState build() {
    _scan = ref.watch(roomScanProvider);
    final changes = _scan.states.listen((next) {
      if (_processing == null) state = next;
    });
    ref.onDispose(() {
      unawaited(changes.cancel());
      _processing?.cancel();
    });
    return _scan.state;
  }

  Future<void> start() => _scan.start();

  /// "Get Scan" or "Finish".
  Future<void> finish() async {
    // The result of a guided scan is there at once: "Processing scan" still
    // stays long enough to be read.
    final closed = switch (_scan.state) {
      RoomScanRunning(capture: GuidedCapture(canFinish: true)) => true,
      _ => false,
    };
    if (_processing == null && closed) {
      state = const RoomScanProcessing();
      _processing = Timer(kGuidedProcessingTime, () {
        _processing = null;
        state = _scan.state;
      });
    }
    await _scan.finish();
  }

  /// Retry and Restart.
  Future<void> restart() => _scan.restart();
}
