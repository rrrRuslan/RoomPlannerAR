import 'dart:async';

import 'guided_capture.dart';
import 'guided_scan.dart';
import 'room_model.dart';
import 'room_scan.dart';
import 'room_scan_state.dart';

/// [RoomScan] without a camera. Commands move the steps like the native side
/// and are recorded in [commands]; everything the phone decides (the camera,
/// walls, hints, the result, failures) is set with [emit].
///
/// Nothing happens by itself: after [finish] emit [RoomScanCompleted], for
/// example with [sampleRoomModel].
///
/// With a [GuidedCapture] as [firstCapture] it is a scan by corners.
class FakeRoomScan implements RoomScan {
  FakeRoomScan({
    this._state = const RoomScanStarting(),
    this.firstCapture = const AutomaticCapture(hasWall: false),
  });

  /// What [start] begins with.
  final RoomCapture firstCapture;

  @override
  late final FakeGuidedScan guided = FakeGuidedScan(this);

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

  /// A running scan by corners.
  void emitGuided(GuidedCapture capture, {RoomScanHint? hint}) =>
      emit(RoomScanRunning(capture: capture, hint: hint));

  @override
  Future<void> start() async {
    commands.add('start');
    if (_state is RoomScanReady) emit(RoomScanRunning(capture: firstCapture));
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

/// The guided part of a [FakeRoomScan]. Commands are recorded there and move the
/// steps of an opening, but check and measure nothing: corners, heights and the
/// end of a marking are set with [FakeRoomScan.emitGuided], refusals with
/// [markProblem], [openingProblem] and [removedOpenings].
class FakeGuidedScan implements GuidedScan {
  FakeGuidedScan(this._scan);

  final FakeRoomScan _scan;

  /// The answers of [mark], [saveOpening] and [undo] from now on.
  MarkProblem? markProblem;
  OpeningProblem? openingProblem;
  int removedOpenings = 0;

  /// The last arguments of [setWallHeight] and [setLabels].
  double? wallHeight;
  ScanLabels? labels;

  @override
  Future<MarkProblem?> mark() async {
    _scan.commands.add('mark');
    return markProblem;
  }

  @override
  Future<int> undo() async {
    _scan.commands.add('undo');
    return removedOpenings;
  }

  @override
  Future<void> setWallHeight(double? meters) async {
    _scan.commands.add('setWallHeight');
    wallHeight = meters;
  }

  @override
  Future<void> addOpening(OpeningType type) async {
    _scan.commands.add('addOpening');
    if (_capture case final capture? when capture.step is OutlineStep) {
      _move(capture.copyWith(step: MarkingOpeningStep(type: type)));
    }
  }

  @override
  Future<void> editOpening(String id) async {
    _scan.commands.add('editOpening');
    final capture = _capture;
    if (capture == null || capture.step is! OutlineStep) return;
    for (final opening in capture.openings) {
      if (opening.id != id) continue;
      _move(
        capture.copyWith(
          step: EditingOpeningStep(opening: opening, isNew: false),
        ),
      );
    }
  }

  @override
  Future<OpeningProblem?> saveOpening({
    required double width,
    required double height,
    double sillHeight = 0,
  }) async {
    _scan.commands.add('saveOpening');
    if (openingProblem != null) return openingProblem;
    if (_capture case GuidedCapture(
      step: EditingOpeningStep(:final opening, :final isNew),
      :final openings,
    )) {
      final saved = ScanOpening(
        id: opening.id,
        wallIndex: opening.wallIndex,
        type: opening.type,
        offset: opening.offset,
        width: width,
        height: height,
        sillHeight: sillHeight,
      );
      _toOutline([
        for (final other in openings) other.id == saved.id ? saved : other,
        if (isNew) saved,
      ]);
    }
    return null;
  }

  @override
  Future<void> cancelOpening() async {
    _scan.commands.add('cancelOpening');
    if (_capture case GuidedCapture(
      step: MarkingOpeningStep() || EditingOpeningStep(),
      :final openings,
    )) {
      _toOutline(openings);
    }
  }

  @override
  Future<void> deleteOpening(String id) async {
    _scan.commands.add('deleteOpening');
    if (_capture case GuidedCapture(
      step: OutlineStep() || EditingOpeningStep(),
      :final openings,
    )) {
      _toOutline([
        for (final opening in openings)
          if (opening.id != id) opening,
      ]);
    }
  }

  /// Not in [FakeRoomScan.commands]: the screen calls it whenever it likes.
  @override
  Future<void> setLabels(ScanLabels labels) async => this.labels = labels;

  GuidedCapture? get _capture => switch (_scan.state) {
    RoomScanRunning(:final GuidedCapture capture) => capture,
    _ => null,
  };

  void _toOutline(List<ScanOpening> openings) =>
      _move(_capture!.copyWith(step: const OutlineStep(), openings: openings));

  void _move(GuidedCapture capture) => _scan.emitGuided(capture);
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
