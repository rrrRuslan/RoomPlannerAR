import ARKit

/// What the AR screen shows, sent to Dart as one map. Parsed by
/// `lib/src/ar_session_state.dart`; shared examples:
/// `test/fixtures/ar_session_states.json`.
enum ArSessionState: Equatable {
  case starting
  case running(tracking: ArTracking, step: SceneSetup.Step)
  case failed(ArSessionError)

  var wire: [String: Any] {
    switch self {
    case .starting: ["session": "starting"]
    case .running(let tracking, let step):
      ["session": "running", "tracking": tracking.rawValue, "setup": step.wire]
    case .failed(let error): ["session": "failed", "error": error.rawValue]
    }
  }
}

extension SceneSetup.Step {
  var wire: [String: Any] {
    switch self {
    case .startPosition(let actionsEnabled):
      ["step": "startPosition", "actionsEnabled": actionsEnabled]
    case .instruction: ["step": "instruction"]
    case .scanning(let progressPercent, let gridHint):
      ["step": "scanning", "progressPercent": progressPercent, "gridHint": gridHint.rawValue]
    case .completed: ["step": "completed"]
    case .readyForPlacement: ["step": "readyForPlacement"]
    }
  }
}

enum ArTracking: String {
  case normal, initializing, excessiveMotion, insufficientLight, insufficientFeatures

  /// ARKit has one reason for a dark room and a plain wall; its light estimate
  /// tells them apart. About 1000 is a well lit room.
  /// TODO(KAN-86): calibrate on an iPhone.
  private static let darkRoomIntensity = 100.0

  init(_ state: ARCamera.TrackingState, lightIntensity: Double?) {
    switch state {
    case .normal: self = .normal
    case .limited(.excessiveMotion): self = .excessiveMotion
    case .limited(.insufficientFeatures):
      let isDark = lightIntensity.map { $0 < Self.darkRoomIntensity } ?? false
      self = isDark ? .insufficientLight : .insufficientFeatures
    case .notAvailable, .limited: self = .initializing
    }
  }
}

enum ArSessionError: String {
  case cameraUnavailable, cameraPermissionDenied, arNotAvailable, runtimeFailed, unknown

  /// `wasRunning` tells a session that stopped by itself from one that did not
  /// start.
  init(_ error: Error, wasRunning: Bool) {
    let code = (error as? ARError)?.code
    if code == .cameraUnauthorized {
      self = .cameraPermissionDenied
    } else if wasRunning {
      self = .runtimeFailed
    } else {
      switch code {
      case .sensorUnavailable, .sensorFailed: self = .cameraUnavailable
      case .unsupportedConfiguration: self = .arNotAvailable
      default: self = .unknown
      }
    }
  }
}
