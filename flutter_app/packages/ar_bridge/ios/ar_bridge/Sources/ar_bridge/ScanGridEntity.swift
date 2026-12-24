import RealityKit
import UIKit

/// Draws the cells of a `ScanGrid` that are not covered yet; covered cells
/// disappear and show the room (docs/design/screens/ar-session.md, 3.4).
@MainActor
final class ScanGridEntity: Entity, HasAnchoring, HasModel {
  private var center = SIMD3<Double>()
  private var drawnCount = -1

  required init() { super.init() }

  convenience init(_ grid: ScanGrid) {
    self.init()
    center = grid.center
    let axes = simd_float4x4(
      SIMD4(SIMD3<Float>(grid.right), 0), [0, 1, 0, 0],
      SIMD4(SIMD3<Float>(grid.normal), 0), SIMD4(SIMD3<Float>(grid.center), 1))
    anchoring = AnchoringComponent(.world(transform: axes))
  }

  func isAt(_ grid: ScanGrid) -> Bool { center == grid.center }

  func update(_ grid: ScanGrid) {
    guard drawnCount != grid.coveredCount,
      let mesh = try? MeshResource.generate(from: [Self.uncoveredCells(grid)])
    else { return }
    drawnCount = grid.coveredCount
    if model == nil {
      model = ModelComponent(mesh: mesh, materials: [Self.cellMaterial()])
    } else {
      model?.mesh = mesh
    }
  }

  static func uncoveredCells(_ grid: ScanGrid) -> MeshDescriptor {
    let side = Float(ScanGrid.size) / Float(ScanGrid.cellsPerSide)
    var positions: [SIMD3<Float>] = []
    var textureCoordinates: [SIMD2<Float>] = []
    var triangles: [UInt32] = []
    for row in 0..<ScanGrid.cellsPerSide {
      for column in 0..<ScanGrid.cellsPerSide where !grid.isCovered(column: column, row: row) {
        let first = UInt32(positions.count)
        for corner: SIMD2<Float> in [[0, 0], [1, 0], [1, 1], [0, 1]] {
          let point =
            (SIMD2(Float(column), Float(row)) + corner) * side - Float(ScanGrid.size) / 2
          positions.append([point.x, point.y, 0])
          textureCoordinates.append(corner)
        }
        // Both faces: the user may walk around the grid.
        triangles += [0, 1, 2, 0, 2, 3, 0, 2, 1, 0, 3, 2].map { first + $0 }
      }
    }
    var mesh = MeshDescriptor()
    mesh.positions = MeshBuffers.Positions(positions)
    mesh.textureCoordinates = MeshBuffers.TextureCoordinates(textureCoordinates)
    mesh.primitives = .triangles(triangles)
    return mesh
  }

  private static func cellMaterial() -> UnlitMaterial {
    var material = UnlitMaterial(color: .white)
    let format = UIGraphicsImageRendererFormat()
    format.scale = 1
    let bounds = CGRect(x: 0, y: 0, width: 64, height: 64)
    let image = UIGraphicsImageRenderer(bounds: bounds, format: format).image { context in
      // The tokens scrim and onImage, the same in both themes.
      UIColor(red: 2 / 255, green: 2 / 255, blue: 3 / 255, alpha: 0.5).setFill()
      context.fill(bounds)
      UIColor.white.setStroke()
      context.cgContext.stroke(bounds, width: 6)
    }
    if let cell = image.cgImage,
      let texture = try? TextureResource.generate(
        from: cell, options: .init(semantic: .color, mipmapsMode: .allocateAndGenerateAll))
    {
      material.color = .init(tint: .white, texture: .init(texture))
    }
    material.blending = .transparent(opacity: 1.0)
    return material
  }
}
