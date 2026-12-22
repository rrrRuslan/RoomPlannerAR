import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:room_planner_ar/features/launch/domain/later_record.dart';
import 'package:room_planner_ar/features/launch/data/launch_cache.dart';
import 'package:room_planner_ar/features/launch/data/launch_prefs.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';

const uuidA = '11111111-1111-4111-8111-111111111111';
const uuidB = '22222222-2222-4222-8222-222222222222';
const uuidC = '33333333-3333-4333-8333-333333333333';

Uint8List jsonBytes(Object json) =>
    Uint8List.fromList(utf8.encode(jsonEncode(json)));

Map<String, dynamic> clientConfigJson({
  String? flutterIosMin,
  String? flutterIosRecommended,
  String? flutterAndroidMin,
  String? flutterAndroidRecommended,
  String? iosStoreUrl,
}) => {
  'clients': {
    'flutterIos': {
      'minVersion': ?flutterIosMin,
      'recommendedVersion': ?flutterIosRecommended,
      'storeUrl': ?iosStoreUrl,
    },
    'flutterAndroid': {
      'minVersion': ?flutterAndroidMin,
      'recommendedVersion': ?flutterAndroidRecommended,
    },
  },
};

/// A small valid document for every part.
Map<LaunchPart, Uint8List> validBodies({
  Map<String, dynamic>? clientConfig,
  bool emptyCatalog = false,
}) => {
  LaunchPart.clientConfig: jsonBytes(clientConfig ?? clientConfigJson()),
  LaunchPart.menu: jsonBytes({
    'rooms': emptyCatalog
        ? []
        : [
            {
              'id': uuidA,
              'name': 'Living room',
              'categoryIds': [uuidB],
            },
          ],
    'categories': emptyCatalog
        ? []
        : [
            {'id': uuidB, 'name': 'Sofas', 'active': true},
          ],
  }),
  LaunchPart.models: jsonBytes({
    'models': emptyCatalog
        ? []
        : [
            {
              'id': uuidC,
              'name': 'Sofa',
              'version': 1,
              'categoryId': uuidB,
              'placement': {'surface': 'floor'},
            },
          ],
  }),
  LaunchPart.tags: jsonBytes({'tagTypes': [], 'tags': []}),
  LaunchPart.guide: jsonBytes({'topics': []}),
};

/// In-memory [LaunchCache].
class MemoryLaunchCache implements LaunchCache {
  MemoryLaunchCache([Map<LaunchPart, CachedPart>? initial])
    : records = {...?initial};

  final Map<LaunchPart, CachedPart> records;
  int writes = 0;
  bool failWrites = false;

  @override
  Future<CachedPart?> read(LaunchPart part) async => records[part];

  @override
  Future<void> write(LaunchPart part, Uint8List body, String? etag) async {
    if (failWrites) throw StateError('disk full');
    writes++;
    records[part] = CachedPart(body: body, etag: etag);
  }

  @override
  Future<void> cleanUp() async {}
}

/// Scripted [LaunchRemote]: every request is recorded; by default it answers
/// 200 with the valid bodies. [responder] can return a result, or a
/// [Completer] future to answer later.
class FakeLaunchRemote implements LaunchRemote {
  FakeLaunchRemote({Map<LaunchPart, Uint8List>? bodies})
    : bodies = bodies ?? validBodies();

  final Map<LaunchPart, Uint8List> bodies;
  final requests = <(LaunchPart, String?)>[];
  Future<RemoteResult> Function(LaunchPart part, String? etag)? responder;

  int count(LaunchPart part) => requests.where((r) => r.$1 == part).length;

  @override
  Future<RemoteResult> fetch(
    LaunchPart part, {
    String? etag,
    required CancelToken cancelToken,
  }) {
    requests.add((part, etag));
    final custom = responder;
    if (custom != null) return custom(part, etag);
    return Future.value(RemoteOk(bodies[part]!, '"v1-${part.name}"'));
  }
}

/// In-memory [LaunchPrefs].
class MemoryLaunchPrefs implements LaunchPrefs {
  MemoryLaunchPrefs({
    this.firstLaunchDone = false,
    this.later,
    this.failReads = false,
  });

  bool firstLaunchDone;
  LaterRecord? later;
  bool failReads;

  @override
  Future<bool> isFirstLaunchDone() async => !failReads && firstLaunchDone;

  @override
  Future<void> markFirstLaunchDone() async => firstLaunchDone = true;

  @override
  Future<LaterRecord?> readLater() async => failReads ? null : later;

  @override
  Future<void> writeLater(LaterRecord record) async => later = record;
}

/// A stored part with an ETag, for tests that start from a warm cache.
CachedPart storedPart(Uint8List body) => CachedPart(body: body, etag: '"c"');
