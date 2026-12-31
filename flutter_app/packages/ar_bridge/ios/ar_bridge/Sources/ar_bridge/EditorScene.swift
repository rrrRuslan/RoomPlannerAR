import RealityKit
import UIKit

/// Draws an `ArEditorModel`: the models at real size, the pending one
/// translucent on its reticle, the selected one bright with a frame.
@MainActor
final class EditorScene {
  let root = AnchorEntity(world: .zero)

  private var models: [String: ModelView] = [:]
  private var reticle: SurfaceFrame?
  private var selection: SurfaceFrame?

  /// The bounds of the file; its origin stays where the file has it.
  func add(_ entity: Entity, id: String) -> ModelBox {
    let view = ModelView(entity)
    view.isEnabled = false
    root.addChild(view)
    models[id] = view
    let bounds = entity.visualBounds(relativeTo: view)
    return ModelBox(min: SIMD3<Double>(bounds.min), max: SIMD3<Double>(bounds.max))
  }

  func update(_ editor: ArEditorModel) {
    root.isEnabled = editor.isVisible
    var shown = Set<String>()
    var selected: SceneItem?
    for item in editor.items {
      let isSelected = editor.mode == .selected(id: item.id)
      if isSelected { selected = item }
      show(item, isSelected ? .highlighted : .normal)
      shown.insert(item.id)
    }
    if case .pending(let item, let place) = editor.mode {
      show(item, .translucent)
      shown.insert(item.id)
      Self.show(&reticle, in: root, for: item, at: place)
    } else {
      Self.hide(&reticle)
    }
    if let selected {
      let place = Reticle(
        position: selected.pose.position, normal: selected.supportNormal, fits: true)
      Self.show(&selection, in: root, for: selected, at: place)
    } else {
      Self.hide(&selection)
    }
    for (id, view) in models where !shown.contains(id) {
      view.removeFromParent()
      models[id] = nil
    }
  }

  private func show(_ item: SceneItem, _ look: ModelView.Look) {
    guard let view = models[item.id] else { return }
    view.isEnabled = true
    view.look = look
    view.transform = Transform(
      rotation: simd_quatf(vector: SIMD4<Float>(item.pose.orientation.vector)),
      translation: SIMD3<Float>(item.pose.position))
  }

  private static func show(
    _ frame: inout SurfaceFrame?, in root: Entity, for item: SceneItem, at place: Reticle
  ) {
    let size = item.footprint
    if frame?.size != size {
      frame?.removeFromParent()
      let new = SurfaceFrame(size: size)
      root.addChild(new)
      frame = new
    }
    frame?.fits = place.fits
    // Its Y axis goes out of the surface, its Z axis along the depth of the
    // model, on a wall up.
    let up = SIMD3<Double>(0, 1, 0)
    let along = abs(dot(place.normal, up)) > 0.7 ? item.pose.front : up
    let right = normalize(cross(place.normal, along))
    let axes = simd_double3x3(right, place.normal, cross(right, place.normal))
    frame?.transform = Transform(
      rotation: simd_quatf(vector: SIMD4<Float>(simd_quatd(axes).vector)),
      translation: SIMD3<Float>(place.position))
  }

  private static func hide(_ frame: inout SurfaceFrame?) {
    frame?.removeFromParent()
    frame = nil
  }
}

extension SceneItem {
  /// The part of the surface that the model takes, for the frames.
  fileprivate var footprint: SIMD2<Float> {
    let size = SIMD3<Float>(box.size)
    return model.surface == .wall ? [size.x, size.y] : [size.x, size.z]
  }

  fileprivate var supportNormal: SIMD3<Double> {
    switch model.surface {
    case .floor: [0, 1, 0]
    case .wall: pose.front
    case .ceiling: [0, -1, 0]
    }
  }
}

/// A loaded model with its own materials and their changed copies.
@MainActor
final class ModelView: Entity {
  enum Look { case normal, translucent, highlighted }

  /// How much of the pending model covers the room.
  private static let pendingOpacity: Float = 0.5
  private static let highlight: Float = 0.3

  private var parts: [(entity: Entity, model: ModelComponent)] = []

  var look = Look.normal {
    didSet { if look != oldValue { applyLook() } }
  }

  required init() { super.init() }

  convenience init(_ entity: Entity) {
    self.init()
    addChild(entity)
    collectParts(entity)
  }

  private func collectParts(_ entity: Entity) {
    if let model = entity.components[ModelComponent.self] as ModelComponent? {
      parts.append((entity, model))
    }
    entity.children.forEach(collectParts)
  }

  private func applyLook() {
    for (entity, original) in parts {
      var model = original
      model.materials = original.materials.map(changed)
      entity.components.set(model)
    }
  }

  private func changed(_ material: any Material) -> any Material {
    // USDZ files have no other materials.
    guard var material = material as? PhysicallyBasedMaterial else { return material }
    switch look {
    case .normal: break
    case .translucent:
      // Glass stays as it is.
      if case .opaque = material.blending {
        material.blending = .transparent(opacity: .init(scale: Self.pendingOpacity))
      }
    case .highlighted:
      material.emissiveColor = .init(color: .white)
      material.emissiveIntensity = Self.highlight
    }
    return material
  }
}

/// The reticle under the pending model and the frame of the selected one, in
/// its XZ plane. A closed frame is a good surface; corners with a cross are a
/// bad one, so the difference is not only the color.
@MainActor
final class SurfaceFrame: Entity {
  /// Meters. Only looks: nothing is placed by these numbers.
  private static let margin: Float = 0.05
  private static let minSide: Float = 0.3
  private static let line: Float = 0.02
  private static let outline: Float = 0.008

  private(set) var size = SIMD2<Float>()
  private let good = Entity()
  private let bad = Entity()

  var fits = false {
    didSet {
      good.isEnabled = fits
      bad.isEnabled = !fits
    }
  }

  required init() { super.init() }

  convenience init(size: SIMD2<Float>) {
    self.init()
    self.size = size
    let half = max(size + 2 * Self.margin, SIMD2(repeating: Self.minSide)) / 2
    // The tokens success and error of the dark theme: the camera is under them.
    Self.draw(
      Self.closedFrame(half),
      UIColor(red: 0x85 / 255, green: 0xBD / 255, blue: 0x7C / 255, alpha: 1),
      in: good)
    Self.draw(
      Self.cornersWithCross(half),
      UIColor(red: 1, green: 0x6D / 255, blue: 0x6D / 255, alpha: 1), in: bad)
    good.isEnabled = false
    addChild(good)
    addChild(bad)
  }

  typealias Line = (from: SIMD2<Float>, to: SIMD2<Float>)

  static func closedFrame(_ half: SIMD2<Float>) -> [Line] {
    let corners: [SIMD2<Float>] = [-half, [half.x, -half.y], half, [-half.x, half.y]]
    return corners.indices.map { (corners[$0], corners[($0 + 1) % 4]) }
  }

  static func cornersWithCross(_ half: SIMD2<Float>) -> [Line] {
    let arm = half.min() / 2
    let corners = [SIMD2<Float>(-1, -1), [1, -1], [1, 1], [-1, 1]].flatMap { side -> [Line] in
      let corner = side * half
      return [(corner, corner - [side.x * arm, 0]), (corner, corner - [0, side.y * arm])]
    }
    let cross: Float = 0.08
    return corners + [([-cross, -cross], [cross, cross]), ([-cross, cross], [cross, -cross])]
  }

  /// Dark edges keep the lines visible on a floor of any color.
  private static func draw(_ lines: [Line], _ color: UIColor, in parent: Entity) {
    let dark = UIColor(red: 2 / 255, green: 2 / 255, blue: 3 / 255, alpha: 1)
    for (width, height, color) in [(line + 2 * outline, 0.002, dark), (line, 0.004, color)]
      as [(Float, Float, UIColor)]
    {
      guard let mesh = try? MeshResource.generate(from: [strips(lines, width: width)]) else {
        continue
      }
      let entity = ModelEntity(mesh: mesh, materials: [UnlitMaterial(color: color)])
      entity.position.y = height
      parent.addChild(entity)
    }
  }

  private static func strips(_ lines: [Line], width: Float) -> MeshDescriptor {
    var positions: [SIMD3<Float>] = []
    var triangles: [UInt32] = []
    for line in lines {
      let along = normalize(line.to - line.from) * width / 2
      let side = SIMD2(-along.y, along.x)
      let first = UInt32(positions.count)
      for point in [
        line.from - along - side, line.to + along - side, line.to + along + side,
        line.from - along + side,
      ] {
        positions.append([point.x, 0, point.y])
      }
      // Both faces.
      triangles += [0, 1, 2, 0, 2, 3, 0, 2, 1, 0, 3, 2].map { first + $0 }
    }
    var mesh = MeshDescriptor()
    mesh.positions = MeshBuffers.Positions(positions)
    mesh.primitives = .triangles(triangles)
    return mesh
  }
}
