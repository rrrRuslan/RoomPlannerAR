import simd

/// The phone in world space: `forward` goes through the center of the screen,
/// `up` to its top edge (unit vectors). Meters, right-handed, Y up.
struct CameraPose: Equatable {
  let position: SIMD3<Double>
  let forward: SIMD3<Double>
  let up: SIMD3<Double>
}

/// The vertical square in front of the user that the center of the screen has
/// to pass over. `right` is horizontal, `normal` points back to the user.
///
/// The same logic as `ScanGrid.kt` in `android/core/ar`; change both together.
struct ScanGrid {
  /// Parameters from the old app (`add-ar-session-setup`, proposal.md), meters.
  static let size = 4.0
  static let distance = 2.5
  static let centerBelowCamera = 0.5
  /// Half of the width of the trace that the center of the screen leaves.
  static let brushRadius = 4.0 / 15
  static let cellsPerSide = 40
  /// Share of the covered cells that completes the scan and is shown as 100 %.
  static let completeCoverage = 0.97

  let center: SIMD3<Double>
  let right: SIMD3<Double>
  let normal: SIMD3<Double>
  private var covered = [Bool](repeating: false, count: cellsPerSide * cellsPerSide)
  private(set) var coveredCount = 0

  /// Placed by where the phone is and looks now, not by where the session started.
  init(inFrontOf camera: CameraPose) {
    let heading = Self.horizontalHeading(camera)
    center = camera.position + heading * Self.distance - [0, Self.centerBelowCamera, 0]
    right = [-heading.z, 0, heading.x]
    normal = -heading
  }

  /// From 0.0 to 1.0, never decreases.
  var progress: Double {
    min(Double(coveredCount) / (Double(covered.count) * Self.completeCoverage), 1)
  }

  /// `column` counts to the right, `row` counts up from the bottom edge.
  func isCovered(column: Int, row: Int) -> Bool { covered[row * Self.cellsPerSide + column] }

  /// Where the center of the screen meets the grid, in meters from its center,
  /// or nil when it looks past the grid.
  func aim(_ camera: CameraPose) -> SIMD2<Double>? {
    let towards = dot(camera.forward, normal)
    // Parallel to the grid. Both sides count: the user may walk around it.
    guard abs(towards) > 1e-6 else { return nil }
    let distance = dot(center - camera.position, normal) / towards
    let offset = camera.position + camera.forward * distance - center
    let point = SIMD2(dot(offset, right), offset.y)
    guard distance > 0, abs(point).max() <= Self.size / 2 else { return nil }
    return point
  }

  /// Marks the cells along the trace from the previous frame to this one, so
  /// quick moves leave no gaps.
  mutating func cover(from start: SIMD2<Double>, to end: SIMD2<Double>) {
    let trace = end - start
    let lengthSquared = length_squared(trace)
    for index in covered.indices where !covered[index] {
      let cell = SIMD2(Double(index % Self.cellsPerSide), Double(index / Self.cellsPerSide))
      let point = (cell + 0.5) * Self.size / Double(Self.cellsPerSide) - Self.size / 2
      let along =
        lengthSquared == 0 ? 0 : simd_clamp(dot(point - start, trace) / lengthSquared, 0, 1)
      if simd.distance(point, start + trace * along) <= Self.brushRadius {
        covered[index] = true
        coveredCount += 1
      }
    }
  }

  /// The horizontal direction from the user into the room. When the phone looks
  /// almost straight down or up, the top edge of the screen decides.
  private static func horizontalHeading(_ camera: CameraPose) -> SIMD3<Double> {
    let almostVertical = 0.1
    var direction = camera.forward * [1, 0, 1]
    if length(direction) <= almostVertical {
      direction = camera.up * -camera.forward.y * [1, 0, 1]
    }
    return normalize(direction)
  }
}
