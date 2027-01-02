import RoomPlan
import XCTest
import simd

@testable import ar_bridge

/// The room goes through the JSON of RoomPlan, the only way to make a
/// `CapturedRoom` in a test.
final class RoomModelTests: XCTestCase {
  private typealias Json = [String: Any]
  private let floorLevel = -1.4

  private func points(_ json: Any?) -> [SIMD2<Double>] {
    (json as! [[String: Double]]).map { [$0["x"]!, $0["z"]!] }
  }

  /// Stands at `center` (x, z), `side` is the direction of its X.
  private func placed(
    _ id: Any, _ category: String, center: SIMD2<Double>, bottom: Double = 0, side: SIMD2<Double>,
    size: SIMD3<Double>, parent: Any? = nil
  ) -> Json {
    let y = floorLevel + bottom + size.y / 2
    return [
      "identifier": (id as! String).uppercased(),
      "category": [category: category == "door" ? ["isOpen": false] : [:]],
      "confidence": ["high": [:]], "completedEdges": [], "attributes": [:], "story": 0,
      "curve": NSNull(), "polygonCorners": [],
      "parentIdentifier": (parent as? String)?.uppercased() ?? NSNull(),
      "dimensions": [size.x, size.y, size.z],
      "transform": [
        side.x, 0, side.y, 0, 0, 1, 0, 0, -side.y, 0, side.x, 0, center.x, y, center.y, 1,
      ],
    ]
  }

  private func captured(_ lists: [String: [Json]]) throws -> ScannedRoom {
    var room: Json = [
      "version": 2, "story": 0, "sections": [], "identifier": UUID().uuidString,
    ]
    for name in ["walls", "doors", "windows", "openings", "floors", "objects"] {
      room[name] = lists[name] ?? []
    }
    let data = try JSONSerialization.data(withJSONObject: room)
    return ScannedRoom(try JSONDecoder().decode(CapturedRoom.self, from: data))
  }

  private func assertEqual(_ actual: Any?, _ expected: Any?, _ path: String = "") {
    switch (actual, expected) {
    case (let actual as Json, let expected as Json):
      XCTAssertEqual(actual.keys.sorted(), expected.keys.sorted(), path)
      for (key, value) in expected { assertEqual(actual[key], value, "\(path).\(key)") }
    case (let actual as [Any], let expected as [Any]):
      XCTAssertEqual(actual.count, expected.count, path)
      for (i, pair) in zip(actual, expected).enumerated() {
        assertEqual(pair.0, pair.1, "\(path)[\(i)]")
      }
    case (let actual as Double, let expected as Double):
      XCTAssertEqual(actual, expected, accuracy: 1e-5, path)
    default: XCTAssertEqual(actual as? String, expected as? String, path)
    }
  }

  private let wallId = UUID().uuidString

  func test_roomScan_savedScanContent_iosScanWithFurniture() throws {
    let file = URL(fileURLWithPath: #filePath).resolvingSymlinksInPath().appendingPathComponent(
      "../../../../../../../../contracts/examples/room-model/ios-automatic-with-objects.json"
    ).standardized
    let example =
      try JSONSerialization.jsonObject(with: Data(contentsOf: file)) as! Json
    func number(_ json: Json, _ name: String) -> Double { json[name] as? Double ?? 0 }

    var lists: [String: [Json]] = [:]
    var ends: [String: (SIMD2<Double>, SIMD2<Double>)] = [:]
    for wall in example["walls"] as! [Json] {
      let (start, end) = (points([wall["start"]!])[0], points([wall["end"]!])[0])
      let length = simd_distance(start, end)
      let side = (end - start) / length
      ends[wall["id"] as! String] = (start, side)
      lists["walls", default: []].append(
        placed(
          wall["id"]!, "wall", center: (start + end) / 2, side: side,
          size: [length, number(wall, "height"), 0]))
    }
    for opening in example["openings"] as! [Json] {
      let type = opening["type"] as! String
      let (start, side) = ends[opening["wallId"] as! String]!
      lists["\(type)s", default: []].append(
        placed(
          opening["id"]!, type, center: start + side * number(opening, "offset"),
          bottom: number(opening, "sillHeight"), side: side,
          size: [number(opening, "width"), number(opening, "height"), 0],
          parent: opening["wallId"]))
    }
    for object in example["objects"] as! [Json] {
      let turn = number(object, "rotation")
      let category = object["category"] as! String
      lists["objects", default: []].append(
        placed(
          object["id"]!, category == "other" ? "table" : category,
          center: points([object["position"]!])[0], side: [cos(turn), -sin(turn)],
          size: [number(object, "width"), number(object, "height"), number(object, "depth")]))
    }
    var floor = placed(UUID().uuidString, "floor", center: [1, 2], side: [1, 0], size: [9, 9, 0])
    // Lies on the floor: its Y is Z of the world.
    floor["transform"] = [1, 0, 0, 0, 0, 0, 1, 0, 0, -1, 0, 0, 1, floorLevel, 2, 1]
    floor["polygonCorners"] = points(example["floorOutline"]).map { [$0.x - 1, $0.y - 2, 0] }
    lists["floors"] = [floor]

    var room = try captured(lists)
    // A category that this RoomPlan does not have yet.
    room.objects[2].category = .other

    var expected = example
    // RoomPlan measures the bottom of a passage too.
    var openings = expected["openings"] as! [Json]
    openings[2]["sillHeight"] = 0.0
    expected["openings"] = openings
    assertEqual(try JSONSerialization.jsonObject(with: RoomModel(room).encoded()), expected)
  }

  func test_roomScan_savedScanContent_everyCategoryOfRoomPlanIsKept() {
    let categories = CapturedRoom.Object.Category.allCases
    for category in categories {
      XCTAssertEqual(
        RoomModel.ObjectCategory(category).rawValue, String(describing: category))
    }
    XCTAssertEqual(categories.count + 1, RoomModel.ObjectCategory.allCases.count)
  }

  func test_roomScan_savedScanContent_curvedWallIsStraightBetweenItsEnds() throws {
    func angle(_ degrees: Double) -> Json {
      ["value": degrees, "unit": ["symbol": "°", "converter": ["coefficient": 1, "constant": 0]]]
    }
    // The ends are those of the mesh that RoomPlan exports for this wall.
    var wall = placed(wallId, "wall", center: [10, 5], side: [1, 0], size: [3, 2.5, 0])
    wall["curve"] = [
      "center": [1, 0], "radius": 3, "startAngle": angle(20), "endAngle": angle(80),
    ]
    let model = RoomModel(try captured(["walls": [wall]])).walls[0]

    XCTAssertEqual(model.start.x, 13.82, accuracy: 0.01)
    XCTAssertEqual(model.start.z, 6.03, accuracy: 0.01)
    XCTAssertEqual(model.end.x, 11.52, accuracy: 0.01)
    XCTAssertEqual(model.end.z, 7.95, accuracy: 0.01)
  }

  func test_roomScan_savedScanContent_openingWithoutAWallGoesToTheNearest() throws {
    let far = UUID().uuidString
    let walls = [
      placed(far, "wall", center: [2, 3], side: [1, 0], size: [4, 2.5, 0]),
      placed(wallId, "wall", center: [2, 0], side: [1, 0], size: [4, 2.5, 0]),
    ]
    func door(_ x: Double, parent: String?) -> Json {
      placed(
        UUID().uuidString, "door", center: [x, 0.2], side: [1, 0], size: [0.9, 2.1, 0],
        parent: parent)
    }
    let doors = RoomModel(
      try captured([
        "walls": walls,
        "doors": [
          door(1, parent: nil), door(5, parent: UUID().uuidString), door(1, parent: far),
        ],
      ])
    ).openings

    XCTAssertEqual(
      doors.map(\.wallId), [wallId, wallId, far].map { $0.lowercased() })
    for (door, offset) in zip(doors, [1, 4, 1]) {
      XCTAssertEqual(door.offset, Double(offset), accuracy: 1e-5)
      XCTAssertNil(door.sillHeight)
    }
  }

  func test_roomScan_savedScanContent_brokenSizesAreSkipped() throws {
    let wall = placed(wallId, "wall", center: [2, 0], side: [1, 0], size: [4, 2.5, 0])
    func item(_ category: String, _ size: SIMD3<Double>) -> Json {
      placed(UUID().uuidString, category, center: [1, 0], bottom: 0.9, side: [1, 0], size: size)
    }
    var room = try captured([
      "walls": [wall, item("wall", [0, 2.5, 0]), item("wall", [2, 0, 0])],
      "windows": [item("window", [1, 1.2, 0]), item("window", [0, 1.2, 0])],
      "objects": [item("bed", [1, 1, 0]), item("bed", [1, 1, 1]), item("bed", [1, 1, 1])],
    ])
    room.objects[1].size.x = .nan
    let model = RoomModel(room)

    XCTAssertEqual(model.walls.map(\.id), [wallId.lowercased()])
    XCTAssertEqual(model.objects.count, 1)
    XCTAssertEqual(model.openings.count, 1)
    // Without a floor the walls stand on it.
    XCTAssertEqual(try XCTUnwrap(model.openings[0].sillHeight), 0.9, accuracy: 1e-5)
    XCTAssertNil(model.floorOutline)
  }

  func test_roomScan_savedScanContent_rectangularFloorWithoutCorners() throws {
    var floor = placed(UUID().uuidString, "floor", center: [1, 2], side: [1, 0], size: [4, 3, 0])
    floor["transform"] = [1, 0, 0, 0, 0, 0, 1, 0, 0, -1, 0, 0, 1, floorLevel, 2, 1]
    let outline = RoomModel(try captured(["floors": [floor]])).floorOutline

    XCTAssertEqual(
      outline,
      [.init(x: -1, z: 0.5), .init(x: 3, z: 0.5), .init(x: 3, z: 3.5), .init(x: -1, z: 3.5)])
  }
}
