import ImageIO
import ModelIO
import UIKit
import UniformTypeIdentifiers

/// A small textured box as the catalog converter writes it, made in code: the
/// repository has no model files.
struct SyntheticUsdz {
  var files: [(name: String, data: Data)]

  init(
    texture: Data = Self.picture(.png), size: SIMD3<Float> = [1, 2, 0.5],
    center: SIMD3<Float> = .zero
  ) throws {
    let material = MDLMaterial(name: "material", scatteringFunction: MDLPhysicallyPlausibleScatteringFunction())
    material.setProperty(
      MDLMaterialProperty(name: "baseColor", semantic: .baseColor, string: "color.png"))
    let asset = MDLAsset()
    if size != .zero {
      let mesh = MDLMesh(
        boxWithExtent: size, segments: [1, 1, 1], inwardNormals: false, geometryType: .triangles,
        allocator: nil)
      for case let part as MDLSubmesh in mesh.submeshes ?? [] { part.material = material }
      var place = matrix_identity_float4x4
      place.columns.3 = SIMD4(center, 1)
      if center != .zero { mesh.transform = MDLTransform(matrix: place) }
      asset.add(mesh)
    }
    let layer = FileManager.default.temporaryDirectory
      .appendingPathComponent("\(UUID().uuidString).usdc")
    try asset.export(to: layer)
    defer { try? FileManager.default.removeItem(at: layer) }
    files = [("model.usdc", try Data(contentsOf: layer)), ("color.png", texture)]
  }

  /// An uncompressed ZIP whose files start at multiples of 64.
  var data: Data {
    var zip = Data()
    var list = Data()
    func numbers(_ values: [(Int, Int)]) -> Data {
      Data(values.flatMap { value, size in (0..<size).map { UInt8(truncatingIfNeeded: value >> ($0 * 8)) } })
    }
    for (name, data) in files {
      let header = zip.count
      let padding = (64 - (header + 30 + name.utf8.count) % 64) % 64
      let common = [(0, 2), (0, 2), (0, 2), (0, 2), (0, 4), (data.count, 4), (data.count, 4), (name.utf8.count, 2)]
      zip += numbers([(0x0403_4b50, 4), (20, 2)] + common + [(padding, 2)])
      zip += Data(name.utf8) + Data(count: padding) + data
      list += numbers([(0x0201_4b50, 4), (20, 2), (20, 2)] + common)
      list += numbers([(0, 2), (0, 2), (0, 2), (0, 2), (0, 4), (header, 4)]) + Data(name.utf8)
    }
    let start = zip.count
    return zip + list
      + numbers([
        (0x0605_4b50, 4), (0, 4), (files.count, 2), (files.count, 2), (list.count, 4), (start, 4), (0, 2),
      ])
  }

  static func picture(_ type: UTType, side: Int = 64) -> Data {
    let format = UIGraphicsImageRendererFormat()
    format.scale = 1
    let image = UIGraphicsImageRenderer(size: CGSize(width: side, height: 64), format: format).image {
      for x in 0..<16 {
        for y in 0..<16 {
          UIColor(hue: CGFloat((x * 7 + y * 5) % 16) / 16, saturation: 1, brightness: 1, alpha: 1).setFill()
          $0.fill(CGRect(x: x * side / 16, y: y * 4, width: side / 16, height: 4))
        }
      }
    }
    let data = NSMutableData()
    let target = CGImageDestinationCreateWithData(data, type.identifier as CFString, 1, nil)!
    CGImageDestinationAddImage(target, image.cgImage!, nil)
    CGImageDestinationFinalize(target)
    return data as Data
  }
}
