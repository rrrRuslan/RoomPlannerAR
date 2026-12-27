import Compression
import Foundation

/// The file breaks a rule. The reason has no path and is safe for the log.
struct DamagedModel: Error {
  let reason: String

  static func unless(_ condition: Bool, _ reason: @autoclosure () -> String) throws {
    if !condition { throw DamagedModel(reason: reason()) }
  }
}

/// What RealityKit does not report: it opens a USDZ cut in half and only leaves
/// out what is missing. Covers the USDZ of the catalog
/// (`contracts/catalog/README.md`): an uncompressed archive aligned to 64 bytes,
/// a `.usdc` first, then its JPEG and PNG textures.
struct UsdzStructure {
  /// The files of the textures.
  let images: [Data]

  init(_ file: Data) throws {
    let entries = try Self.entries(of: Bytes(data: file))
    guard let first = entries.first, first.name.hasSuffix(".usdc") else {
      throw DamagedModel(reason: "no .usdc at the start")
    }
    let textures = entries.dropFirst()
    let names = Set(textures.map(\.name))
    for token in try Self.tokens(ofUsdc: Bytes(data: first.data)) {
      let isTexture = Self.textureSuffixes.contains { token.lowercased().hasSuffix($0) }
      let name = token.hasPrefix("./") ? String(token.dropFirst(2)) : token
      try DamagedModel.unless(!isTexture || names.contains(name), "a texture is missing")
    }
    images = textures.map(\.data)
  }

  private static let textureSuffixes = [".jpg", ".jpeg", ".png"]

  // MARK: ZIP

  private struct Entry {
    let name: String
    let data: Data
  }

  /// By the list at the end of the archive, which a cut file does not have.
  private static func entries(of zip: Bytes) throws -> [Entry] {
    let endSize = 22
    let end = zip.count - endSize
    // The converter writes no archive comment, so the end record is the last.
    try DamagedModel.unless(try zip.uint32(end) == 0x0605_4b50, "no end of the archive")
    let count = Int(try zip.uint16(end + 10))
    var at = Int(try zip.uint32(end + 16))
    var entries: [Entry] = []
    for _ in 0..<count {
      try DamagedModel.unless(try zip.uint32(at) == 0x0201_4b50, "archive list")
      let method = try zip.uint16(at + 10)
      let size = Int(try zip.uint32(at + 24))
      let nameLength = Int(try zip.uint16(at + 28))
      let name = try zip.slice(at + 46, nameLength)
      let header = Int(try zip.uint32(at + 42))
      try DamagedModel.unless(method == 0 && Int(try zip.uint32(at + 20)) == size, "compressed")
      at += 46 + nameLength + Int(try zip.uint16(at + 30)) + Int(try zip.uint16(at + 32))

      try DamagedModel.unless(try zip.uint32(header) == 0x0403_4b50, "file header")
      try DamagedModel.unless(try zip.slice(header + 30, nameLength) == name, "file name")
      let start =
        header + 30 + Int(try zip.uint16(header + 26)) + Int(try zip.uint16(header + 28))
      try DamagedModel.unless(start % 64 == 0, "alignment")
      entries.append(Entry(name: String(decoding: name, as: UTF8.self), data: try zip.slice(start, size)))
    }
    return entries
  }

  // MARK: USDC

  /// How a section starts: numbers of items, then blocks with their size.
  private static let sections = [
    "TOKENS": (counts: 2, blocks: 1), "STRINGS": (counts: 1, blocks: 0),
    "FIELDS": (counts: 1, blocks: 2), "FIELDSETS": (counts: 1, blocks: 1),
    "PATHS": (counts: 2, blocks: 3), "SPECS": (counts: 1, blocks: 3),
  ]
  /// The catalog has up to a few hundred. For a wrong number the USD library
  /// takes tens of gigabytes before it finds out, and the system ends the app.
  private static let maxItems = 1_000_000

  /// All names and strings of the layer, the texture paths among them. A layer
  /// starts with "PXR-USDC", the version and the offset of the list of sections.
  private static func tokens(ofUsdc layer: Bytes) throws -> [String] {
    try DamagedModel.unless(try layer.slice(0, 8) == Data("PXR-USDC".utf8), "not a .usdc")
    let list = try layer.size(16)
    let count = try layer.size(list)
    try DamagedModel.unless((1...64).contains(count), "sections")
    var tokens: [String]?
    for index in 0..<count {
      let at = list + 8 + index * 32
      let name = String(decoding: try layer.slice(at, 16).prefix { $0 != 0 }, as: UTF8.self)
      let section = Bytes(data: try layer.slice(try layer.size(at + 16), try layer.size(at + 24)))
      guard let layout = sections[name] else { continue }
      for number in 0..<layout.counts {
        try DamagedModel.unless(try section.size(number * 8) <= maxItems, "items of \(name)")
      }
      var block = layout.counts * 8
      var blocks: [Data] = []
      for _ in 0..<layout.blocks {
        let size = try section.size(block)
        blocks.append(try section.slice(block + 8, size))
        block += 8 + size
      }
      if name == "TOKENS" { tokens = try strings(blocks[0], size: try section.size(8)) }
    }
    guard let tokens else { throw DamagedModel(reason: "no tokens") }
    return tokens
  }

  /// One LZ4 block after a zero byte.
  private static func strings(_ packed: Data, size: Int) throws -> [String] {
    try DamagedModel.unless(packed.count > 1 && packed.first == 0 && size > 0, "tokens")
    var text = Data(count: size)
    let written = text.withUnsafeMutableBytes { target in
      packed.dropFirst().withUnsafeBytes { source in
        compression_decode_buffer(
          target.bindMemory(to: UInt8.self).baseAddress!, size,
          source.bindMemory(to: UInt8.self).baseAddress!, source.count,
          nil, COMPRESSION_LZ4_RAW)
      }
    }
    try DamagedModel.unless(written == size, "tokens")
    return text.split(separator: 0).map { String(decoding: $0, as: UTF8.self) }
  }
}

/// Little endian reading that never leaves the data.
struct Bytes {
  let data: Data
  var count: Int { data.count }

  func slice(_ offset: Int, _ length: Int) throws -> Data {
    try DamagedModel.unless(
      offset >= 0 && length >= 0 && offset <= count && length <= count - offset, "range")
    let start = data.startIndex + offset
    return data[start..<start + length]
  }

  func uint16(_ offset: Int) throws -> UInt16 { UInt16(truncatingIfNeeded: try number(offset, 2)) }

  func uint32(_ offset: Int) throws -> UInt32 { UInt32(truncatingIfNeeded: try number(offset, 4)) }

  /// A 64-bit size or offset inside of the data.
  func size(_ offset: Int) throws -> Int {
    let value = try number(offset, 8)
    try DamagedModel.unless(value <= UInt64(UInt32.max), "size")
    return Int(value)
  }

  private func number(_ offset: Int, _ length: Int) throws -> UInt64 {
    try slice(offset, length).reversed().reduce(0) { $0 << 8 | UInt64($1) }
  }
}
