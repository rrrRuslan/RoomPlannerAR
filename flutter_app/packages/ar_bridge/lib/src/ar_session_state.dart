import 'package:flutter/foundation.dart';

/// What the AR screen of a new design shows (`ar-session-setup`). One value
/// holds everything, so a screen never combines several streams.
@immutable
sealed class ArSessionState {
  const ArSessionState();

  /// Parses an event of the native side; returns null for a state or a step this
  /// version does not know, so newer native code does not break older Dart code.
  static ArSessionState? fromWire(Object? wire) => switch (wire) {
    {'session': 'starting'} => const ArSessionStarting(),
    {'session': 'running', 'setup': final setup} => switch (_setupFromWire(
      setup,
    )) {
      final setup? => ArSessionRunning(
        // An unknown reason: at least the step stays right.
        tracking:
            _byName(ArTracking.values, wire['tracking']) ??
            ArTracking.initializing,
        setup: setup,
      ),
      null => null,
    },
    {'session': 'failed', 'error': final error} => ArSessionFailed(
      _byName(ArSessionError.values, error) ?? ArSessionError.unknown,
    ),
    _ => null,
  };
}

/// The camera and the session are starting: no camera image yet.
final class ArSessionStarting extends ArSessionState {
  const ArSessionStarting();

  @override
  bool operator ==(Object other) => other is ArSessionStarting;

  @override
  int get hashCode => (ArSessionStarting).hashCode;
}

/// The camera image is on the screen. After the background or a call the
/// session goes on with the same [setup] and [ArTracking.initializing].
final class ArSessionRunning extends ArSessionState {
  const ArSessionRunning({required this.tracking, required this.setup});

  final ArTracking tracking;
  final SceneSetup setup;

  @override
  bool operator ==(Object other) =>
      other is ArSessionRunning &&
      other.tracking == tracking &&
      other.setup == setup;

  @override
  int get hashCode => Object.hash(tracking, setup);

  @override
  String toString() => 'ArSessionRunning(${tracking.name}, $setup)';
}

/// The session did not start or stopped: offer Retry and Close.
final class ArSessionFailed extends ArSessionState {
  const ArSessionFailed(this.error);

  final ArSessionError error;

  @override
  bool operator ==(Object other) =>
      other is ArSessionFailed && other.error == error;

  @override
  int get hashCode => error.hashCode;

  @override
  String toString() => 'ArSessionFailed(${error.name})';
}

/// The same reasons as `ArSessionError` in `android/core/ar`.
enum ArSessionError {
  /// The camera is busy or does not answer (analytics `camera_unavailable`).
  cameraUnavailable,

  /// The plugin never asks for the permission itself (`permission_denied`).
  cameraPermissionDenied,

  /// The device or its AR services cannot run a session.
  arNotAvailable,

  /// A running session stopped with an error (`ar_session_runtime_failed`).
  /// Every other value means that the session did not start, except
  /// [cameraPermissionDenied], which is also a permission taken back later.
  runtimeFailed,
  unknown,
}

/// Motion tracking. Everything but [normal] needs a hint, which replaces the
/// card of the step.
enum ArTracking {
  normal,

  /// Starting, or finding the place again: move the phone slowly. Also when
  /// the platform gives no reason.
  initializing,
  excessiveMotion,
  insufficientLight,
  insufficientFeatures,
}

/// Step of a new design up to "Ready for placement".
@immutable
sealed class SceneSetup {
  const SceneSetup();
}

/// "Stand in the center of the room".
final class SetupStartPosition extends SceneSetup {
  const SetupStartPosition({required this.actionsEnabled});

  /// Scan and Skip work only with normal tracking.
  final bool actionsEnabled;

  @override
  bool operator ==(Object other) =>
      other is SetupStartPosition && other.actionsEnabled == actionsEnabled;

  @override
  int get hashCode => actionsEnabled.hashCode;

  @override
  String toString() => 'SetupStartPosition(actionsEnabled: $actionsEnabled)';
}

/// How to move the phone, 0 %. The native side counts the 5 seconds and pauses
/// them without tracking and in the background: no timer in Dart.
final class SetupInstruction extends SceneSetup {
  const SetupInstruction();

  @override
  bool operator ==(Object other) => other is SetupInstruction;

  @override
  int get hashCode => (SetupInstruction).hashCode;
}

final class SetupScanning extends SceneSetup {
  const SetupScanning({
    required this.progressPercent,
    this.gridHint = GridHint.none,
  });

  /// From 0 to 99, never decreases; 100 % is [SetupCompleted].
  final int progressPercent;
  final GridHint gridHint;

  @override
  bool operator ==(Object other) =>
      other is SetupScanning &&
      other.progressPercent == progressPercent &&
      other.gridHint == gridHint;

  @override
  int get hashCode => Object.hash(progressPercent, gridHint);

  @override
  String toString() => 'SetupScanning($progressPercent %, ${gridHint.name})';
}

/// "Success", waits for OK.
final class SetupCompleted extends SceneSetup {
  const SetupCompleted();

  @override
  bool operator ==(Object other) => other is SetupCompleted;

  @override
  int get hashCode => (SetupCompleted).hashCode;
}

final class SetupReadyForPlacement extends SceneSetup {
  const SetupReadyForPlacement();

  @override
  bool operator ==(Object other) => other is SetupReadyForPlacement;

  @override
  int get hashCode => (SetupReadyForPlacement).hashCode;
}

/// What to show while the center of the screen is off the grid.
enum GridHint {
  none,

  /// Look at the part that is already scanned.
  lookAtScannedArea,

  /// The same, and offer Restart.
  offerRestart,
}

SceneSetup? _setupFromWire(Object? wire) => switch (wire) {
  {'step': 'startPosition', 'actionsEnabled': final bool actionsEnabled} =>
    SetupStartPosition(actionsEnabled: actionsEnabled),
  {'step': 'instruction'} => const SetupInstruction(),
  {'step': 'scanning', 'progressPercent': final int percent} => SetupScanning(
    progressPercent: percent,
    gridHint: _byName(GridHint.values, wire['gridHint']) ?? GridHint.none,
  ),
  {'step': 'completed'} => const SetupCompleted(),
  {'step': 'readyForPlacement'} => const SetupReadyForPlacement(),
  _ => null,
};

T? _byName<T extends Enum>(List<T> values, Object? name) {
  for (final value in values) {
    if (value.name == name) return value;
  }
  return null;
}
