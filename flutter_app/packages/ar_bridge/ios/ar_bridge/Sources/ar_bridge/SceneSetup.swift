/// Prepares the scene of a new design: start position, instruction,
/// surroundings scan. The same logic as `SceneSetup.kt` in `android/core/ar`;
/// both are checked by its `src/test/resources/scene_setup.json`.
///
/// Actions that do not fit the current step do nothing.
struct SceneSetup {
  enum Step: Equatable {
    /// Scan and Skip work only while `actionsEnabled`.
    case startPosition(actionsEnabled: Bool)
    /// How to move the phone, before the grid appears.
    case instruction
    case scanning(progressPercent: Int, gridHint: GridHint)
    /// "Success", waits for OK.
    case completed
    case readyForPlacement
  }

  /// What to show while the center of the screen is off the grid.
  enum GridHint: String {
    case none, lookAtScannedArea, offerRestart
  }

  private static let instructionMillis = 5_000
  private static let hintAfterMillis = 3_000
  private static let restartAfterMillis = hintAfterMillis + 10_000

  private(set) var step = Step.startPosition(actionsEnabled: false)
  /// The grid to draw, only while scanning.
  private(set) var grid: ScanGrid?

  private var camera: CameraPose?
  private var now = 0
  private var shownInstructionMillis = 0
  private var offGridMillis = 0
  private var lastAim: SIMD2<Double>?

  /// Call for every camera frame, and with a nil `camera` when tracking is not
  /// established or the session is interrupted: nothing is counted then.
  mutating func onFrame(timeMillis: Int, camera: CameraPose?) {
    let elapsed = self.camera != nil && camera != nil ? timeMillis - now : 0
    self.camera = camera
    now = timeMillis
    switch step {
    case .startPosition:
      step = .startPosition(actionsEnabled: camera != nil)
    case .instruction:
      shownInstructionMillis += elapsed
      if let camera, shownInstructionMillis >= Self.instructionMillis { showGrid(camera) }
    case .scanning:
      if let camera { scan(camera, elapsed: elapsed) } else { lastAim = nil }
    case .completed, .readyForPlacement:
      break
    }
  }

  /// The instruction for 5 s of established tracking, then the grid.
  mutating func scan() {
    guard step == .startPosition(actionsEnabled: true) else { return }
    shownInstructionMillis = 0
    step = .instruction
  }

  /// The grid at once.
  mutating func skip() {
    guard step == .startPosition(actionsEnabled: true), let camera else { return }
    showGrid(camera)
  }

  /// OK after "Success".
  mutating func confirm() {
    if step == .completed { step = .readyForPlacement }
  }

  /// The user goes back to the start position with 0 %. Not after "Success":
  /// the editor has no restart.
  mutating func restart() {
    switch step {
    case .instruction, .scanning:
      grid = nil
      step = .startPosition(actionsEnabled: camera != nil)
    case .startPosition, .completed, .readyForPlacement:
      break
    }
  }

  private mutating func showGrid(_ camera: CameraPose) {
    grid = ScanGrid(inFrontOf: camera)
    lastAim = nil
    offGridMillis = 0
    step = .scanning(progressPercent: 0, gridHint: .none)
  }

  private mutating func scan(_ camera: CameraPose, elapsed: Int) {
    guard let aim = grid?.aim(camera) else {
      offGridMillis += elapsed
      lastAim = nil
      return updateProgress()
    }
    offGridMillis = 0
    grid?.cover(from: lastAim ?? aim, to: aim)
    lastAim = aim
    updateProgress()
  }

  private mutating func updateProgress() {
    let progress = grid?.progress ?? 0
    if progress >= 1 {
      grid = nil
      step = .completed
    } else {
      step = .scanning(progressPercent: Int(progress * 100), gridHint: gridHint)
    }
  }

  private var gridHint: GridHint {
    if offGridMillis >= Self.restartAfterMillis { return .offerRestart }
    return offGridMillis >= Self.hintAfterMillis ? .lookAtScannedArea : .none
  }
}
