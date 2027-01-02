import Foundation

/// `contracts/room-model.schema.json` version 1, only for writing: Dart reads the
/// bytes and checks every rule of the schema, so a model that breaks one becomes a
/// processing error there.
struct RoomModel: Encodable, Equatable {
  var schemaVersion = 1
  var scanMode = "automatic"
  var walls: [Wall]
  var openings: [Opening]
  var objects: [Object]
  var floorOutline: [Point]?

  struct Point: Encodable, Equatable {
    var x, z: Double
  }

  struct Wall: Encodable, Equatable {
    var id: String
    var start, end: Point
    var height: Double
  }

  struct Opening: Encodable, Equatable {
    var id, wallId: String
    var type: OpeningType
    var offset, width, height: Double
    var sillHeight: Double?
  }

  enum OpeningType: String, Encodable {
    case door, window, opening
  }

  struct Object: Encodable, Equatable {
    var id: String
    var category: ObjectCategory
    var position: Point
    var rotation, width, depth, height: Double
  }

  enum ObjectCategory: String, Encodable, CaseIterable {
    case bathtub, bed, chair, dishwasher, fireplace, oven, refrigerator, sink, sofa, stairs,
      storage, stove, table, television, toilet, washerDryer, other
  }

  /// Fails on NaN and infinity.
  func encoded() throws -> Data {
    let encoder = JSONEncoder()
    encoder.outputFormatting = .sortedKeys
    return try encoder.encode(self)
  }
}
