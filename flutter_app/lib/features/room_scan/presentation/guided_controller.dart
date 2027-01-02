import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/features/room_scan/data/room_scan_provider.dart';
import 'package:room_planner_ar/features/room_scan/domain/guided_form.dart';
import 'package:room_planner_ar/features/room_scan/domain/length_input.dart';
import 'package:room_planner_ar/features/room_scan/presentation/guided_actions.dart';

part 'guided_controller.g.dart';

const kScanNoticeDuration = Duration(seconds: 4);

/// The forms and messages of the guided scan (Android). The corners, the rules
/// and the sizes of openings belong to the native side.
@riverpod
class GuidedScanForm extends _$GuidedScanForm implements GuidedActions {
  late RoomScan _scan;
  Timer? _notice;

  @override
  GuidedForm build() {
    _scan = ref.watch(roomScanProvider);
    final changes = _scan.states.listen(_onScan);
    ref.onDispose(() {
      unawaited(changes.cancel());
      _notice?.cancel();
    });
    return GuidedForm(imperial: ref.read(deviceFormattingProvider).imperial);
  }

  void _onScan(RoomScanState next) {
    switch (next) {
      case RoomScanRunning(capture: GuidedCapture(:final step)):
        state = state.copyWith(
          choosingOpening: state.choosingOpening && step is OutlineStep,
          opening: switch (step) {
            EditingOpeningStep(:final opening, :final isNew) =>
              state.opening?.id == opening.id
                  ? state.opening
                  : _formOf(opening, isNew),
            _ => null,
          },
        );
      // The result is shown: a new scan comes only with a new form.
      case RoomScanProcessing() ||
          RoomScanCompleted() ||
          RoomScanProcessingFailed():
        break;
      // The scan is over or not started: its dialogs and sheets close.
      case RoomScanStarting() ||
          RoomScanStartFailed() ||
          RoomScanReady() ||
          RoomScanRunning() ||
          RoomScanInterrupted():
        _notice?.cancel();
        state = GuidedForm(imperial: state.imperial);
    }
  }

  LengthInput _input(double meters) => LengthInput.of(
    meters,
    imperial: state.imperial,
    formats: ref.read(deviceFormattingProvider),
  );

  OpeningForm _formOf(ScanOpening opening, bool isNew) => OpeningForm(
    id: opening.id,
    type: opening.type,
    isNew: isNew,
    width: _input(opening.width),
    height: _input(opening.height),
    sill: opening.type == OpeningType.window
        ? _input(opening.sillHeight)
        : null,
  );

  void _tell(ScanNoticeKind? kind) {
    _notice?.cancel();
    state = state.copyWith(notice: kind);
    if (kind != null) {
      _notice = Timer(
        kScanNoticeDuration,
        () => state = state.copyWith(notice: null),
      );
    }
  }

  /// "+".
  @override
  Future<void> mark() async {
    final problem = await _scan.guided.mark();
    if (!ref.mounted) return;
    _tell(switch (problem) {
      // The hint on the screen tells why.
      null || MarkProblem.trackingLimited => null,
      MarkProblem.floorNotFound => ScanNoticeKind.findFloor,
      MarkProblem.notOnFloor => ScanNoticeKind.aimAtFloor,
      MarkProblem.tooFewCorners => ScanNoticeKind.threeCornersNeeded,
      MarkProblem.wallsCross ||
      MarkProblem.wallTooShort => ScanNoticeKind.wallsCrossOrShort,
      MarkProblem.notOnWall => ScanNoticeKind.notOnWall,
      MarkProblem.openingTooSmall => ScanNoticeKind.openingTooSmall,
    });
  }

  @override
  Future<void> undo() async {
    final removed = await _scan.guided.undo();
    if (!ref.mounted) return;
    _tell(removed > 0 ? ScanNoticeKind.openingsRemoved : null);
  }

  @override
  Future<void> setHeight(LengthInput height) async {
    state = state.copyWith(height: height);
    await _scan.guided.setWallHeight(height.meters);
  }

  @override
  void chooseOpening() => state = state.copyWith(choosingOpening: true);

  @override
  void closeChooser() => state = state.copyWith(choosingOpening: false);

  @override
  Future<void> addOpening(OpeningType type) async {
    _tell(null);
    state = state.copyWith(choosingOpening: false);
    await _scan.guided.addOpening(type);
  }

  @override
  Future<void> editOpening(String id) => _scan.guided.editOpening(id);

  @override
  Future<void> cancelOpening() async {
    _tell(null);
    await _scan.guided.cancelOpening();
  }

  @override
  void changeOpening(OpeningForm opening) =>
      state = state.copyWith(opening: opening.copyWith(problem: null));

  @override
  Future<void> saveOpening() async {
    final form = state.opening;
    if (form == null) return;
    // An empty field is a wrong size too.
    final problem = await _scan.guided.saveOpening(
      width: form.width.meters ?? 0,
      height: form.height.meters ?? 0,
      sillHeight: form.sill == null ? 0 : form.sill!.meters ?? double.nan,
    );
    if (!ref.mounted || problem == null) return;
    // The sheet may be gone meanwhile.
    if (state.opening?.id == form.id) {
      state = state.copyWith(
        opening: state.opening!.copyWith(problem: problem),
      );
    }
  }

  @override
  Future<void> deleteOpening() async {
    if (state.opening case final opening?) {
      await _scan.guided.deleteOpening(opening.id);
    }
  }
}
