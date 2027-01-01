import Foundation

/// What the scan screen shows, sent to Dart as one map. Parsed by
/// `lib/src/room_scan_state.dart`; shared examples:
/// `test/fixtures/room_scan_states.json`.
enum RoomScanState: Equatable {
  case starting
  case startFailed(RoomScanStartError)
  /// The camera is on, the tips are shown.
  case ready
  case scanning(hasWall: Bool, hint: RoomScanHint?)
  case processing
  /// The bytes of a `RoomModel`.
  case completed(Data)
  case processingFailed
  case interrupted(trackingLost: Bool)

  /// The plugin wraps the `Data` of the model for Flutter.
  var wire: [String: Any] {
    switch self {
    case .starting: ["scan": "starting"]
    case .startFailed(let error): ["scan": "startFailed", "error": error.rawValue]
    case .ready: ["scan": "ready"]
    case .scanning(let hasWall, let hint):
      ["scan": "running", "capture": "automatic", "hasWall": hasWall].merging(
        hint.map { ["hint": $0.rawValue] } ?? [:]
      ) { $1 }
    case .processing: ["scan": "processing"]
    case .completed(let model): ["scan": "completed", "model": model]
    case .processingFailed: ["scan": "processingFailed"]
    case .interrupted(let trackingLost): ["scan": "interrupted", "trackingLost": trackingLost]
    }
  }
}

enum RoomScanStartError: String {
  case cameraUnavailable, cameraPermissionDenied, notSupported
}

enum RoomScanHint: String {
  case lowLight, fastMotion, lowTexture, tooClose, tooFar, recoveringTracking
}
