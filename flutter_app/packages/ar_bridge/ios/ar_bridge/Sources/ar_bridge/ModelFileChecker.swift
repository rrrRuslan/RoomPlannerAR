import Combine
import Foundation
import ImageIO
import RealityKit
import UniformTypeIdentifiers
import os
import zlib

/// Names are parsed by `lib/src/model_file_check.dart`; the same as
/// `ModelFileCheck` in `android/core/ar`.
enum ModelFileCheck: String {
  /// Opens as a 3D model: it can be inserted.
  case ready
  /// The problem is in the file, so another check gives the same.
  case damaged
  /// Nothing is known about the file: it could not be read, or the check was
  /// cancelled.
  case notChecked
}

/// Whether a downloaded USDZ of the catalog (`contracts/catalog/README.md`)
/// opens as a 3D model. First the archive (`UsdzStructure`) and the textures,
/// whose failures RealityKit hides, then RealityKit itself.
@MainActor
final class ModelFileChecker {
  private static let log = Logger(subsystem: "com.roomplannerar.ar_bridge", category: "ModelFile")

  private let isInBackground: () -> Bool
  private var last: Task<ModelFileCheck, Never>?
  private var running: Set<Task<ModelFileCheck, Never>> = []

  init(isInBackground: @escaping () -> Bool = { false }) {
    self.isInBackground = isInBackground
  }

  /// One after another. RealityKit accepts only the extension `.usdz`.
  func check(_ file: URL) async -> ModelFileCheck {
    let previous = last
    let task = Task { () -> ModelFileCheck in
      _ = await previous?.value
      return await run(file)
    }
    last = task
    running.insert(task)
    defer { running.remove(task) }
    return await withTaskCancellationHandler {
      await task.value
    } onCancel: {
      task.cancel()
    }
  }

  var pending: Int { running.count }

  func cancelAll() { running.forEach { $0.cancel() } }

  private func run(_ file: URL) async -> ModelFileCheck {
    guard file.pathExtension.lowercased() == "usdz" else {
      Self.log.error("Model not checked: the extension is not usdz")
      return .notChecked
    }
    do {
      try await Self.checkContent(file)
      try Task.checkCancellation()
      do {
        try await Self.open(file)
      } catch is DamagedModel where isInBackground() {
        // iOS gives no GPU to an app in the background, so the file may be good.
        Self.log.error("Model not checked: the app is in the background")
        return .notChecked
      }
      return .ready
    } catch let damage as DamagedModel {
      Self.log.error("Damaged model: \(damage.reason, privacy: .public)")
      return .damaged
    } catch is CancellationError {
      return .notChecked
    } catch {
      // Only the kind: a message may have the path.
      Self.log.error("Model not checked: \(String(describing: type(of: error)), privacy: .public)")
      return .notChecked
    }
  }

  /// Not on the main actor: a non-isolated async function leaves it.
  private nonisolated static func checkContent(_ file: URL) async throws {
    // Mapped, not read: the system can drop the pages.
    let structure = try UsdzStructure(Data(contentsOf: file, options: .alwaysMapped))
    for image in structure.images {
      try Task.checkCancellation()
      try autoreleasepool { try ModelTextures.check(image) }
    }
  }

  /// RealityKit reads the file on its own queue and gives the entity on the main
  /// one; there only the finished tree is looked through.
  private static func open(_ file: URL) async throws {
    let loading = Loading()
    let entity = try await withTaskCancellationHandler {
      try await loading.start(file)
    } onCancel: {
      Task { @MainActor in loading.cancel() }
    }
    try DamagedModel.unless(hasMesh(entity), "no visible mesh")
    let size = entity.visualBounds(relativeTo: nil).extents
    try DamagedModel.unless(
      (0..<3).allSatisfy { size[$0].isFinite && size[$0] > 0 }, "size \(size)")
  }

  private static func hasMesh(_ entity: Entity) -> Bool {
    guard entity.isEnabled else { return false }
    let model = entity.components[ModelComponent.self] as ModelComponent?
    return model != nil || entity.children.contains(where: hasMesh)
  }
}

/// `Entity.loadAsync` as an async call; the async initializer needs iOS 18.
@MainActor
private final class Loading {
  private var request: AnyCancellable?
  private var waiting: CheckedContinuation<Entity, Error>?

  func start(_ file: URL) async throws -> Entity {
    defer { request = nil }
    return try await withCheckedThrowingContinuation { continuation in
      guard !Task.isCancelled else { return continuation.resume(throwing: CancellationError()) }
      waiting = continuation
      request = Entity.loadAsync(contentsOf: file).sink(
        receiveCompletion: { [weak self] in
          // The file was readable a moment ago, so the problem is its content.
          if case .failure = $0 {
            self?.finish(.failure(DamagedModel(reason: "RealityKit cannot read it")))
          }
        },
        receiveValue: { [weak self] in self?.finish(.success($0)) })
    }
  }

  func cancel() { finish(.failure(CancellationError())) }

  private func finish(_ result: Result<Entity, Error>) {
    waiting?.resume(with: result)
    waiting = nil
    request = nil
  }
}

/// Decodes a texture completely.
enum ModelTextures {
  /// The catalog has up to 2048; every iPhone with ARKit can show 4096.
  private static let maxSide = 4096
  /// The whole image is read, but a small one is kept.
  private static let keptSide = 256

  static func check(_ file: Data) throws {
    let options = [kCGImageSourceShouldCache: false] as CFDictionary
    guard let source = CGImageSourceCreateWithData(file as CFData, options),
      let type = CGImageSourceGetType(source) as String?,
      let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, options) as? [CFString: Any],
      let width = properties[kCGImagePropertyPixelWidth] as? Int,
      let height = properties[kCGImagePropertyPixelHeight] as? Int
    else { throw DamagedModel(reason: "texture does not decode") }
    // ImageIO takes a cut image, and a PNG with wrong data, for a good one.
    switch type {
    case UTType.jpeg.identifier:
      try DamagedModel.unless(file.suffix(2) == Data([0xff, 0xd9]), "texture is cut")
    case UTType.png.identifier: try checkPng(Bytes(data: file))
    default: throw DamagedModel(reason: "texture format \(type)")
    }
    try DamagedModel.unless(max(width, height) <= maxSide, "texture \(width)x\(height)")
    let small =
      [
        kCGImageSourceCreateThumbnailFromImageAlways: true,
        kCGImageSourceShouldCacheImmediately: true,
        kCGImageSourceThumbnailMaxPixelSize: keptSide,
      ] as CFDictionary
    let image = CGImageSourceCreateThumbnailAtIndex(source, 0, small)
    try DamagedModel.unless(
      image != nil && CGImageSourceGetStatusAtIndex(source, 0) == .statusComplete,
      "texture does not decode")
  }

  /// Every chunk (length, type, data) has a checksum, the last one is IEND.
  private static func checkPng(_ png: Bytes) throws {
    var at = 8
    while at < png.count {
      let length = Int(try png.uint32(at).byteSwapped)
      let chunk = try png.slice(at + 4, 4 + length)
      let sum = chunk.withUnsafeBytes {
        crc32(0, $0.bindMemory(to: UInt8.self).baseAddress, uInt($0.count))
      }
      try DamagedModel.unless(
        sum == uLong(try png.uint32(at + 8 + length).byteSwapped), "texture checksum")
      if chunk.prefix(4) == Data("IEND".utf8) { return }
      at += 12 + length
    }
    throw DamagedModel(reason: "texture is cut")
  }
}
