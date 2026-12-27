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

  /// iOS gives no GPU in the background, so RealityKit may refuse a good file.
  func test_modelCatalog_modelDownloadFailuresAreReported_engineRefusalInTheBackgroundIsNotDamage()
    async throws
  {
    let file = try write(try SyntheticUsdz().data)
    let refusal = DamagedModel(reason: "no")
    let started = ModelFileChecker(isInBackground: { true }, openInEngine: { _ in throw refusal })
    let first = await started.check(file)
    XCTAssertEqual(first, .notChecked)

    // The app was there during the check and is back by the time of the failure.
    for event in [
      UIApplication.didEnterBackgroundNotification,
      UIApplication.didReceiveMemoryWarningNotification,
    ] {
      let visited = ModelFileChecker(openInEngine: { _ in
        NotificationCenter.default.post(name: event, object: nil)
        throw refusal
      })
      let second = await visited.check(file)
      XCTAssertEqual(second, .notChecked)
    }

    // The structure needs no GPU.
    let broken = await started.check(try write(Data(count: 1_000)))
    XCTAssertEqual(broken, .damaged)
  }

  func test_modelCatalog_modelDownloadFailuresAreReported_engineRefusalIsRepeatedOnce() async throws {
    let file = try write(try SyntheticUsdz().data)
    var calls = 0
    let once = ModelFileChecker(openInEngine: { _ in
      calls += 1
      if calls == 1 { throw DamagedModel(reason: "no") }
    })
    let recovered = await once.check(file)
    XCTAssertEqual(recovered, .ready)
    XCTAssertEqual(calls, 2)

    calls = 0
    let always = ModelFileChecker(openInEngine: { _ in
      calls += 1
      throw DamagedModel(reason: "no")
    })
    let refused = await always.check(file)
    XCTAssertEqual(refused, .damaged)
    XCTAssertEqual(calls, 2)

    let gone = ModelFileChecker(openInEngine: {
      try FileManager.default.removeItem(at: $0)
      throw DamagedModel(reason: "no")
    })
    let missing = await gone.check(file)
    XCTAssertEqual(missing, .notChecked)
  }

  /// The USD library takes tens of gigabytes for such a number, and the system
  /// ends the app, so it must not get the file.
  func test_modelCatalog_modelDownloadFailuresAreReported_hugeCountsNeverReachTheEngine() async throws {
    var opened = 0
    let checker = ModelFileChecker(openInEngine: { _ in opened += 1 })
    let model = try SyntheticUsdz()
    let layer = model.files[0].data
    func number(_ at: Int) -> Int { (0..<8).reduce(0) { $0 | Int(layer[at + $1]) << ($1 * 8) } }
    let list = number(16)
    for index in 0..<number(list) {
      let section = number(list + 8 + index * 32 + 16)
      for huge in [Data([0, 0, 0, 0, 1, 0, 0, 0]), Data(repeating: 0xff, count: 8)] {
        var broken = model
        broken.files[0].data.replaceSubrange(section..<section + 8, with: huge)
        let result = await checker.check(try write(broken.data))
        XCTAssertEqual(result, .damaged, "section \(index)")
      }
    }
    XCTAssertEqual(opened, 0)
  }

  func test_modelCatalog_modelDownloadFailuresAreReported_fileOverTheLimitIsDamaged() async throws {
    let limit = 20 * 1024 * 1024
    var large = try SyntheticUsdz()
    large.files.append(("textures/more.png", Data()))
    let whole = large.data.count
    large.files[2].data = Data(count: limit - whole + 1)
    let result = await check(large.data)
    XCTAssertEqual(result, .damaged)
    XCTAssertThrowsError(try ModelFileChecker.structure(of: write(large.data))) {
      XCTAssertEqual(($0 as? DamagedModel)?.reason, "too large")
    }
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
