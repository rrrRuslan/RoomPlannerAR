import 'dart:async';

import 'room_model.dart';
import 'room_scan.dart';
import 'room_scan_state.dart';

/// [RoomScan] without a camera. Commands move the steps like the native side
/// and are recorded in [commands]; everything the phone decides (the camera,
/// walls, hints, the result, failures) is set with [emit].
///
/// Nothing happens by itself: after [finish] emit [RoomScanCompleted], for
/// example with [sampleRoomModel].
class FakeRoomScan implements RoomScan {
  FakeRoomScan({this._state = const RoomScanStarting()});

  /// Names of the called commands, in order.
  final List<String> commands = [];

  final _states = StreamController<RoomScanState>.broadcast();
  RoomScanState _state;

  bool get isClosed => _states.isClosed;

  @override
  RoomScanState get state => _state;

  @override
  Stream<RoomScanState> get states => _states.stream;

  void emit(RoomScanState state) {
    if (isClosed || state == _state) return;
    _state = state;
    _states.add(state);
  }

  /// A running automatic scan.
  void emitAutomatic({required bool hasWall, RoomScanHint? hint}) => emit(
    RoomScanRunning(
      capture: AutomaticCapture(hasWall: hasWall),
      hint: hint,
    ),
  );

  @override
  Future<void> start() async {
    commands.add('start');
    if (_state is RoomScanReady) emitAutomatic(hasWall: false);
  }

  @override
  Future<void> finish() async {
    commands.add('finish');
    if (_state case RoomScanRunning(:final capture) when capture.canFinish) {
      emit(const RoomScanProcessing());
    }
  }

  @override
  Future<void> restart() async {
    commands.add('restart');
    if (_state
        case RoomScanStartFailed() ||
            RoomScanInterrupted() ||
            RoomScanProcessingFailed() ||
            RoomScanCompleted()) {
      emit(const RoomScanStarting());
    }
  }

  @override
  Future<void> close() async {
    commands.add('close');
    if (!isClosed) unawaited(_states.close());
  }
}

/// An invented room of 4 x 3 m with a door, a window and a bed.
final RoomModel sampleRoomModel = RoomModel(
  scanMode: ScanMode.automatic,
  walls: [
    for (final (index, (start, end)) in const [
      (FloorPoint(0, 0), FloorPoint(4, 0)),
      (FloorPoint(4, 0), FloorPoint(4, 3)),
      (FloorPoint(4, 3), FloorPoint(0, 3)),
      (FloorPoint(0, 3), FloorPoint(0, 0)),
    ].indexed)
      Wall(id: _sampleId(index), start: start, end: end, height: 2.5),
  ],
  openings: [
    Opening(
      id: _sampleId(4),
      wallId: _sampleId(2),
      type: OpeningType.door,
      offset: 3,
      width: 0.9,
      height: 2.1,
    ),
    Opening(
      id: _sampleId(5),
      wallId: _sampleId(0),
      type: OpeningType.window,
      offset: 2,
      width: 1.5,
      height: 1.4,
      sillHeight: 0.9,
    ),
  ],
  objects: [
    RoomObject(
      id: _sampleId(6),
      category: RoomObjectCategory.bed,
      position: const FloorPoint(0.8, 1.05),
      rotation: 0,
      width: 1.6,
      depth: 2,
      height: 0.55,
    ),
  ],
  floorOutline: const [
    FloorPoint(0, 0),
    FloorPoint(4, 0),
    FloorPoint(4, 3),
    FloorPoint(0, 3),
  ],
);

String _sampleId(int number) => '00000000-0000-4000-8000-00000000000$number';
