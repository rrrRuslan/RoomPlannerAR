import 'package:ar_bridge/ar_bridge.dart';
import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:room_planner_ar/features/room_scan/domain/length_input.dart';

part 'guided_form.freezed.dart';

/// What has just happened, told for a few seconds instead of the step.
enum ScanNoticeKind {
  findFloor,
  aimAtFloor,
  threeCornersNeeded,
  wallsCrossOrShort,
  notOnWall,
  openingTooSmall,
  openingsRemoved,
}

/// The sheet with the sizes of an opening.
@freezed
abstract class OpeningForm with _$OpeningForm {
  const factory OpeningForm({
    required String id,
    required OpeningType type,

    /// A saved opening can be deleted.
    required bool isNew,
    required LengthInput width,
    required LengthInput height,

    /// Only for a window.
    LengthInput? sill,
    OpeningProblem? problem,
  }) = _OpeningForm;
}

/// What the guided scan screen keeps over the state of the scan.
@freezed
abstract class GuidedForm with _$GuidedForm {
  const factory GuidedForm({
    /// The units of the scan: feet and inches.
    required bool imperial,

    /// The wall height as typed; null until the user changes it.
    LengthInput? height,
    ScanNoticeKind? notice,

    /// "Add opening" asks what to mark.
    @Default(false) bool choosingOpening,
    OpeningForm? opening,
  }) = _GuidedForm;
}
