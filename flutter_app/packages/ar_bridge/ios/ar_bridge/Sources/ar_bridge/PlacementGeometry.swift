import Foundation
import simd

/// Where a model stands; the names of `Placement.surface` in the contract.
enum ModelSurface: String {
  case floor, wall, ceiling
}

struct Ray {
  let origin: SIMD3<Double>
  /// A unit vector.
  let direction: SIMD3<Double>
}

/// What the camera of one frame shows. Points of the screen are from -1 to 1:
/// x to the right, y up, zero in the center.
struct ScreenCamera {
  let pose: CameraPose
  let viewProjection: simd_double4x4

  func ray(through point: SIMD2<Double>) -> Ray {
    let deep = viewProjection.inverse * SIMD4(point.x, point.y, 0.5, 1)
    let target = SIMD3(deep.x, deep.y, deep.z) / deep.w
    return Ray(origin: pose.position, direction: normalize(target - pose.position))
  }

  /// Nil behind the camera.
  func project(_ position: SIMD3<Double>) -> SIMD2<Double>? {
    let clip = viewProjection * SIMD4(position, 1)
    guard clip.w > 0.05 else { return nil }
    return SIMD2(clip.x, clip.y) / clip.w
  }
}

/// A real surface found by the platform. Meters, Y up.
///
/// The rules and numbers of this file and of `ArEditorModel` have to be the same
/// as in `android/core/ar`, package `placement`; README.md, "Placement rules".
struct DetectedPlane {
  /// Both sides have to be at least this long (`ar-placement`).
  static let minSide = 0.4
  /// How exactly a horizontal or vertical plane has to lie, as a cosine.
  private static let horizontalNormal = 0.9
  private static let verticalNormal = 0.1

  /// The unit vector out of the surface.
  let normal: SIMD3<Double>
  /// Length and width of the found part.
  let extent: SIMD2<Double>
  /// The outline of the found part.
  let boundary: [SIMD3<Double>]
  /// False for a horizontal plane that is not yet known to be a floor or a
  /// ceiling: then it is a floor from above and a ceiling from below.
  var isFacingKnown = true

  var isLargeEnough: Bool { extent.min() >= Self.minSide }

  var surface: ModelSurface? {
    if normal.y >= Self.horizontalNormal { return .floor }
    if normal.y <= -Self.horizontalNormal { return .ceiling }
    return abs(normal.y) <= Self.verticalNormal ? .wall : nil
  }

  /// Horizontal surfaces are not seen from behind. A wall is: its normal then
  /// points to the user.
  func hit(_ ray: Ray) -> SurfaceHit? {
    guard let first = boundary.first else { return nil }
    if !isFacingKnown {
      let isSeenFromBehind = dot(ray.origin - first, normal) < 0
      return DetectedPlane(
        normal: isSeenFromBehind ? -normal : normal, extent: extent, boundary: boundary
      ).hit(ray)
    }
    let towards = dot(ray.direction, normal)
    guard towards < -1e-3 || (surface == .wall && towards > 1e-3) else { return nil }
    let distance = dot(first - ray.origin, normal) / towards
    guard distance > 0 else { return nil }
    let position = ray.origin + ray.direction * distance
    guard contains(position) else { return nil }
    return SurfaceHit(
      position: position, normal: towards < 0 ? normal : -normal, distance: distance,
      surface: surface, isLargeEnough: isLargeEnough)
  }

  /// Even-odd rule on the two axes along which the plane is widest.
  private func contains(_ point: SIMD3<Double>) -> Bool {
    let size = abs(normal)
    func flat(_ p: SIMD3<Double>) -> SIMD2<Double> {
      if size.y >= max(size.x, size.z) { return [p.x, p.z] }
      return size.x >= size.z ? [p.y, p.z] : [p.x, p.y]
    }
    let target = flat(point)
    var isInside = false
    var previous = flat(boundary[boundary.count - 1])
    for corner in boundary {
      let current = flat(corner)
      if (current.y > target.y) != (previous.y > target.y),
        target.x < (previous.x - current.x) * (target.y - current.y) / (previous.y - current.y)
          + current.x
      {
        isInside.toggle()
      }
      previous = current
    }
    return isInside
  }
}

struct SurfaceHit {
  let position: SIMD3<Double>
  /// Points to the side of the user.
  let normal: SIMD3<Double>
  let distance: Double
  let surface: ModelSurface?
  let isLargeEnough: Bool

  /// The platform finds a floor in several parts: they are one surface.
  func continues(_ other: SurfaceHit) -> Bool {
    surface == other.surface && dot(normal, other.normal) > 0.95
      && abs(dot(position - other.position, other.normal)) < 0.05
  }

  /// What the ray meets first: a table or a wall hides the floor behind it.
  static func first(of planes: [DetectedPlane], along ray: Ray) -> SurfaceHit? {
    planes.compactMap { $0.hit(ray) }.min { $0.distance < $1.distance }
  }
}

/// Models stand upright, so one angle is enough. The position is the origin of
/// the file: the center of the bottom (floor), back (wall) or top (ceiling).
struct ItemPose: Equatable {
  var position: SIMD3<Double>
  /// Radians around the vertical, counterclockwise seen from above. At zero the
  /// front of the model looks along +Z.
  var yaw: Double

  init(position: SIMD3<Double>, yaw: Double) {
    self.position = position
    self.yaw = yaw
  }

  init(position: SIMD3<Double>, front: SIMD3<Double>) {
    self.init(position: position, yaw: atan2(front.x, front.z))
  }

  var front: SIMD3<Double> { [sin(yaw), 0, cos(yaw)] }

  var orientation: simd_quatd { simd_quatd(angle: yaw, axis: [0, 1, 0]) }
}

/// The bounds of a model in its own axes, meters.
struct ModelBox: Equatable {
  let min: SIMD3<Double>
  let max: SIMD3<Double>

  var size: SIMD3<Double> { max - min }

  /// The distance to the box of a model standing at `pose`; nil past it.
  func distance(along ray: Ray, at pose: ItemPose) -> Double? {
    let toModel = pose.orientation.inverse
    let origin = toModel.act(ray.origin - pose.position)
    let direction = toModel.act(ray.direction)
    var near = 0.0
    var far = Double.infinity
    for axis in 0..<3 {
      if abs(direction[axis]) < 1e-9 {
        guard (min[axis]...max[axis]).contains(origin[axis]) else { return nil }
        continue
      }
      let first = (min[axis] - origin[axis]) / direction[axis]
      let second = (max[axis] - origin[axis]) / direction[axis]
      near = Swift.max(near, Swift.min(first, second))
      far = Swift.min(far, Swift.max(first, second))
    }
    return near <= far ? near : nil
  }
}
