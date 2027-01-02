import Foundation
import simd

/// What RoomPlan has recognized, without its types: `CapturedRoom` cannot be made
/// in a test. World coordinates of ARKit: meters, Y up, right-handed.
struct ScannedRoom {
  var walls: [Surface] = []
  var doors: [Surface] = []
  var windows: [Surface] = []
  var openings: [Surface] = []
  var floors: [Surface] = []
  var objects: [Object] = []

  /// A box around its own origin: X to the side, Y up. A floor lies in its X and Y.
  struct Surface {
    var id: UUID
    var transform: simd_double4x4
    var size: SIMD3<Double>
    var wallId: UUID?
    var curve: Curve?
    /// In the coordinates of the surface; empty for a rectangle.
    var corners: [SIMD3<Double>] = []
  }

  /// An arc in the X and Z of the surface, radians from X to Z. Seen in the USDZ
  /// export of RoomPlan: the width of a curved surface does not count.
  struct Curve {
    var center: SIMD2<Double>
    var radius, startAngle, endAngle: Double
  }

  struct Object {
    var id: UUID
    var category: RoomModel.ObjectCategory
    var transform: simd_double4x4
    /// Width, height, depth.
    var size: SIMD3<Double>
  }
}

extension RoomModel {
  /// The axes of ARKit already are the axes of the model: only Y is dropped.
  /// Whatever has a zero or broken size is left out (`room-model/README.md`).
  init(_ room: ScannedRoom) {
    let scannedWalls = room.walls.filter(\.isUsable)
    // Without a floor the lowest wall stands on it.
    let floorLevel =
      room.floors.first.map(\.transform.center.y)
      ?? scannedWalls.map { $0.transform.center.y - $0.size.y / 2 }.min() ?? 0
    let walls = scannedWalls.map { wall in
      Wall(
        id: wall.id.lowercase, start: Point(wall.start), end: Point(wall.end),
        height: wall.size.y)
    }

    func openings(_ surfaces: [ScannedRoom.Surface], _ type: OpeningType) -> [Opening] {
      surfaces.filter(\.isUsable).compactMap { surface in
        let center = surface.transform.center
        let own = walls.first { $0.id == surface.wallId?.lowercase }
        guard
          let wall = own
            ?? walls.min(by: { $0.distance(to: center) < $1.distance(to: center) })
        else { return nil }
        return Opening(
          id: surface.id.lowercase, wallId: wall.id, type: type, offset: wall.offset(of: center),
          width: surface.size.x, height: surface.size.y,
          // A door starts at the floor.
          sillHeight: type == .door ? nil : max(0, center.y - surface.size.y / 2 - floorLevel))
      }
    }

    self.init(
      walls: walls,
      openings: openings(room.doors, .door) + openings(room.windows, .window)
        + openings(room.openings, .opening),
      objects: room.objects.compactMap(Object.init),
      floorOutline: room.floors.first.flatMap(Self.outline))
  }

  private static func outline(_ floor: ScannedRoom.Surface) -> [Point]? {
    var corners = floor.corners
    if corners.isEmpty {
      let half = floor.size / 2
      guard half.x > 0, half.y > 0 else { return nil }
      corners = [
        [-half.x, -half.y, 0], [half.x, -half.y, 0], [half.x, half.y, 0], [-half.x, half.y, 0],
      ]
    }
    var points = corners.map { corner in
      let world = floor.transform * SIMD4(corner, 1)
      return Point(SIMD3(world.x, world.y, world.z))
    }
    if points.count > 1, points.first == points.last { points.removeLast() }
    // It is optional: a broken one must not lose the walls.
    guard (3...200).contains(points.count), points.allSatisfy(\.isUsable) else { return nil }
    return points
  }
}

extension RoomModel.Object {
  fileprivate init?(_ object: ScannedRoom.Object) {
    guard isUsable(object.transform), isUsable(object.size.x), isUsable(object.size.y),
      isUsable(object.size.z)
    else { return nil }
    let side = object.transform.columns.0
    self.init(
      id: object.id.lowercase, category: object.category,
      position: RoomModel.Point(object.transform.center),
      // At r the width goes along (cos r, -sin r).
      rotation: atan2(-side.z, side.x),
      width: object.size.x, depth: object.size.z, height: object.size.y)
  }
}

extension RoomModel.Point {
  fileprivate init(_ world: SIMD3<Double>) {
    self.init(x: world.x, z: world.z)
  }

  fileprivate var isUsable: Bool { abs(x) <= 100 && abs(z) <= 100 }
}

extension RoomModel.Wall {
  private var along: SIMD2<Double> { [end.x - start.x, end.z - start.z] }

  /// Of the nearest point of the wall, from its start.
  fileprivate func offset(of point: SIMD3<Double>) -> Double {
    let length = simd_length(along)
    let offset = simd_dot([point.x - start.x, point.z - start.z], along) / length
    return min(max(offset, 0), length)
  }

  fileprivate func distance(to point: SIMD3<Double>) -> Double {
    let nearest = simd_normalize(along) * offset(of: point)
    return simd_distance([point.x - start.x, point.z - start.z], nearest)
  }
}

extension ScannedRoom.Surface {
  /// The thickness is 0 in RoomPlan.
  fileprivate var isUsable: Bool {
    ar_bridge.isUsable(transform) && ar_bridge.isUsable(size.x) && ar_bridge.isUsable(size.y)
      && RoomModel.Point(start) != RoomModel.Point(end)
  }

  /// The middle of the left edge.
  fileprivate var start: SIMD3<Double> {
    world(curve.map { $0.point($0.startAngle) } ?? [-size.x / 2, 0])
  }

  /// The middle of the right edge.
  fileprivate var end: SIMD3<Double> {
    world(curve.map { $0.point($0.endAngle) } ?? [size.x / 2, 0])
  }

  private func world(_ point: SIMD2<Double>) -> SIMD3<Double> {
    let world = transform * SIMD4(point.x, 0, point.y, 1)
    return [world.x, world.y, world.z]
  }
}

extension ScannedRoom.Curve {
  fileprivate func point(_ angle: Double) -> SIMD2<Double> {
    center + radius * SIMD2(cos(angle), sin(angle))
  }
}

private func isUsable(_ size: Double) -> Bool { size > 0 && size.isFinite }

private func isUsable(_ transform: simd_double4x4) -> Bool {
  let c = transform.columns
  return (c.0 + c.1 + c.2 + c.3).sum().isFinite
}

extension simd_double4x4 {
  fileprivate var center: SIMD3<Double> { [columns.3.x, columns.3.y, columns.3.z] }
}

extension UUID {
  fileprivate var lowercase: String { uuidString.lowercased() }
}
