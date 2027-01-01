import 'package:flutter/foundation.dart';

import 'room_model.dart';

/// What the user does in a guided scan right now.
@immutable
sealed class ScanStep {
  const ScanStep();

  static ScanStep? fromWire(Object? wire) => switch (wire) {
    {'name': 'corners', 'reticle': final reticle} => CornersStep(
      CornerReticle.values.asNameMap()[reticle] ?? CornerReticle.noFloor,
    ),
    {'name': 'outline'} => const OutlineStep(),
    {
      'name': 'markingOpening',
      'type': final type,
      'isFirstCornerMarked': final bool isFirstCornerMarked,
      'isOnWall': final bool isOnWall,
    } =>
      switch (OpeningType.values.asNameMap()[type]) {
        final type? => MarkingOpeningStep(
          type: type,
          isFirstCornerMarked: isFirstCornerMarked,
          isOnWall: isOnWall,
        ),
        null => null,
      },
    {
      'name': 'editingOpening',
      'opening': final opening,
      'isNew': final bool isNew,
    } =>
      switch (ScanOpening.fromWire(opening)) {
        final opening? => EditingOpeningStep(opening: opening, isNew: isNew),
        null => null,
      },
    _ => null,
  };
}

/// Marking the corners where the walls meet the floor: `mark`, `undo`.
final class CornersStep extends ScanStep {
  const CornersStep(this.reticle);

  final CornerReticle reticle;

  @override
  bool operator ==(Object other) =>
      other is CornersStep && other.reticle == reticle;

  @override
  int get hashCode => Object.hash(CornersStep, reticle);

  @override
  String toString() => 'CornersStep(${reticle.name})';
}

enum CornerReticle {
  /// The floor is not found yet, or the tracking is limited.
  noFloor,

  /// The floor is known, but the user aims above it or too far.
  offFloor,
  ready,

  /// At the first corner: `mark` closes the outline.
  closesOutline,
}

/// The outline is closed and the phone may be put down: the height, the openings
/// and `RoomScan.finish`. `undo` opens the outline again.
final class OutlineStep extends ScanStep {
  const OutlineStep();

  @override
  bool operator ==(Object other) => other is OutlineStep;

  @override
  int get hashCode => (OutlineStep).hashCode;
}

/// Marking two opposite corners of an opening on a wall: `mark` twice, `undo`,
/// `cancelOpening`.
final class MarkingOpeningStep extends ScanStep {
  const MarkingOpeningStep({
    required this.type,
    this.isFirstCornerMarked = false,
    this.isOnWall = false,
  });

  final OpeningType type;
  final bool isFirstCornerMarked;

  /// Whether `mark` can work now.
  final bool isOnWall;

  @override
  bool operator ==(Object other) =>
      other is MarkingOpeningStep &&
      other.type == type &&
      other.isFirstCornerMarked == isFirstCornerMarked &&
      other.isOnWall == isOnWall;

  @override
  int get hashCode => Object.hash(type, isFirstCornerMarked, isOnWall);

  @override
  String toString() =>
      'MarkingOpeningStep(${type.name}, '
      'isFirstCornerMarked: $isFirstCornerMarked, isOnWall: $isOnWall)';
}

/// The sheet with the sizes: `saveOpening`, `cancelOpening`, and `deleteOpening`
/// for a saved one.
final class EditingOpeningStep extends ScanStep {
  const EditingOpeningStep({required this.opening, required this.isNew});

  /// With the measured sizes, or the saved ones.
  final ScanOpening opening;
  final bool isNew;

  @override
  bool operator ==(Object other) =>
      other is EditingOpeningStep &&
      other.opening == opening &&
      other.isNew == isNew;

  @override
  int get hashCode => Object.hash(opening, isNew);

  @override
  String toString() => 'EditingOpeningStep($opening, isNew: $isNew)';
}

/// One height for all walls.
@immutable
final class WallHeight {
  const WallHeight(this.meters, {this.problem});

  static WallHeight? fromWire(Object? wire) => switch (wire) {
    {'meters': final double? meters} => WallHeight(
      meters,
      problem: HeightProblem.values.asNameMap()[wire['problem']],
    ),
    _ => null,
  };

  /// Rounded to the units of the scan; null when the field has no number.
  final double? meters;

  /// `RoomScan.finish` does not work with it.
  final HeightProblem? problem;

  @override
  bool operator ==(Object other) =>
      other is WallHeight && other.meters == meters && other.problem == problem;

  @override
  int get hashCode => Object.hash(meters, problem);

  @override
  String toString() => 'WallHeight($meters, ${problem?.name})';
}

enum HeightProblem {
  /// Also an empty field. 1.50-6.00 m or 4 ft 11 in - 19 ft 8 in.
  outOfRange,
  lowerThanOpening,
}

/// An opening that the user has marked. Meters, sizes rounded to the units of
/// the scan.
@immutable
final class ScanOpening {
  const ScanOpening({
    required this.id,
    required this.wallIndex,
    required this.type,
    required this.offset,
    required this.width,
    required this.height,
    this.sillHeight = 0,
  });

  static ScanOpening? fromWire(Object? wire) => switch (wire) {
    {
      'id': final String id,
      'wallIndex': final int wallIndex,
      'type': final type,
      'offset': final double offset,
      'width': final double width,
      'height': final double height,
      'sillHeight': final double sillHeight,
    } =>
      switch (OpeningType.values.asNameMap()[type]) {
        final type? => ScanOpening(
          id: id,
          wallIndex: wallIndex,
          type: type,
          offset: offset,
          width: width,
          height: height,
          sillHeight: sillHeight,
        ),
        null => null,
      },
    _ => null,
  };

  final String id;

  /// In `GuidedCapture.wallLengths`.
  final int wallIndex;
  final OpeningType type;

  /// From the start of the wall to the middle of the opening.
  final double offset;
  final double width;
  final double height;

  /// Only a window has one.
  final double sillHeight;

  @override
  bool operator ==(Object other) =>
      other is ScanOpening &&
      other.id == id &&
      other.wallIndex == wallIndex &&
      other.type == type &&
      other.offset == offset &&
      other.width == width &&
      other.height == height &&
      other.sillHeight == sillHeight;

  @override
  int get hashCode =>
      Object.hash(id, wallIndex, type, offset, width, height, sillHeight);

  @override
  String toString() =>
      'ScanOpening($id, wall $wallIndex, ${type.name}, $offset, '
      '$width x $height, sill $sillHeight)';
}

/// Why `GuidedScan.mark` has marked nothing.
enum MarkProblem {
  /// "Move your phone slowly over the floor"
  floorNotFound,

  /// The user aims above the floor or too far.
  notOnFloor,

  /// The hint of the scan tells what to do.
  trackingLimited,

  /// "You need at least 3 corners"
  tooFewCorners,

  /// "Walls can't cross or be too short", like [wallTooShort].
  wallsCross,
  wallTooShort,

  /// The user does not aim at a wall of the plan.
  notOnWall,

  /// The second corner of an opening is almost at the first one.
  openingTooSmall,
}

/// Why `GuidedScan.saveOpening` has saved nothing.
enum OpeningProblem {
  /// A size is not a positive number.
  wrongSize,

  /// "The opening must fit on the wall"
  doesNotFitWall,

  /// "The opening can't be taller than the walls"
  tallerThanWalls,

  /// "Openings can't overlap"
  overlaps,
}

/// Of the device region (`localization`). The sizes stay in meters.
enum ScanUnits {
  /// Sizes are rounded to 1 cm.
  metric,

  /// Sizes are rounded to 1 inch.
  imperial,
}
