import 'package:flutter/foundation.dart';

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
    {'scan': 'processing'} => const RoomScanProcessing(),
    {'scan': 'completed', 'model': final Uint8List model} => _completed(model),
    {'scan': 'processingFailed'} => const RoomScanProcessingFailed(),
    {'scan': 'interrupted'} => RoomScanInterrupted(
      trackingLost: wire['trackingLost'] == true,
    ),
    _ => null,
  };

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

  /// What gets in the way right now, or null. The native side takes it back at
  /// once; keep it on the screen for at least a second.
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
// TODO(KAN-29, task 5.4): GuidedCapture for Android with the corners, the
// lengths, the height and the openings.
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
