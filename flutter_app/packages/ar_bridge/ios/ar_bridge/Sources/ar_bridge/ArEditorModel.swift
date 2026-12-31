import Foundation
import simd

/// A model in the scene, placed or pending.
struct SceneItem: Equatable {
  let id: String
  let model: EditorModel
  let box: ModelBox
  /// In the world. Slice 7b adds the item it stands on.
  var pose: ItemPose
}

/// Where the center of the screen meets the room.
struct Reticle: Equatable {
  let position: SIMD3<Double>
  /// Out of the surface; to the user when there is none.
  let normal: SIMD3<Double>
  let fits: Bool
}

/// The editor without ARKit and RealityKit: which models there are, where they
/// stand and what the gestures do. `ArKitSession` feeds it and draws the result.
///
/// Screen points are those of `ScreenCamera`. Whatever does not fit the mode
/// does nothing.
final class ArEditorModel {
  /// How long the reticle has to stay on one suitable surface.
  static let confirmAfterMillis = 800
  /// Where the pending model hangs while there is no surface.
  static let distanceWithoutSurface = 1.5

  enum Mode: Equatable {
    case idle
    case loading(id: String, EditorModel)
    case pending(SceneItem, Reticle)
    case selected(id: String)
  }

  private enum Gesture {
    /// `offset` from the finger to the origin of the model on the screen.
    case drag(id: String, finger: SIMD2<Double>, offset: SIMD2<Double>, hasChanged: Bool)
    case rotation(id: String, hasChanged: Bool)
  }

  private(set) var items: [SceneItem] = []
  private(set) var mode = Mode.idle

  private var camera: ScreenCamera?
  private var planes: [DetectedPlane] = []
  private var now = 0
  private var fitting: (since: Int, hit: SurfaceHit)?
  private var gesture: Gesture?
  private var sent = ArEditorState()
  private let onUpdate: (ArEditorState, ArEditorEvent?) -> Void

  init(onUpdate: @escaping (ArEditorState, ArEditorEvent?) -> Void) {
    self.onUpdate = onUpdate
  }

  /// With limited tracking the models are hidden and the gestures are off.
  var isVisible: Bool { camera != nil }

  /// Call for every frame, and with a nil `camera` when tracking is not normal
  /// or the session is interrupted.
  func onFrame(timeMillis: Int, camera: ScreenCamera?, planes: [DetectedPlane]) {
    now = timeMillis
    self.camera = camera
    self.planes = planes
    if camera == nil { endGesture() }
    aim()
    // The phone moves too.
    moveToFinger()
    publish()
  }

  // MARK: Commands

  /// The id for `modelLoaded` and `modelFailed`; nil when no model can be added
  /// now.
  func addModel(_ model: EditorModel) -> String? {
    guard mode == .idle else { return nil }
    endGesture()
    let id = UUID().uuidString
    mode = .loading(id: id, model)
    publish()
    return id
  }

  func modelLoaded(id: String, box: ModelBox) {
    guard case .loading(id, let model) = mode else { return }
    let item = SceneItem(id: id, model: model, box: box, pose: ItemPose(position: .zero, yaw: 0))
    mode = .pending(item, Reticle(position: .zero, normal: [0, 1, 0], fits: false))
    fitting = nil
    aim()
    publish()
  }

  func modelFailed(id: String, error: ModelLoadError) {
    guard case .loading(id, let model) = mode else { return }
    mode = .idle
    publish(.loadFailed(modelId: model.modelId, version: model.version, error: error))
  }

  /// Also stops waiting for a model that is still loading.
  func cancelPlacement() {
    switch mode {
    case .loading, .pending: mode = .idle
    case .idle, .selected: return
    }
    publish()
  }

  func confirmPlacement() -> Bool {
    guard case .pending(let item, _) = mode, canConfirm else { return false }
    items.append(item)
    mode = .idle
    publish(.placed(item.placed))
    return true
  }

  func done() {
    guard case .selected = mode else { return }
    mode = .idle
    publish()
  }

  func deleteSelected() {
    guard case .selected(let id) = mode, let item = items.first(where: { $0.id == id }) else {
      return
    }
    items.removeAll { $0.id == id }
    mode = .idle
    publish(.deleted(item.placed))
  }

  // MARK: Gestures

  func longPress(at point: SIMD2<Double>) {
    guard let item = item(at: point) else { return }
    endGesture()
    mode = .selected(id: item.id)
    publish()
  }

  /// `touch` is where the finger met the screen, `finger` where it is when the
  /// movement is noticed. From there the origin of the model moves over the
  /// screen exactly like the finger: no jump, wherever the finger holds it.
  func beginDrag(from touch: SIMD2<Double>, at finger: SIMD2<Double>) {
    guard gesture == nil, let item = item(at: touch) else { return }
    // An origin behind the camera cannot follow, then the model comes to the
    // finger itself.
    let offset = camera?.project(item.pose.position).map { $0 - finger } ?? .zero
    gesture = .drag(id: item.id, finger: finger, offset: offset, hasChanged: false)
  }

  func drag(to finger: SIMD2<Double>) {
    guard case .drag(let id, _, let offset, let hasChanged) = gesture else { return }
    gesture = .drag(id: id, finger: finger, offset: offset, hasChanged: hasChanged)
    moveToFinger()
  }

  private func moveToFinger() {
    guard case .drag(let id, let finger, let offset, _) = gesture, let camera,
      let index = items.firstIndex(where: { $0.id == id })
    else { return }
    let item = items[index]
    guard let hit = SurfaceHit.first(of: planes, along: camera.ray(through: finger + offset)),
      hit.surface == item.model.surface, distance(hit.position, item.pose.position) > 1e-6
    else { return }
    items[index].pose.position = hit.position
    if hit.surface == .wall {
      items[index].pose = ItemPose(position: hit.position, front: hit.normal)
    }
    gesture = .drag(id: id, finger: finger, offset: offset, hasChanged: true)
  }

  /// One of the fingers has to touch the model.
  func beginRotation(at fingers: [SIMD2<Double>]) {
    guard gesture == nil, let item = fingers.lazy.compactMap(item(at:)).first,
      item.model.surface != .wall
    else { return }
    gesture = .rotation(id: item.id, hasChanged: false)
  }

  /// Turns the model with the fingers: a floor is seen from above, a ceiling
  /// from below. Radians since the last call.
  func rotate(clockwise angle: Double) {
    guard case .rotation(let id, _) = gesture, angle != 0,
      let index = items.firstIndex(where: { $0.id == id })
    else { return }
    items[index].pose.yaw += items[index].model.surface == .ceiling ? angle : -angle
    gesture = .rotation(id: id, hasChanged: true)
  }

  func endGesture() {
    let ended = gesture
    gesture = nil
    switch ended {
    case .drag(let id, _, _, true):
      if let item = items.first(where: { $0.id == id }) { publish(.moved(item.placed)) }
    case .rotation(let id, true):
      if let item = items.first(where: { $0.id == id }) { publish(.rotated(item.placed)) }
    default: break
    }
  }

  /// The nearest placed model under the point, when gestures are allowed.
  private func item(at point: SIMD2<Double>) -> SceneItem? {
    guard mode == .idle, let ray = camera?.ray(through: point) else { return nil }
    return items.compactMap { item in
      item.box.distance(along: ray, at: item.pose).map { (item, $0) }
    }.min { $0.1 < $1.1 }?.0
  }

  // MARK: Pending model

  private var canConfirm: Bool {
    fitting.map { now - $0.since >= Self.confirmAfterMillis } ?? false
  }

  /// Puts the pending model where the center of the screen looks.
  private func aim() {
    guard case .pending(var item, let reticle) = mode else { return }
    guard let camera else {
      fitting = nil
      mode = .pending(
        item, Reticle(position: reticle.position, normal: reticle.normal, fits: false))
      return
    }
    let ray = camera.ray(through: .zero)
    let hit = SurfaceHit.first(of: planes, along: ray)
    let position = hit?.position ?? ray.origin + ray.direction * Self.distanceWithoutSurface
    let fits = hit.map { $0.surface == item.model.surface && $0.isLargeEnough } ?? false
    if fits, let hit {
      // Another surface starts the time again.
      let since = fitting.flatMap { hit.continues($0.hit) ? $0.since : nil }
      fitting = (since ?? now, hit)
    } else {
      fitting = nil
    }
    // The front looks at the user, on a wall away from the wall.
    var front = -camera.pose.horizontalHeading
    if let hit, item.model.surface == .wall, hit.surface == .wall { front = hit.normal }
    item.pose = ItemPose(position: position, front: front)
    mode = .pending(
      item, Reticle(position: position, normal: hit?.normal ?? -ray.direction, fits: fits))
  }

  // MARK: Dart

  private var state: ArEditorState {
    let shown: ArEditorState.Mode =
      switch mode {
      case .idle: .idle
      case .loading(_, let model): .loading(modelId: model.modelId)
      case .pending(let item, let reticle):
        .pending(
          modelId: item.model.modelId, surface: item.model.surface, surfaceFits: reticle.fits,
          canConfirm: canConfirm)
      case .selected(let id): .selected(itemId: id)
      }
    return ArEditorState(placed: items.map(\.placed), mode: shown)
  }

  private func publish(_ event: ArEditorEvent? = nil) {
    let state = state
    guard state != sent || event != nil else { return }
    sent = state
    onUpdate(state, event)
  }
}

extension SceneItem {
  fileprivate var placed: ArEditorState.Placed {
    .init(itemId: id, modelId: model.modelId, version: model.version)
  }
}
