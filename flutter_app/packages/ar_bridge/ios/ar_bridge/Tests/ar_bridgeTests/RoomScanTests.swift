import RoomPlan
import XCTest

@testable import ar_bridge

/// RoomPlan does not scan in the simulator: these tests cover the rules around it.
final class RoomScanTests: XCTestCase {
  private var states: [RoomScanState] = []
  private var time = 0.0
  private let tick = 0.25

  private func scan(startsAtOnce: Bool = false) -> RoomScanModel {
    states = []
    return RoomScanModel(startsAtOnce: startsAtOnce) { [unowned self] in states.append($0) }
  }

  private func run(
    _ model: RoomScanModel, seconds: Double, tracking: ArTracking = .normal, camera: Bool = true,
    active: Bool = true
  ) {
    for _ in 0..<Int(seconds / tick) {
      if camera { time += tick }
      model.onTick(
        seconds: tick, frame: time > 0 ? time : nil, tracking: tracking, isAppActive: active)
    }
  }

  private func scanning(wallCount: Int = 0) -> RoomScanModel {
    let model = scan()
    run(model, seconds: 1)
    model.start()
    run(model, seconds: 1)
    model.onRoom(wallCount: wallCount)
    return model
  }

  private let oneWall = RoomModel(
    walls: [
      .init(id: "a", start: .init(x: 0, z: 0), end: .init(x: 1, z: 0), height: 2)
    ], openings: [], objects: [])

  func test_roomScan_scanSessionStartStates_everyStateReachesDart() throws {
    let file = URL(fileURLWithPath: #filePath).resolvingSymlinksInPath()
      .appendingPathComponent("../../../../../test/fixtures/room_scan_states.json").standardized
    let expected = try JSONSerialization.jsonObject(with: Data(contentsOf: file))
    let actual: [String: RoomScanState] = [
      "starting": .starting,
      "ready": .ready,
      "nothingFound": .scanning(hasWall: false, hint: nil),
      "firstWall": .scanning(hasWall: true, hint: nil),
      "lowLight": .scanning(hasWall: false, hint: .lowLight),
      "fastMotion": .scanning(hasWall: false, hint: .fastMotion),
      "lowTexture": .scanning(hasWall: false, hint: .lowTexture),
      "tooClose": .scanning(hasWall: true, hint: .tooClose),
      "tooFar": .scanning(hasWall: true, hint: .tooFar),
      "recoveringTracking": .scanning(hasWall: true, hint: .recoveringTracking),
      "processing": .processing,
      "processingFailed": .processingFailed,
      "interrupted": .interrupted(trackingLost: false),
      "trackingLost": .interrupted(trackingLost: true),
      "cameraUnavailable": .startFailed(.cameraUnavailable),
      "cameraPermissionDenied": .startFailed(.cameraPermissionDenied),
      "notSupported": .startFailed(.notSupported),
    ]
    XCTAssertEqual(actual.mapValues(\.wire) as NSDictionary, expected as? NSDictionary)
  }

  func test_roomScan_preScanTips_startScanning() {
    let model = scan()
    model.start()
    XCTAssertEqual(model.state, .starting)
    run(model, seconds: 5)
    XCTAssertEqual(states, [.ready])
    model.start()
    XCTAssertEqual(states, [.ready, .scanning(hasWall: false, hint: nil)])
  }

  func test_roomScan_restartScan_noTips() {
    let model = scan(startsAtOnce: true)
    run(model, seconds: 1)
    XCTAssertEqual(states, [.scanning(hasWall: false, hint: nil)])
  }

  func test_roomScan_scanSessionStartStates_cameraIsBusy() {
    let model = scan()
    run(model, seconds: 60, camera: false, active: false)
    run(model, seconds: 9, camera: false)
    XCTAssertEqual(states, [])
    run(model, seconds: 1, camera: false)
    XCTAssertEqual(states, [.startFailed(.cameraUnavailable)])
  }

  @MainActor
  func test_roomScan_startANewScan_simulatorCannotScan() {
    var states: [RoomScanState] = []
    let scan = RoomPlanScan(startsAtOnce: false) { states.append($0) }
    scan.open()
    XCTAssertEqual(states, [.startFailed(.notSupported)])
    scan.close()
  }

  func test_roomScan_automaticRoomCaptureOnIPhoneWithLidar_finishAppearsAfterFirstWall() {
    let model = scanning()
    model.onRoom(wallCount: 0)
    model.finish()
    XCTAssertEqual(model.state, .scanning(hasWall: false, hint: nil))

    model.onRoom(wallCount: 1)
    XCTAssertEqual(model.state, .scanning(hasWall: true, hint: nil))
    // RoomPlan may take a wall back: the button does not jump.
    model.onRoom(wallCount: 0)
    XCTAssertEqual(model.state, .scanning(hasWall: true, hint: nil))
  }

  func test_roomScan_automaticRoomCaptureOnIPhoneWithLidar_finishScanning() throws {
    let model = scanning(wallCount: 2)
    model.finish()
    XCTAssertEqual(model.state, .processing)
    XCTAssertTrue(model.onEnded(.data))
    // The background does not stop the processing.
    model.onBackground()
    model.onProcessed(oneWall)

    XCTAssertEqual(model.state, .completed(try oneWall.encoded()))
    model.onBackground()
    XCTAssertEqual(states.count, 5)
  }

  func test_roomScan_scanResultPreview_processingFails() {
    var withoutWalls = oneWall
    withoutWalls.walls = []
    var broken = oneWall
    broken.walls[0].height = .nan
    for result in [nil, withoutWalls, broken] {
      let model = scanning(wallCount: 1)
      model.finish()
      model.onProcessed(result)
      XCTAssertEqual(model.state, .processingFailed)
    }

    let failed = scanning(wallCount: 1)
    failed.finish()
    XCTAssertFalse(failed.onEnded(.failed))
    XCTAssertEqual(failed.state, .processingFailed)
  }

  func test_roomScan_scanResultPreview_roomPlanNeverGivesItsData() {
    let model = scanning(wallCount: 1)
    model.finish()
    run(model, seconds: 60, active: false)
    run(model, seconds: 9)
    XCTAssertFalse(model.isDataLate)
    run(model, seconds: 1)
    XCTAssertTrue(model.isDataLate)
  }

  func test_roomScan_scanInterruption_appSentToBackground() {
    let model = scanning(wallCount: 3)
    model.onBackground()
    XCTAssertEqual(model.state, .interrupted(trackingLost: false))
    // Late messages of RoomPlan bring nothing back.
    XCTAssertFalse(model.onEnded(.data))
    model.onRoom(wallCount: 4)
    run(model, seconds: 5)
    XCTAssertEqual(model.state, .interrupted(trackingLost: false))

    let tips = scan()
    run(tips, seconds: 1)
    tips.onBackground()
    XCTAssertEqual(tips.state, .ready)
  }

  func test_roomScan_scanInterruption_callTakesTheCamera() {
    let model = scanning(wallCount: 1)
    run(model, seconds: 2, camera: false)
    XCTAssertEqual(model.state, .scanning(hasWall: true, hint: nil))
    run(model, seconds: 1, camera: false)
    XCTAssertEqual(model.state, .interrupted(trackingLost: false))
  }

  func test_roomScan_scanInterruption_trackingLost() {
    let model = scanning(wallCount: 1)
    run(model, seconds: 14, tracking: .initializing)
    XCTAssertEqual(model.state, .scanning(hasWall: true, hint: .recoveringTracking))
    run(model, seconds: 1)
    run(model, seconds: 14, tracking: .initializing)
    XCTAssertEqual(model.state, .scanning(hasWall: true, hint: .recoveringTracking))
    run(model, seconds: 1, tracking: .initializing)
    XCTAssertEqual(model.state, .interrupted(trackingLost: true))

    let ended = scanning()
    XCTAssertFalse(
      ended.onEnded(.init(RoomCaptureSession.CaptureError.worldTrackingFailure)))
    XCTAssertEqual(ended.state, .interrupted(trackingLost: true))
    let hot = scanning()
    XCTAssertFalse(hot.onEnded(.init(RoomCaptureSession.CaptureError.deviceTooHot)))
    XCTAssertEqual(hot.state, .interrupted(trackingLost: false))
    XCTAssertEqual(RoomScanModel.End(nil), .data)
  }

  func test_roomScan_scanningGuidanceHints_lowLight() {
    let model = scanning()
    model.onInstruction(RoomScanHint(.turnOnLight))
    run(model, seconds: tick)
    XCTAssertEqual(model.state, .scanning(hasWall: false, hint: .lowLight))

    // ARKit alone is enough, should RoomPlan say nothing without its coaching.
    let silent = scanning()
    run(silent, seconds: 1, tracking: .insufficientLight)
    XCTAssertEqual(silent.state, .scanning(hasWall: false, hint: .lowLight))
  }

  func test_roomScan_scanningGuidanceHints_conditionResolved() {
    let model = scanning(wallCount: 1)
    model.onInstruction(RoomScanHint(.slowDown))
    run(model, seconds: tick)
    model.onInstruction(RoomScanHint(.normal))
    run(model, seconds: 0.75)
    XCTAssertEqual(
      model.state, .scanning(hasWall: true, hint: .fastMotion), "at least for a second")
    run(model, seconds: tick)
    XCTAssertEqual(model.state, .scanning(hasWall: true, hint: nil))
  }

  func test_roomScan_scanningGuidanceHints_noHintWhileTheTrackingStarts() {
    let model = scan(startsAtOnce: true)
    run(model, seconds: 3, tracking: .initializing)
    XCTAssertEqual(states, [.scanning(hasWall: false, hint: nil)])
  }
}
