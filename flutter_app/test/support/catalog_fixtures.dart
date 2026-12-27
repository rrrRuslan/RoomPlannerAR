import 'dart:typed_data';

import 'package:room_planner_ar/features/launch/domain/launch_part.dart';

import 'launch_fixtures.dart';

String id(int n) => '00000000-0000-4000-8000-${n.toString().padLeft(12, '0')}';

// Rooms, categories, tags and models of the test catalog.
final kitchen = id(1), bedroom = id(2), office = id(3), hallway = id(4);
final chairs = id(11), islands = id(12), shelves = id(13), sofas = id(14);
final tKitchen = id(21), tBedroom = id(22), tOffice = id(23);
final tLeather = id(24), tWood = id(25);
final tBlack = id(26), tWhite = id(27), tGrey = id(28);
final roomType = id(31), material = id(32), color = id(33);

Map<String, dynamic> fileJson(String path, {int size = 10, String? sha}) => {
  'url': 'https://files.example/$path',
  'sizeBytes': size,
  'sha256': sha ?? 'a' * 64,
};

Map<String, dynamic> modelJson(
  int n,
  String category, {
  List<String> tags = const [],
  String? name,
}) => {
  'id': id(n),
  'name': name ?? 'Model $n',
  'version': 1,
  'categoryId': category,
  'previewUrl': 'https://files.example/preview/$n',
  'tagIds': tags,
  'placement': {'surface': 'floor'},
  'files': {
    'ios': fileJson('ios/$n.usdz'),
    'android': fileJson('android/$n.glb'),
  },
};

Map<String, dynamic> roomJson(
  String roomId,
  String name, {
  bool active = true,
  String? tag,
  List<String> categories = const [],
}) => {
  'id': roomId,
  'name': name,
  'active': active,
  'tagId': ?tag,
  'categoryIds': categories,
};

Map<String, dynamic> menuJson({List<Map<String, dynamic>>? rooms}) => {
  'rooms':
      rooms ??
      [
        roomJson(office, 'Home office', active: false, tag: tOffice),
        roomJson(
          kitchen,
          'Kitchen',
          tag: tKitchen,
          categories: [chairs, islands, shelves, sofas],
        ),
        roomJson(bedroom, 'Bedroom', tag: tBedroom, categories: [chairs]),
      ],
  'categories': [
    {'id': chairs, 'name': 'Chairs', 'active': true},
    {'id': islands, 'name': 'Islands', 'active': false},
    {'id': shelves, 'name': 'Shelves', 'active': true},
    {'id': sofas, 'name': 'Sofas', 'active': true},
  ],
};

Map<String, dynamic> tagsJson() => {
  'tagTypes': [
    {'id': roomType, 'name': 'Room', 'isRoom': true},
    {'id': material, 'name': 'Material'},
    {'id': color, 'name': 'Color'},
  ],
  'tags': [
    for (final (tag, type, name) in [
      (tKitchen, roomType, 'kitchen'),
      (tBedroom, roomType, 'bedroom'),
      (tOffice, roomType, 'home office'),
      (tLeather, material, 'leather'),
      (tWood, material, 'wood'),
      (tBlack, color, 'black'),
      (tWhite, color, 'white'),
      (tGrey, color, 'grey'),
    ])
      {'id': tag, 'typeId': type, 'name': name},
  ],
};

/// Sofas: two black (leather), one white, two grey; all of the kitchen.
Map<String, dynamic> modelsJson({List<Map<String, dynamic>>? models}) => {
  'models':
      models ??
      [
        modelJson(101, chairs, tags: [tKitchen]),
        modelJson(102, chairs, tags: [tBedroom]),
        modelJson(103, islands, tags: [tKitchen]),
        modelJson(201, sofas, tags: [tKitchen, tLeather, tBlack]),
        modelJson(202, sofas, tags: [tKitchen, tLeather, tBlack]),
        modelJson(203, sofas, tags: [tKitchen, tWhite]),
        modelJson(204, sofas, tags: [tKitchen, tGrey, tWood]),
        modelJson(205, sofas, tags: [tKitchen, tGrey]),
      ],
};

Map<LaunchPart, Uint8List> catalogBodies({
  Map<String, dynamic>? menu,
  Map<String, dynamic>? models,
}) => {
  ...validBodies(),
  LaunchPart.menu: jsonBytes(menu ?? menuJson()),
  LaunchPart.models: jsonBytes(models ?? modelsJson()),
  LaunchPart.tags: jsonBytes(tagsJson()),
};
