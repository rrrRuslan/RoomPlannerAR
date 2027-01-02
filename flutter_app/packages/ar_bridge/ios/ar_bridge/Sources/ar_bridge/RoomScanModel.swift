import Foundation

/// The steps of one automatic scan without RoomPlan. `RoomPlanScan` feeds it and
/// follows its state.
final class RoomScanModel {
  private(set) var state = RoomScanState.starting {
    didSet { if state != oldValue { onChange(state) } }
  }

  /// A restart: no tips, the scan starts with the camera.
  private let startsAtOnce: Bool
  private let onChange: (RoomScanState) -> Void
  private var lastFrame: TimeInterval?
  private var secondsOfWaiting = 0.0
  private var hasTracked = false
  private var secondsWithoutTracking = 0.0
  private var secondsOfHint = 0.0
  private var instruction: RoomScanHint?
  private var tracking = ArTracking.initializing

  init(startsAtOnce: Bool, onChange: @escaping (RoomScanState) -> Void) {
    self.startsAtOnce = startsAtOnce
    self.onChange = onChange
  }

  func onStartFailed(_ error: RoomScanStartError) {
    if state == .starting || state == .ready { state = .startFailed(error) }
  }

  /// Call it every `seconds`, several times a second. `frame` is the time of the latest camera
  /// image: RoomPlan needs the delegate of the AR session for itself, so nobody
  /// tells about a camera that is busy or was taken by a call.
  func onTick(
    seconds: TimeInterval, frame: TimeInterval?, tracking: ArTracking, isAppActive: Bool
  ) {
    let isWaiting = state == .processing || frame == lastFrame
    lastFrame = frame
    secondsOfWaiting = isWaiting && isAppActive ? secondsOfWaiting + seconds : 0

    switch state {
    case .starting where !isWaiting: state = startsAtOnce ? Self.nothingFound : .ready
    case .starting, .ready:
      if secondsOfWaiting >= Self.secondsToWaitForCamera { onStartFailed(.cameraUnavailable) }
    case .scanning(let hasWall, let shownHint):
      self.tracking = tracking
      hasTracked = hasTracked || tracking == .normal
      secondsWithoutTracking =
        hint == .recoveringTracking ? secondsWithoutTracking + seconds : 0
      secondsOfHint += seconds
      if secondsOfWaiting >= Self.secondsWithoutCamera {
        state = .interrupted(trackingLost: false)
      } else if secondsWithoutTracking >= Self.secondsUntilTrackingIsLost {
        state = .interrupted(trackingLost: true)
      } else if hint != shownHint, shownHint == nil || secondsOfHint >= Self.secondsToShowHint {
        secondsOfHint = 0
        state = .scanning(hasWall: hasWall, hint: hint)
      }
    default: break
    }
  }

  /// "Start" on the tips.
  func start() {
    if state == .ready { state = Self.nothingFound }
  }

  func onRoom(wallCount: Int) {
    guard case .scanning(false, let hint) = state, wallCount > 0 else { return }
    state = .scanning(hasWall: true, hint: hint)
  }

  /// What RoomPlan asks for, shown with the next tick; nil when it is content
  /// again.
  func onInstruction(_ instruction: RoomScanHint?) {
    self.instruction = instruction
  }

  /// "Get Scan". Until the first wall there is nothing to finish.
  func finish() {
    if case .scanning(true, _) = state { state = .processing }
  }

  /// RoomPlan has stopped, after `finish` or by itself. True when its data is to
  /// be processed.
  func onEnded(_ end: End) -> Bool {
    switch (state, end) {
    case (.scanning, .data): state = .processing
    case (.scanning, .trackingLost): state = .interrupted(trackingLost: true)
    case (.scanning, .failed): state = .interrupted(trackingLost: false)
    case (.processing, .data): break
    case (.processing, _): state = .processingFailed
    default: return false
    }
    return state == .processing
  }

  enum End { case data, trackingLost, failed }

  /// RoomPlan has not given its data after `finish`; without this the user could
  /// not leave "Processing scan".
  var isDataLate: Bool {
    state == .processing && secondsOfWaiting >= Self.secondsToWaitForData
  }

  /// nil when the scan could not be processed.
  func onProcessed(_ model: RoomModel?) {
    guard state == .processing else { return }
    guard let model, !model.walls.isEmpty, let data = try? model.encoded() else {
      state = .processingFailed
      return
    }
    state = .completed(data)
  }

  /// Nothing is lost on the tips and after `finish`.
  func onBackground() {
    if case .scanning = state { state = .interrupted(trackingLost: false) }
  }

  private var hint: RoomScanHint? {
    // At the very start the tracking is always being set up.
    if tracking == .initializing { return hasTracked ? .recoveringTracking : nil }
    if let instruction { return instruction }
    return switch tracking {
    case .excessiveMotion: .fastMotion
    case .insufficientLight: .lowLight
    case .insufficientFeatures: .lowTexture
    case .normal, .initializing: nil
    }
  }

  private static let nothingFound = RoomScanState.scanning(hasWall: false, hint: nil)
  private static let secondsToWaitForCamera = 10.0
  /// Longer than the pause when RoomPlan takes over the camera.
  private static let secondsWithoutCamera = 3.0
  private static let secondsToWaitForData = 10.0
  // The same as in `android/core/ar`, `RoomScanSpec`.
  private static let secondsUntilTrackingIsLost = 15.0
  private static let secondsToShowHint = 1.0
}
