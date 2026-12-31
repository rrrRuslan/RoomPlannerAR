import ARKit
import XCTest

@testable import ar_bridge

/// ARKit does not run in the simulator: these tests cover the rules around it.
final class ArSessionTests: XCTestCase {
  private var states: [ArSessionState] = []
  private lazy var model = ArSessionModel(
    takeSnapshot: { Data([1]) }, onChange: { [unowned self] in states.append($0) })
  private var time = 0
  private let ahead = CameraPose(position: [0, 1.5, 0], forward: [0, 0, -1], up: [0, 1, 0])

  private func frames(_ count: Int = 1, tracking: ArTracking = .normal) {
    for _ in 0..<count {
      time += 100
      model.onFrame(timeMillis: time, camera: ahead, tracking: tracking)
    }
  }

  private func seconds(_ count: Int, active: Bool = true, interrupted: Bool = false) -> [Bool] {
    (0..<count).map { _ in model.onSecond(isAppActive: active, isInterrupted: interrupted) }
  }

  func test_arSessionSetup_arSessionStartStates_everyStateReachesDart() throws {
    let file = URL(fileURLWithPath: #filePath).resolvingSymlinksInPath()
      .appendingPathComponent("../../../../../test/fixtures/ar_session_states.json").standardized
    let expected = try JSONSerialization.jsonObject(with: Data(contentsOf: file))
    func scanning(_ percent: Int, _ hint: SceneSetup.GridHint = .none) -> SceneSetup.Step {
      .scanning(progressPercent: percent, gridHint: hint)
    }
    let actual: [String: ArSessionState] = [
      "starting": .starting,
      "waitingForTracking": .running(
        tracking: .initializing, step: .startPosition(actionsEnabled: false)),
      "startPosition": .running(tracking: .normal, step: .startPosition(actionsEnabled: true)),
      "instructionMovingTooFast": .running(tracking: .excessiveMotion, step: .instruction),
      "scanning": .running(tracking: .normal, step: scanning(25)),
      "scanningInTheDark": .running(tracking: .insufficientLight, step: scanning(40)),
      "offTheGrid": .running(tracking: .normal, step: scanning(40, .lookAtScannedArea)),
      "restartOffered": .running(tracking: .normal, step: scanning(40, .offerRestart)),
      "completedAtAWhiteWall": .running(tracking: .insufficientFeatures, step: .completed),
      "readyForPlacement": .running(tracking: .normal, step: .readyForPlacement),
      "cameraUnavailable": .failed(.cameraUnavailable),
      "cameraPermissionDenied": .failed(.cameraPermissionDenied),
      "arNotAvailable": .failed(.arNotAvailable),
      "runtimeFailed": .failed(.runtimeFailed),
      "unknown": .failed(.unknown),
    ]
    XCTAssertEqual(actual.mapValues(\.wire) as NSDictionary, expected as? NSDictionary)
  }

  func test_arSessionSetup_arSessionStartStates_sessionStarts() {
    XCTAssertEqual(model.state, .starting)
    frames(2, tracking: .initializing)
    frames(2)
    XCTAssertEqual(
      states,
      [
        .running(tracking: .initializing, step: .startPosition(actionsEnabled: false)),
        .running(tracking: .normal, step: .startPosition(actionsEnabled: true)),
      ])
  }

  func test_arSessionSetup_arSessionStartStates_cameraIsBusy() {
    // In the background the camera is not expected.
    XCTAssertFalse(seconds(60, active: false).contains(true))
    XCTAssertEqual(seconds(10, interrupted: true).firstIndex(of: true), 9)
    XCTAssertEqual(model.state, .failed(.cameraUnavailable))
    XCTAssertFalse(seconds(20).contains(true))
  }

  func test_arSessionSetup_backgroundingAndReturning_stepAndProgressStay() {
    frames()
    model.skip()
    frames()
    guard case .running(.normal, let step) = model.state, model.grid?.coveredCount ?? 0 > 0
    else { return XCTFail("\(model.state)") }

    model.onInterrupted()
    XCTAssertEqual(model.state, .running(tracking: .initializing, step: step))
    // A long call does not end the session.
    XCTAssertFalse(seconds(600, interrupted: true).contains(true))
    frames(tracking: .initializing)
    frames()
    XCTAssertEqual(model.state, .running(tracking: .normal, step: step))
  }

  func test_arSessionSetup_arSessionFailure_framesStopWithoutAnError() {
    frames()
    XCTAssertEqual(seconds(10).last, true)
    XCTAssertEqual(model.state, .failed(.runtimeFailed))
    frames()
    XCTAssertEqual(model.state, .failed(.runtimeFailed), "only a new session leaves the failure")
  }

  func test_arSessionSetup_startViewSnapshotStaysPrivate_snapshotDeletedOnExit() {
    let exits: [(ArSessionModel) -> Void] = [
      { $0.close() }, { $0.restart() }, { $0.onFailed(.runtimeFailed) },
    ]
    for exit in exits {
      model = ArSessionModel(takeSnapshot: { Data([1]) }, onChange: { _ in })
      model.scan()
      XCTAssertNil(model.startViewSnapshot, "nothing to see before the start position")
      frames()
      model.scan()
      XCTAssertEqual(model.startViewSnapshot, Data([1]))
      exit(model)
      XCTAssertNil(model.startViewSnapshot)
    }
  }

  func test_arSessionSetup_startPositionStep_nothingStartsWithoutTracking() {
    frames(tracking: .initializing)
    model.scan()
    model.skip()
    XCTAssertEqual(
      model.state, .running(tracking: .initializing, step: .startPosition(actionsEnabled: false)))
    XCTAssertNil(model.grid)
    XCTAssertNil(model.startViewSnapshot)
  }

  func test_arSessionSetup_limitedTrackingInTheEditor_noRestartInTheEditor() {
    frames()
    model.skip()
    // The center of the screen along eight rows of the grid.
    for row in 0..<8 {
      for x in row % 2 == 0 ? [-1.95, 1.95] : [1.95, -1.95] {
        time += 100
        let target = SIMD3(x, 0.5 * Double(row) - 0.75, -2.5)
        model.onFrame(
          timeMillis: time,
          camera: CameraPose(
            position: ahead.position, forward: target - ahead.position, up: ahead.up),
          tracking: .normal)
      }
    }
    model.restart()
    XCTAssertEqual(model.state, .running(tracking: .normal, step: .completed))
    model.confirm()
    frames(tracking: .insufficientFeatures)

    model.restart()

    XCTAssertEqual(
      model.state, .running(tracking: .insufficientFeatures, step: .readyForPlacement))
    XCTAssertEqual(model.startViewSnapshot, Data([1]))

    // A failure leaves the editor.
    model.onFailed(.runtimeFailed)
    XCTAssertEqual(model.state, .failed(.runtimeFailed))
    XCTAssertNil(model.startViewSnapshot)
  }

  func test_arSessionSetup_trackingGuidanceHints_everyArKitReason() {
    let reasons: [(ARCamera.TrackingState, Double?, ArTracking)] = [
      (.normal, 1000, .normal),
      (.notAvailable, nil, .initializing),
      (.limited(.initializing), 1000, .initializing),
      (.limited(.relocalizing), 1000, .initializing),
      (.limited(.excessiveMotion), 10, .excessiveMotion),
      (.limited(.insufficientFeatures), 1000, .insufficientFeatures),
      (.limited(.insufficientFeatures), nil, .insufficientFeatures),
      (.limited(.insufficientFeatures), 10, .insufficientLight),
    ]
    for (state, light, expected) in reasons {
      XCTAssertEqual(ArTracking(state, lightIntensity: light), expected, "\(state)")
    }
  }

  func test_arSessionSetup_arSessionFailure_arKitErrorsHaveOurCodes() {
    let codes: [(ARError.Code, Bool, ArSessionError)] = [
      (.sensorUnavailable, false, .cameraUnavailable),
      (.sensorFailed, false, .cameraUnavailable),
      (.unsupportedConfiguration, false, .arNotAvailable),
      (.worldTrackingFailed, false, .unknown),
      (.worldTrackingFailed, true, .runtimeFailed),
      (.sensorFailed, true, .runtimeFailed),
      (.cameraUnauthorized, false, .cameraPermissionDenied),
      (.cameraUnauthorized, true, .cameraPermissionDenied),
    ]
    for (code, wasRunning, expected) in codes {
      XCTAssertEqual(ArSessionError(ARError(code), wasRunning: wasRunning), expected, "\(code)")
    }
  }

  func test_arSessionSetup_startPositionStep_poseOfAPhoneInPortrait() {
    // Held upright and looking along -Z: the long axis (X) points down.
    let pose = CameraPose(
      simd_float4x4([0, -1, 0, 0], [1, 0, 0, 0], [0, 0, 1, 0], [2, 1.5, 3, 1]))
    XCTAssertEqual(
      pose, CameraPose(position: [2, 1.5, 3], forward: [0, 0, -1], up: [0, 1, 0]))
  }

  @MainActor
  func test_arSessionSetup_surroundingsScanProgress_coveredCellsAreNotDrawn() {
    var grid = ScanGrid(inFrontOf: ahead)
    let cells = ScanGrid.cellsPerSide * ScanGrid.cellsPerSide
    XCTAssertEqual(ScanGridEntity.uncoveredCells(grid).positions.count, cells * 4)

    grid.cover(from: [0, 0], to: [1, 0])
    XCTAssertEqual(
      ScanGridEntity.uncoveredCells(grid).positions.count, (cells - grid.coveredCount) * 4)

    let entity = ScanGridEntity(grid)
    entity.update(grid)
    XCTAssertNotNil(entity.model)
    XCTAssertTrue(entity.isAt(grid))
  }

  /// The simulator has no ARKit: no camera, no permission request.
  @MainActor
  func test_arSessionSetup_arSessionStartStates_deviceWithoutArFails() throws {
    try XCTSkipIf(ARWorldTrackingConfiguration.isSupported)
    var states: [ArSessionState] = []
    var edits = 0
    let session = ArKitSession(onChange: { states.append($0) }, onEdit: { _, _ in edits += 1 })

    session.start()
    session.addModel(testModel(.floor), file: URL(fileURLWithPath: "/chair.usdz"))
    XCTAssertFalse(session.confirmPlacement())
    XCTAssertEqual(edits, 0, "no editor without a session")
    XCTAssertEqual(states, [.failed(.arNotAvailable)])
    XCTAssertNil(session.view)
    session.close()
  }
}
