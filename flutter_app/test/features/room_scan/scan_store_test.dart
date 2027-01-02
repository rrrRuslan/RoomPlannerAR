import 'dart:io';
import 'dart:typed_data';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/room_scan/data/scan_store.dart';
import 'package:room_planner_ar/features/room_scan/data/scan_thumbnail.dart';
import 'package:room_planner_ar/features/room_scan/domain/saved_scan.dart';
import 'package:room_planner_ar/features/room_scan/domain/scan_name.dart';

final _now = DateTime.utc(2027, 1, 1, 12);
final _bytes = sampleRoomModel.encode();
final _png = Uint8List.fromList([1, 2, 3]);

void main() {
  late Directory root;

  setUp(() {
    root = Directory.systemTemp.createTempSync('scans');
    addTearDown(() => root.deleteSync(recursive: true));
  });

  ScanStore store([ScanFileWriter? write]) => write == null
      ? ScanStore(directory: () async => root, now: () => _now)
      : ScanStore(
          directory: () async => root,
          now: () => _now,
          writeFile: write,
        );

  List<String> entries() => [
    for (final entry in root.listSync(recursive: true))
      entry.path.substring(root.path.length + 1),
  ]..sort();

  ScanFileWriter failingAt(String name, int errorCode) => (file, bytes) async {
    if (file.path.endsWith(name)) {
      throw FileSystemException('write', file.path, OSError('no', errorCode));
    }
    await file.writeAsBytes(bytes);
  };

  Future<void> save(ScanStore store, {String id = 'a', Uint8List? png}) => store
      .save(id: id, name: 'Kitchen', modelBytes: _bytes, thumbnailPng: png);

  test('roomScan_saveScanOnDevice_savedScanSurvivesRestart', () async {
    await save(store(), png: _png);

    final scan = (await store().list()).single;
    expect(scan.name, 'Kitchen');
    expect(scan.savedAt, _now);
    expect(File(scan.thumbnailPath!).readAsBytesSync(), _png);
    // Named with the id; the name of the user is only data.
    expect(entries(), ['a', 'a/meta.json', 'a/model.json', 'a/thumbnail.png']);
  });

  test('roomScan_savedScanContent_iosScanWithFurniture', () async {
    await save(store());

    final model = RoomModel.decode(
      File('${root.path}/a/model.json').readAsBytesSync(),
    );
    expect(model.walls, hasLength(4));
    expect(model.openings.map((o) => o.type), [
      OpeningType.door,
      OpeningType.window,
    ]);
    expect(model.objects.single.category, RoomObjectCategory.bed);
  });

  test('roomScan_saveScanOnDevice_thumbnailCannotBeMade', () async {
    await save(store());

    expect((await store().list()).single.thumbnailPath, isNull);
  });

  test('roomScan_saveScanOnDevice_notEnoughStorage', () async {
    for (final (code, name) in [
      (28, 'model.json'),
      (69, 'meta.json'),
      (122, 'thumbnail.png'),
    ]) {
      await expectLater(
        save(store(failingAt(name, code)), png: _png),
        throwsA(
          isA<ScanSaveException>().having(
            (e) => e.failure,
            'failure',
            ScanSaveFailure.noSpace,
          ),
        ),
      );
      expect(entries(), isEmpty);
    }
  });

  test('roomScan_saveScanOnDevice_writeError', () async {
    final failing = store(failingAt('meta.json', 5));
    await expectLater(
      save(failing),
      throwsA(
        isA<ScanSaveException>().having(
          (e) => e.failure,
          'failure',
          ScanSaveFailure.other,
        ),
      ),
    );
    expect(entries(), isEmpty);
    expect(await failing.list(), isEmpty);
  });

  test('roomScan_saveScanOnDevice_retryKeepsOneScan', () async {
    final saving = store();
    await save(saving);
    await save(saving);

    expect(await saving.list(), hasLength(1));
  });

  test('roomScan_unsavedResultAcrossBackgrounding_processKilledBeforeSave', () {
    final left = Directory('${root.path}/.new-a')..createSync();
    File('${left.path}/model.json').writeAsBytesSync(_bytes);

    return store().list().then((scans) {
      expect(scans, isEmpty);
      expect(entries(), isEmpty);
    });
  });

  test('gallery_deletedItemsAreRemovedCompletely_savedScan', () async {
    final saved = store();
    await save(saved, png: _png);

    expect(await saved.delete({'a', 'unknown'}), isEmpty);
    expect(entries(), isEmpty);
  });

  test('gallery_galleryContentLoading_newItemAfterSavingAScan', () async {
    final saved = store();
    await save(saved, png: _png);
    final repository = SavedScansGalleryRepository(
      saved,
      const EmptyGalleryRepository(),
    );

    final item = (await repository.list(GalleryItemKind.scan)).single;
    expect(item.name, 'Kitchen');
    expect(item.previewPath, endsWith('a/thumbnail.png'));
    expect(await repository.list(GalleryItemKind.design), isEmpty);
    expect(await repository.delete(GalleryItemKind.scan, {'a'}), isEmpty);
    expect(await repository.list(GalleryItemKind.scan), isEmpty);
  });

  test('roomScan_saveScanOnDevice_generatedIdIsAUuid', () {
    expect(
      ScanStore.newId(),
      matches(
        r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-'
        r'[0-9a-f]{12}$',
      ),
    );
  });

  test('roomScan_scanName_trimmedAndCountedAsSeen', () {
    expect(ScanName.of('  Kitchen  '), 'Kitchen');
    expect(ScanName.of('ab'), isNull);
    expect(ScanName.of('     '), isNull);
    expect(ScanName.of('ab👨‍👩‍👧'), 'ab👨‍👩‍👧');
    expect(ScanName.of('👨‍👩‍👧' * 30), isNotNull);
    expect(ScanName.of('a' * 31), isNull);
  });

  testWidgets('roomScan_saveScanOnDevice_thumbnailOfThePlan', (tester) async {
    final bytes = await tester.runAsync(
      () => renderScanThumbnail(sampleRoomModel),
    );

    expect(bytes!.sublist(1, 4), 'PNG'.codeUnits);
  });
}
