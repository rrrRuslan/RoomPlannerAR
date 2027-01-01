import 'package:flutter/widgets.dart';

import 'ar_bridge_channels.dart';
import 'guided_capture.dart';
import 'room_model.dart';

/// The commands of a guided scan by corners (Android), while the state is a
/// `RoomScanRunning` with a `GuidedCapture`.
///
/// The user aims with the centre of `ArView`, where the native side draws the
/// reticle, the corners, the walls with their lengths and the openings. A
/// command that does not fit the step does nothing, and none throws; on iOS
/// that is every command.
abstract interface class GuidedScan {
  /// "+": a corner of the room or of an opening at the reticle. Returns why it
  /// was not marked, or null.
  Future<MarkProblem?> mark();

  /// Opens the closed outline or removes the last corner; while an opening is
  /// marked, removes its first corner. Openings on the removed walls go too:
  /// returns how many.
  Future<int> undo();

  /// After every change of the field; null when it is empty or not a number.
  Future<void> setWallHeight(double? meters);

  /// From [OutlineStep] to [MarkingOpeningStep].
  Future<void> addOpening(OpeningType type);

  /// From [OutlineStep] to [EditingOpeningStep].
  Future<void> editOpening(String id);

  /// Saves the opening of [EditingOpeningStep] with the sizes from the sheet, in
  /// meters. [sillHeight] is only for a window: doors and passages start at the
  /// floor. Returns why it was not saved, then the sheet stays, or null.
  Future<OpeningProblem?> saveOpening({
    required double width,
    required double height,
    double sillHeight = 0,
  });

  /// Leaves the marking or the sheet; a new opening is dropped, a saved one
  /// stays as it was.
  Future<void> cancelOpening();

  Future<void> deleteOpening(String id);

  /// How the lengths of the walls look over the camera. Works in every state;
  /// call it at the start and when the theme changes.
  Future<void> setLabels(ScanLabels labels);
}

/// The plates with the lengths of the walls, which the native side draws.
@immutable
final class ScanLabels {
  const ScanLabels({
    required this.textStyle,
    required this.background,
    this.decimalSeparator = '.',
    this.meters = '{value} m',
    this.feetAndInches = '{feet} ft {inches} in',
    this.inches = '{inches} in',
  });

  /// Its color, size, weight and line height are used, in the system font; the
  /// font size of the system is applied to it.
  final TextStyle textStyle;
  final Color background;

  /// Of the device region.
  final String decimalSeparator;

  /// Texts of the app with placeholders. Two digits after [decimalSeparator].
  final String meters;
  final String feetAndInches;

  /// Shorter than a foot.
  final String inches;

  Map<String, Object> toWire() => {
    'color': (textStyle.color ?? const Color(0xFFFFFFFF)).toARGB32(),
    'fontSize': textStyle.fontSize ?? 13.0,
    'fontWeight': (textStyle.fontWeight ?? FontWeight.w600).value,
    'lineHeight': textStyle.height ?? 1.38,
    'background': background.toARGB32(),
    'decimalSeparator': decimalSeparator,
    'meters': meters,
    'feetAndInches': feetAndInches,
    'inches': inches,
  };

  @override
  bool operator ==(Object other) =>
      other is ScanLabels &&
      other.textStyle == textStyle &&
      other.background == background &&
      other.decimalSeparator == decimalSeparator &&
      other.meters == meters &&
      other.feetAndInches == feetAndInches &&
      other.inches == inches;

  @override
  int get hashCode => Object.hash(
    textStyle,
    background,
    decimalSeparator,
    meters,
    feetAndInches,
    inches,
  );
}

/// [GuidedScan] over the plugin channel; belongs to one `ChannelRoomScan`, whose
/// [send] does nothing after the scan is closed.
class ChannelGuidedScan implements GuidedScan {
  ChannelGuidedScan(this._send);

  final Future<Object?> Function(String method, [Object? arguments]) _send;

  @override
  Future<MarkProblem?> mark() async =>
      MarkProblem.values.asNameMap()[await _send(ArBridgeMethods.scanMark)];

  @override
  Future<int> undo() async => switch (await _send(ArBridgeMethods.scanUndo)) {
    final int removed => removed,
    _ => 0,
  };

  @override
  Future<void> setWallHeight(double? meters) =>
      _send(ArBridgeMethods.scanSetWallHeight, meters);

  @override
  Future<void> addOpening(OpeningType type) =>
      _send(ArBridgeMethods.scanAddOpening, type.name);

  @override
  Future<void> editOpening(String id) =>
      _send(ArBridgeMethods.scanEditOpening, id);

  @override
  Future<OpeningProblem?> saveOpening({
    required double width,
    required double height,
    double sillHeight = 0,
  }) async =>
      OpeningProblem.values.asNameMap()[await _send(
        ArBridgeMethods.scanSaveOpening,
        {'width': width, 'height': height, 'sillHeight': sillHeight},
      )];

  @override
  Future<void> cancelOpening() => _send(ArBridgeMethods.scanCancelOpening);

  @override
  Future<void> deleteOpening(String id) =>
      _send(ArBridgeMethods.scanDeleteOpening, id);

  @override
  Future<void> setLabels(ScanLabels labels) =>
      _send(ArBridgeMethods.scanSetLabels, labels.toWire());
}
