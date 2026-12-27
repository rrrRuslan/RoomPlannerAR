import UniformTypeIdentifiers
import XCTest

@testable import ar_bridge

/// RealityKit opens models in the simulator, only ARKit does not run there.
@MainActor
final class ModelFileCheckerTests: XCTestCase {
  private let checker = ModelFileChecker()
  private var written: [URL] = []

  override func tearDown() async throws {
    written.forEach { try? FileManager.default.removeItem(at: $0) }
  }

  func test_modelCatalog_modelDownloadFailuresAreReported_validFileIsReady() async throws {
    let png = await check(try SyntheticUsdz().data)
    let jpeg = await check(try SyntheticUsdz(texture: SyntheticUsdz.picture(.jpeg)).data)
    XCTAssertEqual([png, jpeg], [.ready, .ready])
  }

  func test_modelCatalog_modelDownloadFailuresAreReported_truncatedFileIsDamaged() async throws {
    let whole = try SyntheticUsdz().data
    for size in stride(from: 0, to: whole.count, by: 97) + [whole.count - 1] {
      let result = await check(whole.prefix(size))
      XCTAssertEqual(result, .damaged, "\(size) bytes")
    }
  }

  func test_modelCatalog_modelDownloadFailuresAreReported_fileThatIsNotAModelIsDamaged() async throws {
    var noModel = try SyntheticUsdz()
    noModel.files.removeFirst()
    var wrongLayer = try SyntheticUsdz()
    wrongLayer.files[0].data = Data(repeating: 1, count: 5_000)
    var emptyLayer = try SyntheticUsdz()
    emptyLayer.files[0].data = Data("PXR-USDC".utf8) + Data(count: 500)
    let files = [
      Data("<html>Not found</html>".utf8), Data(count: 1_000), SyntheticUsdz.picture(.png),
      noModel.data, wrongLayer.data, emptyLayer.data,
    ]
    for (number, file) in files.enumerated() {
      let result = await check(file)
      XCTAssertEqual(result, .damaged, "file \(number)")
    }
  }

  func test_modelCatalog_modelDownloadFailuresAreReported_fileWithoutAVisibleMeshIsDamaged() async throws {
    let empty = await check(try SyntheticUsdz(size: .zero).data)
    XCTAssertEqual(empty, .damaged)
  }

  /// RealityKit shows such a model without the texture and reports nothing.
  func test_modelCatalog_modelDownloadFailuresAreReported_brokenTextureIsDamaged() async throws {
    let png = SyntheticUsdz.picture(.png)
    let jpeg = SyntheticUsdz.picture(.jpeg)
    var noise = png
    noise.replaceSubrange(png.count / 2..<png.count / 2 + 40, with: Data(count: 40))
    let cuts = [2, 4, 8].flatMap { [png.prefix(png.count * ($0 - 1) / $0), jpeg.prefix(jpeg.count * ($0 - 1) / $0)] }
    let textures = cuts + [
      png.dropLast(), jpeg.dropLast(), noise, Data(count: 500), Data(),
      SyntheticUsdz.picture(.gif), SyntheticUsdz.picture(.png, side: 4112),
    ]
    for (number, texture) in textures.enumerated() {
      let result = await check(try SyntheticUsdz(texture: texture).data)
      XCTAssertEqual(result, .damaged, "texture \(number)")
    }
    var missing = try SyntheticUsdz()
    missing.files.removeLast()
    let result = await check(missing.data)
    XCTAssertEqual(result, .damaged, "missing")
  }

  func test_modelCatalog_modelDownloadFailuresAreReported_unreadableFileIsNotDamage() async throws {
    let missing = await checker.check(URL(fileURLWithPath: "/nowhere/model.usdz"))
    XCTAssertEqual(missing, .notChecked)
    // RealityKit refuses every file with another extension.
    let renamed = await check(try SyntheticUsdz().data, extension: "tmp")
    XCTAssertEqual(renamed, .notChecked)
  }

  /// There iOS gives no GPU, so RealityKit may refuse a good file.
  func test_modelCatalog_modelDownloadFailuresAreReported_engineRefusalInTheBackgroundIsNotDamage()
    async throws
  {
    let background = ModelFileChecker(isInBackground: { true })
    let refused = await background.check(try write(try SyntheticUsdz(size: .zero).data))
    XCTAssertEqual(refused, .notChecked)
    let broken = await background.check(try write(Data(count: 1_000)))
    XCTAssertEqual(broken, .damaged)
  }

  func test_modelCatalog_modelDownloadFailuresAreReported_closedEngineStopsEveryCheck() async throws {
    let file = try write(try SyntheticUsdz().data)
    let checks = (0..<3).map { _ in Task { await checker.check(file) } }
    while checker.pending < checks.count { await Task.yield() }
    checker.cancelAll()
    for check in checks {
      let result = await check.value
      XCTAssertEqual(result, .notChecked)
    }
    XCTAssertEqual(checker.pending, 0)
  }

  /// The same file is checked by the Dart and Kotlin tests.
  func test_modelCatalog_modelDownloadFailuresAreReported_everyCheckResultReachesDart() throws {
    let fixture = URL(fileURLWithPath: #filePath).resolvingSymlinksInPath()
      .deletingLastPathComponent().appendingPathComponent("../../../../test/fixtures/model_file_checks.json")
    let wire = try JSONDecoder().decode([String].self, from: Data(contentsOf: fixture))
    XCTAssertEqual(wire, [ModelFileCheck.ready, .damaged, .notChecked].map(\.rawValue))
  }

  func test_modelCatalog_modelDownloadFailuresAreReported_cancelledCheckIsNotDamage() async throws {
    let file = try write(try SyntheticUsdz().data)
    let cancelled = Task { await checker.check(file) }
    cancelled.cancel()
    let first = await cancelled.value
    XCTAssertEqual(first, .notChecked)
    let next = await checker.check(file)
    XCTAssertEqual(next, .ready)
  }

  private func check(_ data: Data, extension name: String = "usdz") async -> ModelFileCheck {
    guard let file = try? write(data, extension: name) else { return .notChecked }
    return await checker.check(file)
  }

  private func write(_ data: Data, extension name: String = "usdz") throws -> URL {
    let file = FileManager.default.temporaryDirectory
      .appendingPathComponent("\(UUID().uuidString).\(name)")
    try data.write(to: file)
    written.append(file)
    return file
  }
}
