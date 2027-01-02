import 'dart:convert';
import 'dart:io';
import 'dart:math' as math;

import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';

typedef Json = Map<String, Object?>;

void main() {
  final examples = Directory('../../../contracts/examples/room-model');
  List<File> files(Directory directory) => [
    for (final file in directory.listSync())
      if (file is File && file.path.endsWith('.json')) file,
  ];

  /// A fresh copy of the iOS example that a test may spoil.
  Json example() => jsonDecode(
    File('${examples.path}/ios-automatic-with-objects.json').readAsStringSync(),
  ) as Json;
  RoomModel decode(Object? json) =>
      RoomModel.decode(utf8.encode(jsonEncode(json)));
  final throwsModelError = throwsA(isA<RoomModelException>());

  test('roomScan_savedScanContent_contractExamplesSurviveReadAndWrite', () {
    final valid = files(examples);
    expect(valid, isNotEmpty);
    for (final file in valid) {
      final bytes = file.readAsBytesSync();
      final written = RoomModel.decode(bytes).encode();
      expect(
        jsonDecode(utf8.decode(written)),
        jsonDecode(utf8.decode(bytes)),
        reason: file.path,
      );
    }
  });

  test('roomScan_savedScanContent_invalidContractExamplesAreRefused', () {
    final invalid = files(Directory('${examples.path}/invalid'));
    expect(invalid, isNotEmpty);
    for (final file in invalid) {
      expect(
        () => RoomModel.decode(file.readAsBytesSync()),
        throwsModelError,
        reason: file.path,
      );
    }
  });

  test('roomScan_savedScanContent_iosScanWithFurniture', () {
    final model = decode(example());

    expect(model.scanMode, ScanMode.automatic);
    expect(model.walls.first.length, closeTo(4, 0.001));
    expect(model.openings.map((opening) => opening.type), OpeningType.values);
    expect(model.openings[1].sillHeight, 0.873);
    final bed = model.objects.first;
    expect(bed.category, RoomObjectCategory.bed);
    expect(bed.position, const FloorPoint(-0.972, 0.436));
    expect(model.objects.last.category, RoomObjectCategory.other);
    expect(model.floorOutline, hasLength(4));
  });

  test('roomScan_savedScanContent_brokenModelsAreRefused', () {
    Json first(Json json, String list) => (json[list]! as List).first as Json;
    final cases = <String, void Function(Json)>{
      'unknown field': (json) => json['name'] = 'Kitchen',
      'unknown field of a wall': (json) =>
          first(json, 'walls')['color'] = 'red',
      'no openings': (json) => json.remove('openings'),
      'null instead of no outline': (json) => json['floorOutline'] = null,
      'short outline': (json) => (json['floorOutline']! as List).length = 2,
      'unknown category': (json) => first(json, 'objects')['category'] = 'lamp',
      'uppercase id': (json) {
        final wall = first(json, 'walls');
        wall['id'] = (wall['id']! as String).toUpperCase();
      },
      'same ids': (json) =>
          first(json, 'objects')['id'] = first(json, 'walls')['id'],
      'opening without a wall': (json) =>
          first(json, 'openings')['wallId'] = first(json, 'objects')['id'],
      'window without a sill': (json) =>
          ((json['openings']! as List)[1] as Json).remove('sillHeight'),
      'wall of zero length': (json) {
        final wall = first(json, 'walls');
        wall['end'] = wall['start'];
      },
      'object of zero width': (json) => first(json, 'objects')['width'] = 0,
      'opening before the wall': (json) =>
          first(json, 'openings')['offset'] = -0.1,
      'rotation in degrees': (json) => first(json, 'objects')['rotation'] = 90,
      'too many objects': (json) => json['objects'] = List.filled(201, null),
    };
    decode(example());
    for (final MapEntry(key: name, value: spoil) in cases.entries) {
      final json = example();
      spoil(json);
      expect(() => decode(json), throwsModelError, reason: name);
    }
  });

  test('roomScan_savedScanContent_filesThatAreNotAModel', () {
    final huge =
        utf8.decode(utf8.encode(jsonEncode(example()))) +
        ' ' * RoomModel.maxBytes;
    final overflow = jsonEncode(example()).replaceFirst('2.6', '1e999');
    for (final text in [
      '',
      'null',
      '[]',
      '{',
      '{"schemaVersion": 1}',
      huge,
      overflow,
    ]) {
      expect(() => RoomModel.decode(utf8.encode(text)), throwsModelError);
    }
    expect(
      () => RoomModel.decode(Uint8List.fromList([0xff, 0xfe])),
      throwsModelError,
    );
  });

  test('roomScan_savedScanContent_guidedWallsAreAClosedOutline', () {
    final json = jsonDecode(
      File('${examples.path}/android-guided-l-shape.json').readAsStringSync(),
    ) as Json;
    (json['walls']! as List).removeLast();
    json['openings'] = <Object?>[];

    expect(() => decode(json), throwsModelError);
    // The same walls are fine for an automatic scan.
    expect(decode({...json, 'scanMode': 'automatic'}).walls, hasLength(5));
  });

  test('roomScan_savedScanContent_aModelInCodeIsCheckedToo', () {
    expect(
      () => RoomModel(scanMode: ScanMode.automatic, walls: const []),
      throwsModelError,
    );
    final wall = sampleRoomModel.walls.first;
    for (final height in [double.nan, double.infinity, 0.0, 20.1]) {
      expect(
        () => RoomModel(
          scanMode: ScanMode.automatic,
          walls: [
            Wall(id: wall.id, start: wall.start, end: wall.end, height: height),
          ],
        ),
        throwsModelError,
      );
    }
    expect(sampleRoomModel.walls.map((wall) => wall.length), [4, 3, 4, 3]);
    expect(math.pi, lessThan(3.1416), reason: 'a half turn is allowed');
  });
}
