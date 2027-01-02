import 'dart:convert';
import 'dart:math' as math;

import 'package:flutter/foundation.dart';

/// Not a room model, or one of a newer version. Keep its file: another version
/// of the app may read it.
class RoomModelException implements Exception {
  const RoomModelException(this.message);

  /// Which rule is broken, without the data of the scan.
  final String message;

  @override
  String toString() => 'RoomModelException: $message';
}

/// The plan of one scanned room, `contracts/room-model.schema.json` version 1.
///
/// Meters and radians. X and Z lie on the floor (Y = 0), Y is up, right-handed.
/// On the screen draw X to the right and Z down, otherwise the plan is
/// mirrored. The constructor checks the schema and
/// `contracts/room-model/README.md`, so every instance can be saved.
@immutable
class RoomModel {
  /// Throws [RoomModelException].
  RoomModel({
    required this.scanMode,
    required List<Wall> walls,
    List<Opening> openings = const [],
    List<RoomObject> objects = const [],
    List<FloorPoint>? floorOutline,
  }) : walls = List.unmodifiable(walls),
       openings = List.unmodifiable(openings),
       objects = List.unmodifiable(objects),
       floorOutline = floorOutline == null
           ? null
           : List.unmodifiable(floorOutline) {
    _check();
  }

  /// Reads the bytes of a file. Throws [RoomModelException].
  factory RoomModel.decode(Uint8List bytes) {
    if (bytes.length > maxBytes) throw const RoomModelException('file size');
    final Object? json;
    try {
      json = jsonDecode(utf8.decode(bytes));
    } on FormatException {
      throw const RoomModelException('not JSON');
    }
    return _readModel(json);
  }

  /// The version of the format that [encode] writes, the newest one
  /// [RoomModel.decode] knows.
  static const int schemaVersion = 1;

  /// 1 MiB. Look at the size of a file before reading it.
  static const int maxBytes = 1024 * 1024;

  static const int _maxItems = 200;

  final ScanMode scanMode;

  /// For [ScanMode.guided] in the order of the corners: each wall starts where
  /// the previous one ends. For [ScanMode.automatic] in any order, and they may
  /// have gaps.
  final List<Wall> walls;

  final List<Opening> openings;

  /// Always empty for [ScanMode.guided].
  final List<RoomObject> objects;

  /// The corners of the floor from an automatic scan, or null when it gave none.
  final List<FloorPoint>? floorOutline;

  /// The bytes of a file; always less than [maxBytes].
  Uint8List encode() => utf8.encode(
    jsonEncode({
      'schemaVersion': schemaVersion,
      'scanMode': scanMode.name,
      'walls': [for (final wall in walls) wall._toJson()],
      'openings': [for (final opening in openings) opening._toJson()],
      'objects': [for (final object in objects) object._toJson()],
      if (floorOutline case final outline?)
        'floorOutline': [for (final point in outline) point._toJson()],
    }),
  );

  void _check() {
    _require(walls.isNotEmpty && walls.length <= _maxItems, 'walls');
    _require(openings.length <= _maxItems, 'openings');
    _require(objects.length <= _maxItems, 'objects');
    for (final wall in walls) {
      _require(wall.start._isValid && wall.end._isValid, 'coordinate');
      _require(wall.start != wall.end, 'wall length');
      _requireSize(wall.height, _maxVertical);
      if (wall.thickness case final thickness?) _requireSize(thickness, 2);
    }
    for (final opening in openings) {
      _requireIn(opening.offset, 0, 283);
      _requireSize(opening.width, _maxHorizontal);
      if (opening.height case final height?) _requireSize(height, _maxVertical);
      _requireIn(opening.sillHeight, 0, _maxVertical);
    }
    for (final object in objects) {
      _require(object.position._isValid, 'coordinate');
      _requireIn(object.rotation, -3.1416, 3.1416);
      _requireSize(object.width, _maxHorizontal);
      _requireSize(object.depth, _maxHorizontal);
      _requireSize(object.height, _maxVertical);
    }
    if (floorOutline case final outline?) {
      _require(outline.length >= 3 && outline.length <= _maxItems, 'outline');
      _require(outline.every((point) => point._isValid), 'coordinate');
    }

    final wallIds = {for (final wall in walls) wall.id};
    final ids = {
      ...wallIds,
      for (final opening in openings) opening.id,
      for (final object in objects) object.id,
    };
    _require(ids.every(_uuid.hasMatch), 'id');
    _require(
      ids.length == walls.length + openings.length + objects.length,
      'unique ids',
    );
    _require(openings.every((o) => wallIds.contains(o.wallId)), 'wallId');

    if (scanMode == ScanMode.guided) {
      _require(walls.length >= 3, 'guided walls');
      _require(objects.isEmpty && floorOutline == null, 'guided content');
      for (final (index, wall) in walls.indexed) {
        final next = walls[(index + 1) % walls.length];
        _require(wall.end == next.start, 'closed outline');
      }
    }
  }
}

/// Also the values of `scan_mode` in the analytics.
enum ScanMode { automatic, guided }

/// A point on the floor.
@immutable
class FloorPoint {
  const FloorPoint(this.x, this.z);

  final double x;
  final double z;

  double distanceTo(FloorPoint other) {
    final dx = other.x - x, dz = other.z - z;
    return math.sqrt(dx * dx + dz * dz);
  }

  bool get _isValid => x.abs() <= 100 && z.abs() <= 100;

  Map<String, Object> _toJson() => {'x': x, 'z': z};

  @override
  bool operator ==(Object other) =>
      other is FloorPoint && other.x == x && other.z == z;

  @override
  int get hashCode => Object.hash(x, z);

  @override
  String toString() => 'FloorPoint($x, $z)';
}

/// A straight wall from the floor up.
@immutable
class Wall {
  const Wall({
    required this.id,
    required this.start,
    required this.end,
    required this.height,
    this.thickness,
  });

  /// A lowercase UUID, like every id of the model.
  final String id;
  final FloorPoint start;
  final FloorPoint end;
  final double height;

  /// Null when the scan does not measure it.
  final double? thickness;

  double get length => start.distanceTo(end);

  Map<String, Object> _toJson() => {
    'id': id,
    'start': start._toJson(),
    'end': end._toJson(),
    'height': height,
    'thickness': ?thickness,
  };
}

enum OpeningType {
  door,
  window,

  /// A passage without a door.
  opening,
}

/// An opening in the wall [wallId]. An automatic scan may give openings that
/// overlap or go past the end of the wall.
@immutable
class Opening {
  const Opening({
    required this.id,
    required this.wallId,
    required this.type,
    required this.offset,
    required this.width,
    required this.height,
    this.sillHeight = 0,
  });

  final String id;
  final String wallId;
  final OpeningType type;

  /// Along the wall from its start to the middle of the opening.
  final double offset;
  final double width;

  /// Null when the scan has not measured it.
  final double? height;

  /// From the floor to the bottom of the opening.
  final double sillHeight;

  Map<String, Object> _toJson() => {
    'id': id,
    'wallId': wallId,
    'type': type.name,
    'offset': offset,
    'width': width,
    'height': ?height,
    if (type == OpeningType.window || sillHeight > 0) 'sillHeight': sillHeight,
  };
}

enum RoomObjectCategory {
  bathtub,
  bed,
  chair,
  dishwasher,
  fireplace,
  oven,
  refrigerator,
  sink,
  sofa,
  stairs,
  storage,
  stove,
  table,
  television,
  toilet,
  washerDryer,

  /// Everything that is not in this list.
  other,
}

/// A recognized object, from above a rectangle [width] x [depth] with the
/// middle at [position].
@immutable
class RoomObject {
  const RoomObject({
    required this.id,
    required this.category,
    required this.position,
    required this.rotation,
    required this.width,
    required this.depth,
    required this.height,
  });

  final String id;
  final RoomObjectCategory category;
  final FloorPoint position;

  /// Around the vertical axis, counterclockwise from above: the width goes
  /// along `(cos r, -sin r)`, the depth along `(sin r, cos r)`, as `(x, z)`.
  final double rotation;
  final double width;
  final double depth;
  final double height;

  Map<String, Object> _toJson() => {
    'id': id,
    'category': category.name,
    'position': position._toJson(),
    'rotation': rotation,
    'width': width,
    'depth': depth,
    'height': height,
  };
}

const double _maxHorizontal = 100;
const double _maxVertical = 20;
final _uuid = RegExp(
  r'^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$',
);

void _require(bool condition, String rule) {
  if (!condition) throw RoomModelException(rule);
}

// Both are false for NaN too.
void _requireIn(double value, double min, double max) =>
    _require(value >= min && value <= max, 'number');

void _requireSize(double value, double max) =>
    _require(value > 0 && value <= max, 'size');

// Reading. The constructor of the model checks the values.

RoomModel _readModel(Object? json) {
  // The version goes first: a newer model may have any other fields.
  _require(json is Map && json['schemaVersion'] == 1, 'schemaVersion');
  final fields = _Fields(json, const {
    'schemaVersion',
    'scanMode',
    'walls',
    'openings',
    'objects',
    'floorOutline',
  });
  return RoomModel(
    scanMode: fields.oneOf('scanMode', ScanMode.values),
    walls: fields.list('walls', _readWall),
    openings: fields.list('openings', _readOpening),
    objects: fields.list('objects', _readObject),
    floorOutline: fields.has('floorOutline')
        ? fields.list('floorOutline', _readPoint)
        : null,
  );
}

FloorPoint _readPoint(Object? json) {
  final fields = _Fields(json, const {'x', 'z'});
  return FloorPoint(fields.number('x'), fields.number('z'));
}

Wall _readWall(Object? json) {
  final fields = _Fields(json, const {
    'id',
    'start',
    'end',
    'height',
    'thickness',
  });
  return Wall(
    id: fields.text('id'),
    start: _readPoint(fields['start']),
    end: _readPoint(fields['end']),
    height: fields.number('height'),
    thickness: fields.optional('thickness'),
  );
}

Opening _readOpening(Object? json) {
  final fields = _Fields(json, const {
    'id',
    'wallId',
    'type',
    'offset',
    'width',
    'height',
    'sillHeight',
  });
  final type = fields.oneOf('type', OpeningType.values);
  return Opening(
    id: fields.text('id'),
    wallId: fields.text('wallId'),
    type: type,
    offset: fields.number('offset'),
    width: fields.number('width'),
    height: fields.optional('height'),
    sillHeight: type == OpeningType.window
        ? fields.number('sillHeight')
        : fields.optional('sillHeight') ?? 0,
  );
}

RoomObject _readObject(Object? json) {
  final fields = _Fields(json, const {
    'id',
    'category',
    'position',
    'rotation',
    'width',
    'depth',
    'height',
  });
  return RoomObject(
    id: fields.text('id'),
    category: fields.oneOf('category', RoomObjectCategory.values),
    position: _readPoint(fields['position']),
    rotation: fields.number('rotation'),
    width: fields.number('width'),
    depth: fields.number('depth'),
    height: fields.number('height'),
  );
}

/// A JSON object without unknown fields.
extension type _Fields._(Map<Object?, Object?> _map) {
  factory _Fields(Object? json, Set<String> names) {
    if (json is! Map) throw const RoomModelException('object');
    _require(json.keys.every(names.contains), 'unknown field');
    return _Fields._(json);
  }

  Object? operator [](String name) => _map[name];

  bool has(String name) => _map.containsKey(name);

  double number(String name) => switch (_map[name]) {
    final num value => value.toDouble(),
    _ => throw RoomModelException(name),
  };

  double? optional(String name) => has(name) ? number(name) : null;

  String text(String name) => switch (_map[name]) {
    final String value => value,
    _ => throw RoomModelException(name),
  };

  T oneOf<T extends Enum>(String name, List<T> values) =>
      values.asNameMap()[text(name)] ?? (throw RoomModelException(name));

  List<T> list<T>(String name, T Function(Object?) read) =>
      switch (_map[name]) {
        final List<Object?> items when items.length <= RoomModel._maxItems => [
          for (final item in items) read(item),
        ],
        _ => throw RoomModelException(name),
      };
}
