import 'dart:async';
import 'dart:typed_data';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:room_planner_ar/features/room_scan/data/scan_store.dart';
import 'package:room_planner_ar/features/room_scan/domain/saved_scan.dart';

import 'fake_ar_bridge.dart';

/// An iPhone with LiDAR, or [profiles], whose room scans are [FakeRoomScan]s.
class FakeScanBridge extends FakeArBridge {
  FakeScanBridge([List<DeviceCapabilityProfile?>? profiles])
    : super(profiles ?? [lidarProfile]);

  /// Scans by corners, as on Android.
  bool guided = false;

  static const lidarProfile = DeviceCapabilityProfile(
    arSupport: ArSupport.supported,
    arServices: ArServicesState.notRequired,
    depth: DepthSupport.supported,
    designs: true,
    scanMethods: {ScanMethod.automaticLidar},
    occlusion: true,
  );

  final List<FakeRoomScan> scans = [];

  /// The units of the last opened scan.
  ScanUnits? units;

  FakeRoomScan get scan => scans.last;

  @override
  RoomScan openRoomScan({ScanUnits units = ScanUnits.metric}) {
    this.units = units;
    final scan = FakeRoomScan(
      firstCapture: guided
          ? const GuidedCapture()
          : const AutomaticCapture(hasWall: false),
    );
    scans.add(scan);
    return scan;
  }
}

/// The storage in memory: file operations do not complete in the time of a
/// widget test. The files are tested in `scan_store_test.dart`.
class MemoryScanStore implements ScanStore {
  final Map<String, ({SavedScan scan, Uint8List model})> saved = {};
  int saves = 0;

  /// Thrown by the next saves.
  ScanSaveFailure? failure;

  /// Holds a save until completed.
  Completer<void>? hold;

  @override
  Future<void> save({
    required String id,
    required String name,
    required Uint8List modelBytes,
    Uint8List? thumbnailPng,
  }) async {
    saves++;
    await hold?.future;
    if (failure case final failure?) throw ScanSaveException(failure);
    saved[id] = (
      scan: SavedScan(id: id, name: name, savedAt: DateTime.utc(2027)),
      model: modelBytes,
    );
  }

  @override
  Future<List<SavedScan>> list() async => [
    for (final entry in saved.values) entry.scan,
  ];

  @override
  Future<Set<String>> delete(Set<String> ids) async {
    saved.removeWhere((id, _) => ids.contains(id));
    return {};
  }
}
