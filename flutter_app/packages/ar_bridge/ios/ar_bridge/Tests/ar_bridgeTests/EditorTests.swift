import RealityKit
import XCTest

@testable import ar_bridge

/// The editor around the placement rules: Dart, model files and RealityKit,
/// which draws in the simulator although ARKit does not run there.
@MainActor
final class EditorTests: XCTestCase {
  private var states: [ArEditorState] = []
  private var events: [ArEditorEvent] = []
  private lazy var editor = ArEditorModel { [unowned self] state, event in
    states.append(state)
    if let event { events.append(event) }
  }
  private var time = 0
  private let floor = DetectedPlane(
    normal: [0, 1, 0], extent: [6, 6],
    boundary: [[-3, 0, -5], [3, 0, -5], [3, 0, 1], [-3, 0, 1]])

  private func look(_ planes: [DetectedPlane], at target: SIMD3<Double> = [0, 0, -2]) {
    for _ in 0..<10 {
      time += 100
      editor.onFrame(
        timeMillis: time, camera: testCamera(from: [0, 1.5, 0], to: target), planes: planes)
    }
  }

  func test_arPlacement_editorActionPanel_everyStateReachesDart() throws {
    let file = URL(fileURLWithPath: #filePath).resolvingSymlinksInPath()
      .appendingPathComponent("../../../../../test/fixtures/ar_editor_updates.json").standardized
    let expected = try JSONSerialization.jsonObject(with: Data(contentsOf: file))
    let chair = ArEditorState.Placed(itemId: "a", modelId: "chair", version: 2)
    let other = ArEditorState.Placed(itemId: "b", modelId: "chair", version: 2)
    func pending(_ modelId: String, _ surface: ModelSurface, _ ready: Bool) -> ArEditorState {
      ArEditorState(
        mode: .pending(modelId: modelId, surface: surface, surfaceFits: ready, canConfirm: ready))
    }
    let actual: [String: (ArEditorState, ArEditorEvent?)] = [
      "idleAfterPlacing": (ArEditorState(placed: [chair]), .placed(chair)),
      "loading": (ArEditorState(mode: .loading(modelId: "chair")), nil),
      "loadFailed": (ArEditorState(), .loadFailed(modelId: "chair", version: 2, error: .damaged)),
      "pendingOffASurface": (pending("mirror", .wall, false), nil),
      "pendingReady": (pending("chair", .floor, true), nil),
      "selected": (ArEditorState(placed: [chair, other], mode: .selected(itemId: "b")), nil),
      "moved": (ArEditorState(placed: [chair]), .moved(chair)),
      "rotated": (ArEditorState(placed: [chair]), .rotated(chair)),
      "deleted": (ArEditorState(), .deleted(chair)),
    ]
    XCTAssertEqual(
      actual.mapValues { $0.0.wire(with: $0.1) } as NSDictionary, expected as? NSDictionary)
  }

  func test_arPlacement_addAModelFromTheCatalog_modelFromDart() {
    let wire: [String: Any] = [
      "modelId": "lamp", "version": 3, "surface": "ceiling", "canHoldItems": false,
      "canBePlacedOnItem": true,
    ]
    XCTAssertEqual(
      EditorModel(wire: wire),
      EditorModel(
        modelId: "lamp", version: 3, surface: .ceiling, canHoldItems: false, canBePlacedOnItem: true
      ))
    XCTAssertNil(EditorModel(wire: wire.merging(["surface": "roof"]) { $1 }))
  }

  func test_arPlacement_addAModelFromTheCatalog_modelCannotBeShown() throws {
    let id = try XCTUnwrap(editor.addModel(testModel(.floor)))
    XCTAssertNil(editor.addModel(testModel(.wall)), "one model at a time")
    editor.modelFailed(id: id, error: .damaged)

    XCTAssertEqual(
      states, [ArEditorState(mode: .loading(modelId: "model")), ArEditorState()])
    XCTAssertEqual(events, [.loadFailed(modelId: "model", version: 2, error: .damaged)])
  }

  func test_arPlacement_cancelAPendingModel_cancelledWhileLoading() throws {
    let box = ModelBox(min: [-1, 0, -1], max: [1, 1, 1])
    let cancelled = try XCTUnwrap(editor.addModel(testModel(.floor)))
    editor.cancelPlacement()
    let next = try XCTUnwrap(editor.addModel(testModel(.wall)))

    editor.modelLoaded(id: cancelled, box: box)
    editor.modelFailed(id: cancelled, error: .damaged)
    XCTAssertEqual(editor.mode, .loading(id: next, testModel(.wall)))
    XCTAssertEqual(events, [])
  }

  func test_arPlacement_placementReticle_dartIsToldOnlyAboutChanges() throws {
    let id = try XCTUnwrap(editor.addModel(testModel(.floor)))
    editor.modelLoaded(id: id, box: ModelBox(min: [-1, 0, -1], max: [1, 1, 1]))
    look([floor])
    look([floor], at: [0.5, 0, -2])
    look([])

    XCTAssertEqual(
      states.compactMap { state -> [Bool]? in
        guard case .pending(_, _, let fits, let canConfirm) = state.mode else { return nil }
        return [fits, canConfirm]
      }, [[false, false], [true, false], [true, true], [false, false]])
  }

  /// A chair of 0.5 x 0.8 x 0.5 m at (0, 0, -2).
  private func placeChair() throws {
    let id = try XCTUnwrap(editor.addModel(testModel(.floor)))
    editor.modelLoaded(id: id, box: ModelBox(min: [-0.25, 0, -0.25], max: [0.25, 0.8, 0.25]))
    look([floor])
    XCTAssertTrue(editor.confirmPlacement())
  }

  func test_arPlacement_moveAPlacedModel_modelFollowsWhenThePhoneMoves() throws {
    try placeChair()
    let camera = testCamera(from: [0, 1.5, 0], to: [0, 0, -2])
    let touch = try XCTUnwrap(camera.project([0, 0.4, -2]))
    // The movement is noticed a little later than the touch: no jump.
    editor.beginDrag(from: touch, at: touch + [0.3, 0.3])
    editor.drag(to: touch + [0.3, 0.3])
    look([floor])
    XCTAssertLessThan(distance(editor.items[0].pose.position, [0, 0, -2]), 1e-6)

    look([floor], at: [1, 0, -2])
    editor.endGesture()
    XCTAssertLessThan(distance(editor.items[0].pose.position, [1, 0, -2]), 1e-3)
    XCTAssertEqual(events.map { $0.wire["type"] as? String }, ["placed", "moved"])
  }

  func test_arPlacement_rotateAPlacedModel_oneFingerOnTheModelIsEnough() throws {
    try placeChair()
    editor.beginRotation(at: [[0.9, 0.9], [-0.9, 0.9]])
    editor.rotate(clockwise: 1)
    editor.endGesture()
    XCTAssertEqual(editor.items[0].pose.yaw, 0)

    editor.beginRotation(at: [[0.9, 0.9], .zero])
    editor.rotate(clockwise: 0.25)
    editor.rotate(clockwise: 0.25)
    editor.endGesture()
    XCTAssertEqual(editor.items[0].pose.yaw, -0.5)
    XCTAssertEqual(events.map { $0.wire["type"] as? String }, ["placed", "rotated"])
  }

  // MARK: RealityKit

  private func load(_ usdz: SyntheticUsdz) async throws -> Entity {
    let file = FileManager.default.temporaryDirectory
      .appendingPathComponent("\(UUID().uuidString).usdz")
    try usdz.data.write(to: file)
    defer { try? FileManager.default.removeItem(at: file) }
    return try await ModelFileChecker.model(file)
  }

  private func add(_ entity: Entity, to scene: EditorScene, _ surface: ModelSurface) throws {
    let id = try XCTUnwrap(editor.addModel(testModel(surface)))
    editor.modelLoaded(id: id, box: scene.add(entity, id: id))
  }

  private func parts(_ entity: Entity) -> [ModelComponent] {
    let own = entity.components[ModelComponent.self] as ModelComponent?
    return [own].compactMap { $0 } + entity.children.flatMap(parts)
  }

  /// A model of every type with the origin of the file conventions.
  func test_arPlacement_modelsAreShownAtRealWorldScale_everyTypeKeepsItsSizeAndOrigin() async throws
  {
    let cases:
      [(ModelSurface, SIMD3<Float>, SIMD3<Float>, DetectedPlane, SIMD3<Double>, BoundingBox)] = [
        (
          .floor, [2, 0.8, 0.9], [0, 0.4, 0], floor, [0, 0, -2],
          BoundingBox(min: [-1, 0, -2.45], max: [1, 0.8, -1.55])
        ),
        (
          .wall, [0.6, 1, 0.04], [0, 0, 0.02],
          DetectedPlane(
            normal: [-1, 0, 0], extent: [4, 3],
            boundary: [[2, 0, -4], [2, 0, 0], [2, 3, 0], [2, 3, -4]]),
          [2, 1.5, -2], BoundingBox(min: [1.96, 1, -2.3], max: [2, 2, -1.7])
        ),
        (
          .ceiling, [0.4, 0.6, 0.4], [0, -0.3, 0],
          DetectedPlane(
            normal: [0, -1, 0], extent: [6, 6],
            boundary: [[-3, 2.6, -5], [3, 2.6, -5], [3, 2.6, 1], [-3, 2.6, 1]]),
          [0, 2.6, -1], BoundingBox(min: [-0.2, 2, -1.2], max: [0.2, 2.6, -0.8])
        ),
      ]
    for (surface, size, center, plane, target, expected) in cases {
      let scene = EditorScene()
      // Model I/O writes centimeters, the catalog meters: RealityKit uses the unit
      // of the file.
      let entity = try await load(try SyntheticUsdz(size: size * 100, center: center * 100))
      try add(entity, to: scene, surface)
      look([plane], at: target)
      XCTAssertTrue(editor.confirmPlacement(), "\(surface)")
      scene.update(editor)

      let bounds = entity.visualBounds(relativeTo: nil)
      XCTAssertLessThan(distance(bounds.min, expected.min), 1e-3, "\(surface): \(bounds)")
      XCTAssertLessThan(distance(bounds.max, expected.max), 1e-3, "\(surface): \(bounds)")
      let material = parts(entity).first?.materials.first as? PhysicallyBasedMaterial
      XCTAssertNotNil(material?.baseColor.texture, "\(surface)")
      editor = ArEditorModel { _, _ in }
    }
  }

  func test_arPlacement_confirmPlacement_pendingModelIsTranslucentPlacedIsNot() async throws {
    let scene = EditorScene()
    let entity = try await load(try SyntheticUsdz())
    func isOpaque() throws -> Bool {
      let material = try XCTUnwrap(parts(entity).first?.materials.first as? PhysicallyBasedMaterial)
      if case .opaque = material.blending { return true }
      return false
    }
    func frames() -> [SurfaceFrame] { scene.root.children.compactMap { $0 as? SurfaceFrame } }

    try add(entity, to: scene, .floor)
    look([])
    scene.update(editor)
    XCTAssertFalse(try isOpaque())
    XCTAssertEqual(frames().map(\.fits), [false])

    look([floor])
    scene.update(editor)
    XCTAssertEqual(frames().map(\.fits), [true])

    XCTAssertTrue(editor.confirmPlacement())
    scene.update(editor)
    XCTAssertTrue(try isOpaque())
    XCTAssertEqual(frames(), [])
  }

  func test_arPlacement_selectAPlacedModel_selectedModelIsHighlighted() async throws {
    let scene = EditorScene()
    let entity = try await load(try SyntheticUsdz())
    func intensity() -> Float? {
      (parts(entity).first?.materials.first as? PhysicallyBasedMaterial)?.emissiveIntensity
    }
    try add(entity, to: scene, .floor)
    look([floor])
    XCTAssertTrue(editor.confirmPlacement())
    scene.update(editor)
    let before = intensity()

    editor.longPress(at: .zero)
    scene.update(editor)
    XCTAssertEqual(intensity(), 0.3)
    XCTAssertEqual(scene.root.children.count, 2, "the model and its frame")

    editor.done()
    scene.update(editor)
    XCTAssertEqual(intensity(), before)
    XCTAssertEqual(scene.root.children.count, 1)

    editor.longPress(at: .zero)
    editor.deleteSelected()
    scene.update(editor)
    XCTAssertEqual(scene.root.children.count, 0)
  }

  /// `ar-session-setup`, "Limited tracking in the editor".
  func test_arSessionSetup_limitedTrackingInTheEditor_modelsAreHidden() {
    let scene = EditorScene()
    look([floor])
    scene.update(editor)
    XCTAssertTrue(scene.root.isEnabled)

    editor.onFrame(timeMillis: time, camera: nil, planes: [])
    scene.update(editor)
    XCTAssertFalse(scene.root.isEnabled)
  }

  func test_arPlacement_placementReticle_goodAndBadDifferInShape() {
    let half = SIMD2<Float>(0.5, 0.3)
    XCTAssertEqual(SurfaceFrame.closedFrame(half).count, 4)
    XCTAssertEqual(SurfaceFrame.cornersWithCross(half).count, 10)
  }
}
