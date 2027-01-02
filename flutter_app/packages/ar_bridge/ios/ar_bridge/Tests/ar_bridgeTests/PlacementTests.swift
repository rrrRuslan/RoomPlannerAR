import XCTest
import simd

@testable import ar_bridge

/// Plays `test/fixtures/placement_scenarios.json`; its "about" describes the
/// format.
final class PlacementTests: XCTestCase {
  private var editor: ArEditorModel!
  private var state = ArEditorState()
  private var events: [String] = []
  private var planes: [DetectedPlane] = []
  private var camera = testCamera(from: [0, 1.5, 0], to: [0, 0, -2])
  private var time = 0

  func test_arPlacement_everySharedScenario() throws {
    let file = URL(fileURLWithPath: #filePath).resolvingSymlinksInPath()
      .appendingPathComponent("../../../../../test/fixtures/placement_scenarios.json").standardized
    let json = try JSONSerialization.jsonObject(with: Data(contentsOf: file)) as? [String: Any]
    let scenarios = try XCTUnwrap(json?["scenarios"] as? [[String: Any]])
    XCTAssertFalse(scenarios.isEmpty)

    for scenario in scenarios {
      let name = try XCTUnwrap(scenario["name"] as? String)
      try XCTContext.runActivity(named: name) { _ in
        state = ArEditorState()
        events = []
        time = 0
        editor = ArEditorModel { [unowned self] state, event in
          self.state = state
          if let type = event?.wire["type"] as? String { events.append(type) }
        }
        planes = try XCTUnwrap(scenario["planes"] as? [[String: Any]]).map(plane)
        for step in try XCTUnwrap(scenario["steps"] as? [[String: Any]]) { try play(step, name) }
      }
    }
  }

  /// ARKit gives every horizontal plane an axis up until it has classified it.
  func test_arPlacement_placementSurfaceByModelType_unclassifiedHorizontalPlane() throws {
    func plane(at height: Double, isFacingKnown: Bool) -> DetectedPlane {
      DetectedPlane(
        normal: [0, 1, 0], extent: [2, 2],
        boundary: [[-1, height, -1], [1, height, -1], [1, height, 1], [-1, height, 1]],
        isFacingKnown: isFacingKnown)
    }
    let up = Ray(origin: [0, 1.5, 0], direction: [0, 1, 0])
    let down = Ray(origin: [0, 1.5, 0], direction: [0, -1, 0])

    let ceiling = try XCTUnwrap(plane(at: 2.6, isFacingKnown: false).hit(up))
    XCTAssertEqual(ceiling.surface, .ceiling)
    XCTAssertEqual(ceiling.normal, [0, -1, 0])
    XCTAssertEqual(ceiling.position.y, 2.6, accuracy: 1e-9)
    XCTAssertTrue(ceiling.isLargeEnough)
    XCTAssertEqual(plane(at: 0, isFacingKnown: false).hit(down)?.surface, .floor)

    // A classified table or floor is not seen from below.
    XCTAssertNil(plane(at: 2.6, isFacingKnown: true).hit(up))
  }

  private func play(_ step: [String: Any], _ name: String) throws {
    switch step["do"] as? String {
    case "look":
      camera = testCamera(from: try vector(step["position"]), to: try vector(step["target"]))
      try frames(step, camera)
    case "loseTracking": try frames(step, nil)
    case "add":
      let box = try XCTUnwrap(step["box"] as? [Any]).map(vector)
      let surface = try XCTUnwrap((step["surface"] as? String).flatMap(ModelSurface.init))
      let id = try XCTUnwrap(editor.addModel(testModel(surface)), name)
      editor.modelLoaded(id: id, box: ModelBox(min: box[0], max: box[1]))
    case "confirm": _ = editor.confirmPlacement()
    case "cancel": editor.cancelPlacement()
    case "done": editor.done()
    case "delete": editor.deleteSelected()
    case "longPress": editor.longPress(at: try screen(step["at"]))
    case "drag":
      let points = try XCTUnwrap(step["points"] as? [Any]).map(screen)
      editor.beginDrag(from: points[0], at: points[0])
      points.dropFirst().forEach(editor.drag)
      editor.endGesture()
    case "rotate":
      editor.beginRotation(at: [try screen(step["at"])])
      editor.rotate(clockwise: try XCTUnwrap(step["clockwise"] as? Double) * .pi / 180)
      editor.endGesture()
    case nil: try verify(XCTUnwrap(step["expect"] as? [String: Any]), name)
    default: XCTFail("\(name): unknown step \(step)")
    }
  }

  private func frames(_ step: [String: Any], _ camera: ScreenCamera?) throws {
    for _ in 0..<Int((try XCTUnwrap(step["seconds"] as? Double) * 10).rounded()) {
      time += 100
      editor.onFrame(timeMillis: time, camera: camera, planes: planes)
    }
  }

  private func verify(_ expected: [String: Any], _ name: String) throws {
    let message = "\(name): expected \(expected), but was \(editor.mode), \(editor.items)"
    let mode = state.mode.wire
    for (key, value) in expected {
      switch key {
      case "items":
        let poses = try XCTUnwrap(value as? [[String: Any]])
        XCTAssertEqual(editor.items.count, poses.count, message)
        XCTAssertEqual(state.placed.map(\.itemId), editor.items.map(\.id), message)
        for (item, pose) in zip(editor.items, poses) { try verify(item.pose, pose, message) }
      case "pending":
        guard case .pending(let item, let reticle) = editor.mode else { return XCTFail(message) }
        try verify(item.pose, XCTUnwrap(value as? [String: Any]), message)
        XCTAssertEqual(reticle.position, item.pose.position, message)
      case "selected":
        let index = try XCTUnwrap(value as? Int)
        XCTAssertEqual(state.mode, .selected(itemId: editor.items[index].id), message)
      case "events": XCTAssertEqual(events, value as? [String], message)
      default:
        XCTAssertEqual(mode[key] as? NSObject, try XCTUnwrap(value as? NSObject), message)
      }
    }
  }

  private func verify(_ pose: ItemPose, _ expected: [String: Any], _ message: String) throws {
    XCTAssertLessThan(distance(pose.position, try vector(expected["position"])), 1e-3, message)
    let turn = pose.yaw * 180 / .pi - (try XCTUnwrap(expected["yaw"] as? Double))
    XCTAssertEqual(remainder(turn, 360), 0, accuracy: 0.01, message)
  }

  private func plane(_ json: [String: Any]) throws -> DetectedPlane {
    let normal = try vector(json["normal"])
    let right = try vector(json["right"])
    let size = SIMD2(try XCTUnwrap(json["size"] as? [Double]))
    let center = try vector(json["center"])
    let across = cross(normal, right) * size.y / 2
    let along = right * size.x / 2
    return DetectedPlane(
      normal: normal, extent: size,
      boundary: [
        center - along - across, center + along - across, center + along + across,
        center - along + across,
      ])
  }

  private func screen(_ json: Any?) throws -> SIMD2<Double> {
    try XCTUnwrap(camera.project(vector(json)))
  }

  private func vector(_ json: Any?) throws -> SIMD3<Double> {
    SIMD3(try XCTUnwrap(json as? [Double]))
  }
}

func testModel(_ surface: ModelSurface) -> EditorModel {
  EditorModel(
    modelId: "model", version: 2, surface: surface, canHoldItems: false, canBePlacedOnItem: false)
}

/// A phone in portrait with the center of the screen on `target`.
func testCamera(from position: SIMD3<Double>, to target: SIMD3<Double>) -> ScreenCamera {
  let forward = normalize(target - position)
  let right = normalize(cross(forward, [0, 1, 0]))
  let up = cross(right, forward)
  let world = simd_double4x4(
    SIMD4(right, 0), SIMD4(up, 0), SIMD4(-forward, 0), SIMD4(position, 1))
  let (near, far, zoom, aspect) = (0.01, 100.0, 1.7, 0.46)
  let projection = simd_double4x4(
    [zoom / aspect, 0, 0, 0], [0, zoom, 0, 0], [0, 0, far / (near - far), -1],
    [0, 0, far * near / (near - far), 0])
  return ScreenCamera(
    pose: CameraPose(position: position, forward: forward, up: up),
    viewProjection: projection * world.inverse)
}
