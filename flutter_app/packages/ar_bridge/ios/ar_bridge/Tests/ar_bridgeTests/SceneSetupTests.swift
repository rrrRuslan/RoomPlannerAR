import XCTest
import simd

@testable import ar_bridge

/// Plays the scenarios shared with Android,
/// `android/core/ar/src/test/resources/scene_setup.json`; its "about" describes
/// the format.
final class SceneSetupTests: XCTestCase {
  private var setup = SceneSetup()
  private var time = 0

  func test_arSessionSetup_everySharedScenario() throws {
    let file = URL(fileURLWithPath: #filePath).resolvingSymlinksInPath()
      .appendingPathComponent(
        "../../../../../../../../android/core/ar/src/test/resources/scene_setup.json"
      ).standardized
    let json = try JSONSerialization.jsonObject(with: Data(contentsOf: file)) as? [String: Any]
    let scenarios = try XCTUnwrap(json?["scenarios"] as? [[String: Any]])
    XCTAssertFalse(scenarios.isEmpty)

    for scenario in scenarios {
      let name = try XCTUnwrap(scenario["name"] as? String)
      try XCTContext.runActivity(named: name) { _ in
        setup = SceneSetup()
        time = 0
        for step in try XCTUnwrap(scenario["steps"] as? [[String: Any]]) { try play(step, name) }
      }
    }
  }

  private func play(_ step: [String: Any], _ name: String) throws {
    switch step["do"] as? String {
    case "track": try track(step)
    case "loseTracking": for _ in 0..<(try frames(step)) { frame(nil) }
    case "scan": setup.scan()
    case "skip": setup.skip()
    case "confirm": setup.confirm()
    case "restart": setup.restart()
    case nil: try verify(XCTUnwrap(step["expect"] as? [String: Any]), name)
    default: XCTFail("\(name): unknown step \(step)")
    }
  }

  private func frames(_ step: [String: Any]) throws -> Int {
    Int((try XCTUnwrap(step["seconds"] as? Double) * 10).rounded())
  }

  private func frame(_ camera: CameraPose?) {
    time += 100
    setup.onFrame(timeMillis: time, camera: camera)
  }

  private func track(_ step: [String: Any]) throws {
    let position = try vector(step["position"])
    let targets = try XCTUnwrap(step["targets"] as? [Any]).map(vector)
    let up = try step["up"].map(vector)
    let count = try frames(step)
    for i in 1...count {
      let along = Double(i) / Double(count) * Double(targets.count - 1)
      let start = min(Int(along), targets.count - 1)
      let end = min(start + 1, targets.count - 1)
      let target = targets[start] + (targets[end] - targets[start]) * (along - Double(start))
      let forward = normalize(target - position)
      let vertical = SIMD3<Double>(0, 1, 0)
      frame(
        CameraPose(
          position: position, forward: forward,
          up: up ?? normalize(vertical - forward * forward.y)))
    }
  }

  private func verify(_ expected: [String: Any], _ name: String) throws {
    let message = "\(name): expected \(expected), but was \(setup.step)"
    var actual = setup.step.wire
    for (key, value) in expected {
      switch key {
      case "progressPercent":
        let percent = try XCTUnwrap(actual[key] as? Int, message)
        XCTAssertEqual(percent, try XCTUnwrap(value as? Int), accuracy: 1, message)
      case "gridCenter":
        XCTAssertLessThan(
          distance(try XCTUnwrap(setup.grid).center, try vector(value)), 1e-6, message)
      case "gridNormal":
        XCTAssertLessThan(
          distance(try XCTUnwrap(setup.grid).normal, try vector(value)), 1e-6, message)
      case "covered", "notCovered":
        for cell in try XCTUnwrap(value as? [[Int]]) {
          let covered = try XCTUnwrap(setup.grid).isCovered(column: cell[0], row: cell[1])
          XCTAssertEqual(covered, key == "covered", "\(message), cell \(cell)")
        }
      default:
        let value = try XCTUnwrap(value as? NSObject)
        XCTAssertEqual(actual.removeValue(forKey: key) as? NSObject, value, message)
      }
    }
    // The grid is drawn only while it is scanned.
    XCTAssertEqual(setup.grid != nil, expected["step"] as? String == "scanning", message)
  }

  private func vector(_ json: Any?) throws -> SIMD3<Double> {
    SIMD3(try XCTUnwrap(json as? [Double]))
  }
}
