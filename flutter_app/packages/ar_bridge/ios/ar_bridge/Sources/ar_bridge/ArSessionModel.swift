import Foundation

/// The state of one AR session without ARKit: joins the setup steps, the
/// tracking and the failures. `ArKitSession` feeds it.
final class ArSessionModel {
  private(set) var state = ArSessionState.starting {
    didSet { if state != oldValue { onChange(state) } }
  }

  /// What the camera saw when the user left the start position. Only here, in
  /// memory: never write it to a file, a log or a report.
  private(set) var startViewSnapshot: Data?

  var grid: ScanGrid? { setup.grid }

  private var setup = SceneSetup()
  private var tracking = ArTracking.initializing
  private var time = 0
  private var secondsWithoutFrames = 0
  private let takeSnapshot: () -> Data?
  private let onChange: (ArSessionState) -> Void

  init(takeSnapshot: @escaping () -> Data?, onChange: @escaping (ArSessionState) -> Void) {
    self.takeSnapshot = takeSnapshot
    self.onChange = onChange
  }

  private var hasFailed: Bool {
    if case .failed = state { return true }
    return false
  }

  /// The first frame ends "Starting". Without normal tracking the pose is not
  /// used, so nothing is counted.
  func onFrame(timeMillis: Int, camera: CameraPose, tracking: ArTracking) {
    guard !hasFailed else { return }
    secondsWithoutFrames = 0
    time = timeMillis
    self.tracking = tracking
    setup.onFrame(timeMillis: timeMillis, camera: tracking == .normal ? camera : nil)
    publish()
  }

  /// Background or a call: the step and the progress stay, the tracking has to
  /// be found again.
  func onInterrupted() {
    guard case .running = state else { return }
    tracking = .initializing
    setup.onFrame(timeMillis: time, camera: nil)
    publish()
  }

  func onFailed(_ error: ArSessionError) {
    guard !hasFailed else { return }
    startViewSnapshot = nil
    setup = SceneSetup()
    state = .failed(error)
  }

  /// ARKit reports a busy camera as an interruption, or not at all. Call every
  /// second; true when the session has to be stopped. A call may interrupt a
  /// running session for as long as it takes.
  func onSecond(isAppActive: Bool, isInterrupted: Bool) -> Bool {
    let hasStarted = state != .starting
    guard isAppActive, !hasFailed, !(hasStarted && isInterrupted) else {
      secondsWithoutFrames = 0
      return false
    }
    secondsWithoutFrames += 1
    guard secondsWithoutFrames >= Self.secondsToWaitForCamera else { return false }
    onFailed(hasStarted ? .runtimeFailed : .cameraUnavailable)
    return true
  }

  func scan() {
    command { $0.scan() }
  }

  func skip() {
    command { $0.skip() }
  }

  func confirm() {
    command { $0.confirm() }
  }

  func restart() {
    command {
      $0.restart()
      if case .startPosition = $0.step { startViewSnapshot = nil }
    }
  }

  func close() {
    startViewSnapshot = nil
  }

  private func command(_ change: (inout SceneSetup) -> Void) {
    guard case .running(_, let before) = state else { return }
    change(&setup)
    if before == .startPosition(actionsEnabled: true), setup.step != before {
      startViewSnapshot = takeSnapshot()
    }
    publish()
  }

  private func publish() {
    state = .running(tracking: tracking, step: setup.step)
  }

  private static let secondsToWaitForCamera = 10
}
