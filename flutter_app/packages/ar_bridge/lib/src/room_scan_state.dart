import 'package:flutter/foundation.dart';

import 'guided_capture.dart';
import 'room_model.dart';

/// What the scan screen shows (`room-scan`). One value holds everything.
@immutable
sealed class RoomScanState {
  const RoomScanState();

  /// Parses an event of the native side; returns null for a state this version
  /// does not know. A model that breaks the schema is a processing error.
  static RoomScanState? fromWire(Object? wire) => switch (wire) {
    {'scan': 'starting'} => const RoomScanStarting(),
    {'scan': 'startFailed', 'error': final error} => RoomScanStartFailed(
      RoomScanStartError.fromWire(error),
    ),
    {'scan': 'ready'} => const RoomScanReady(),
    {
      'scan': 'running',
      'capture': 'automatic',
      'hasWall': final bool hasWall,
    } =>
      RoomScanRunning(
        capture: AutomaticCapture(hasWall: hasWall),
        hint: RoomScanHint.values.asNameMap()[wire['hint']],
      ),
    {'scan': 'running', 'capture': 'guided'} => switch (_guided(wire)) {
      final capture? => RoomScanRunning(
        capture: capture,
        hint: RoomScanHint.values.asNameMap()[wire['hint']],
      ),
      null => null,
    },
    {'scan': 'processing'} => const RoomScanProcessing(),
    {'scan': 'completed', 'model': final Uint8List model} => _completed(model),
    {'scan': 'processingFailed'} => const RoomScanProcessingFailed(),
    {'scan': 'interrupted'} => RoomScanInterrupted(
      trackingLost: wire['trackingLost'] == true,
    ),
    _ => null,
  };

  static GuidedCapture? _guided(Map<Object?, Object?> wire) {
    final step = ScanStep.fromWire(wire['step']);
    final height = WallHeight.fromWire(wire['wallHeight']);
    if (step == null || height == null) return null;
    return switch (wire) {
      {
        'cornerCount': final int cornerCount,
        'wallLengths': final List<Object?> wallLengths,
        'openings': final List<Object?> openings,
      } =>
        GuidedCapture(
          step: step,
          cornerCount: cornerCount,
          wallLengths: wallLengths.whereType<double>().toList(),
          wallHeight: height,
          openings: [
            for (final opening in openings) ?ScanOpening.fromWire(opening),
          ],
        ),
      _ => null,
    };
  }

  static RoomScanState _completed(Uint8List model) {
    try {
      return RoomScanCompleted(RoomModel.decode(model));
    } on RoomModelException {
      return const RoomScanProcessingFailed();
    }
  }
}

/// The camera is starting: no camera image yet.
final class RoomScanStarting extends RoomScanState {
  const RoomScanStarting();

  @override
  bool operator ==(Object other) => other is RoomScanStarting;

  @override
  int get hashCode => (RoomScanStarting).hashCode;
}

/// The camera did not start: Retry (`RoomScan.restart`) and Close.
final class RoomScanStartFailed extends RoomScanState {
  const RoomScanStartFailed(this.error);

  final RoomScanStartError error;

  @override
  bool operator ==(Object other) =>
      other is RoomScanStartFailed && other.error == error;

  @override
  int get hashCode => Object.hash(RoomScanStartFailed, error);

  @override
  String toString() => 'RoomScanStartFailed(${error.name})';
}

enum RoomScanStartError {
  /// Another app holds the camera, or it gives no images.
  cameraUnavailable,
  cameraPermissionDenied,

  /// This phone, or this version of the plugin on Android, cannot scan. Retry
  /// does not help.
  notSupported,
  unknown;

  static RoomScanStartError fromWire(Object? name) =>
      values.asNameMap()[name] ?? unknown;
}

/// The camera image is on the screen and nothing is scanned yet: the tips.
final class RoomScanReady extends RoomScanState {
  const RoomScanReady();

  @override
  bool operator ==(Object other) => other is RoomScanReady;

  @override
  int get hashCode => (RoomScanReady).hashCode;
}

final class RoomScanRunning extends RoomScanState {
  const RoomScanRunning({required this.capture, this.hint});

  final RoomCapture capture;

  /// What gets in the way right now, or null. The native side keeps it for at
  /// least a second.
  final RoomScanHint? hint;

  @override
  bool operator ==(Object other) =>
      other is RoomScanRunning &&
      other.capture == capture &&
      other.hint == hint;

  @override
  int get hashCode => Object.hash(capture, hint);

  @override
  String toString() => 'RoomScanRunning($capture, ${hint?.name})';
}

/// How far the scan is, by the method of the platform.
sealed class RoomCapture {
  const RoomCapture();

  /// `RoomScan.finish` works: "Get Scan" on iOS, "Finish" on Android.
  bool get canFinish;
}

/// iPhone with LiDAR. The native view draws what it has recognized.
final class AutomaticCapture extends RoomCapture {
  const AutomaticCapture({required this.hasWall});

  /// The first wall has been recognized; stays true until the end of the scan.
  final bool hasWall;

  @override
  bool get canFinish => hasWall;

  @override
  bool operator ==(Object other) =>
      other is AutomaticCapture && other.hasWall == hasWall;

  @override
  int get hashCode => Object.hash(AutomaticCapture, hasWall);

  @override
  String toString() => 'AutomaticCapture(hasWall: $hasWall)';
}

/// Android, by the corners; the commands are in `RoomScan.guided`. Lengths are in
/// meters.
final class GuidedCapture extends RoomCapture {
  const GuidedCapture({
    this.step = const CornersStep(CornerReticle.noFloor),
    this.cornerCount = 0,
    this.wallLengths = const [],
    this.wallHeight = const WallHeight(2.5),
    this.openings = const [],
  });

  final ScanStep step;

  /// Ask before the exit when it is not 0.
  final int cornerCount;

  /// In the order of the corners; once the outline is closed, the last one is
  /// the wall back to the first corner.
  final List<double> wallLengths;
  final WallHeight wallHeight;

  /// The saved ones.
  final List<ScanOpening> openings;

  @override
  bool get canFinish => step is OutlineStep && wallHeight.problem == null;

  GuidedCapture copyWith({
    ScanStep? step,
    int? cornerCount,
    List<double>? wallLengths,
    WallHeight? wallHeight,
    List<ScanOpening>? openings,
  }) => GuidedCapture(
    step: step ?? this.step,
    cornerCount: cornerCount ?? this.cornerCount,
    wallLengths: wallLengths ?? this.wallLengths,
    wallHeight: wallHeight ?? this.wallHeight,
    openings: openings ?? this.openings,
  );

  @override
  bool operator ==(Object other) =>
      other is GuidedCapture &&
      other.step == step &&
      other.cornerCount == cornerCount &&
      listEquals(other.wallLengths, wallLengths) &&
      other.wallHeight == wallHeight &&
      listEquals(other.openings, openings);

  @override
  int get hashCode => Object.hash(
    step,
    cornerCount,
    Object.hashAll(wallLengths),
    wallHeight,
    Object.hashAll(openings),
  );

  @override
  String toString() =>
      'GuidedCapture($step, $cornerCount corners, walls $wallLengths, '
      '$wallHeight, $openings)';
}

enum RoomScanHint {
  /// "Turn on the lights"
  lowLight,

  /// "Slow down"
  fastMotion,

  /// "Point the camera at a surface with more detail"
  lowTexture,

  /// "Move farther away"
  tooClose,

  /// "Move closer to the wall"; only iOS
  tooFar,

  /// "Move your phone slowly"
  recoveringTracking,
}

/// After `RoomScan.finish`. Goes on, or starts again, after the background.
final class RoomScanProcessing extends RoomScanState {
  const RoomScanProcessing();

  @override
  bool operator ==(Object other) => other is RoomScanProcessing;

  @override
  int get hashCode => (RoomScanProcessing).hashCode;
}

/// "Scan preview". The model is kept only here: the native side has no copy.
final class RoomScanCompleted extends RoomScanState {
  const RoomScanCompleted(this.model);

  final RoomModel model;

  @override
  bool operator ==(Object other) =>
      other is RoomScanCompleted && identical(other.model, model);

  @override
  int get hashCode => identityHashCode(model);
}

/// The scan could not be processed or has no walls.
final class RoomScanProcessingFailed extends RoomScanState {
  const RoomScanProcessingFailed();

  @override
  bool operator ==(Object other) => other is RoomScanProcessingFailed;

  @override
  int get hashCode => (RoomScanProcessingFailed).hashCode;
}

/// The background, a call that took the camera or a lost tracking ended the
/// scan; nothing of it is left.
final class RoomScanInterrupted extends RoomScanState {
  const RoomScanInterrupted({this.trackingLost = false});

  /// The message is the same, the analytics tells them apart.
  final bool trackingLost;

  @override
  bool operator ==(Object other) =>
      other is RoomScanInterrupted && other.trackingLost == trackingLost;

  @override
  int get hashCode => Object.hash(RoomScanInterrupted, trackingLost);

  @override
  String toString() => 'RoomScanInterrupted(trackingLost: $trackingLost)';
}
