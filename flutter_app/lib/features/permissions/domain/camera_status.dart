import 'package:flutter/foundation.dart';

/// Camera access as both platforms can tell it (`permissions`). A one-time
/// grant of Android is reported as [granted]: the system does not tell them
/// apart, and it asks again once the grant is gone.
enum CameraStatus {
  notRequested,
  granted,

  /// Denied, and the system will ask again (Android).
  denied,

  /// Only Settings can help.
  permanentlyDenied,

  /// Blocked by restrictions the user cannot change in Settings.
  restricted,
}

/// How a system request ended.
enum CameraRequestOutcome {
  granted,

  /// The action is dropped without a message.
  denied,

  /// Only Settings can help: the dialog that leads there is shown.
  needsSettings,
  restricted,
}

/// What the platform reports right now; read before every action.
@immutable
class CameraFacts {
  const CameraFacts({
    this.granted = false,
    this.denied = false,
    this.rationale = false,
    this.restricted = false,
  });

  final bool granted;

  /// iOS only: denied; the system will not ask again.
  final bool denied;

  /// Android only: `shouldShowRequestPermissionRationale`, so denied before
  /// and the system will ask again.
  final bool rationale;

  final bool restricted;
}
