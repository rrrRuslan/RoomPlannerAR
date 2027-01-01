import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/gallery/data/demo_gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_grouping.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

final _now = DateTime.utc(2026, 12, 14, 12);

Directory _directory() {
  final directory = Directory.systemTemp.createTempSync('gallery_test');
  addTearDown(() => directory.deleteSync(recursive: true));
  return directory;
}

DemoGalleryRepository _demo([Directory? temporary]) {
  final directory = temporary ?? _directory();
  return DemoGalleryRepository(
    now: () => _now,
    temporaryDirectory: () async => directory,
  );
}

void main() {
  test('gallery_galleryContentLoading_demoItemsCoverEveryCase', () async {
    final repository = _demo();
    for (final kind in GalleryItemKind.values) {
      final items = await repository.list(kind);
      expect(items.map((i) => i.kind).toSet(), {kind});
      expect(
        groupByDate(items, now: _now, toLocal: (t) => t),
        hasLength(GalleryGroup.values.length),
      );
      final paths = items.map((i) => i.previewPath);
      expect(paths, contains(isNull));
      final files = paths.nonNulls.map(File.new);
      expect(files, isNotEmpty);
      expect(files.every((f) => f.existsSync()), isTrue);
      expect(items.where((i) => i.name.length > 40), isNotEmpty);
    }
  });

  test('gallery_deletedItemsAreRemovedCompletely_notListedAgain', () async {
    final repository = _demo();
    final first = (await repository.list(GalleryItemKind.scan)).first;
    expect(await repository.delete(GalleryItemKind.scan, {first.id}), isEmpty);
    final left = await repository.list(GalleryItemKind.scan);
    expect(left.map((i) => i.id), isNot(contains(first.id)));
  });

  test('gallery_deletedItemsAreRemovedCompletely_previewFileRemoved', () async {
    final repository = _demo();
    final items = await repository.list(GalleryItemKind.design);
    final withPreview = items.where((i) => i.previewPath != null).toList();
    final removed = File(withPreview.first.previewPath!);
    expect(removed.existsSync(), isTrue);

    await repository.delete(GalleryItemKind.design, {withPreview.first.id});

    expect(removed.existsSync(), isFalse);
    expect(File(withPreview.last.previewPath!).existsSync(), isTrue);
  });

  test(
    'gallery_deletedItemsAreRemovedCompletely_unknownIdCountsAsRemoved',
    () async {
      expect(await _demo().delete(GalleryItemKind.design, {'nope'}), isEmpty);
    },
  );

  test('gallery_galleryItemCard_demoPreviewsInTheTemporaryDirectory', () async {
    final temporary = _directory();
    final items = await _demo(temporary).list(GalleryItemKind.design);
    final paths = items.map((i) => i.previewPath).nonNulls;
    expect(paths, isNotEmpty);
    expect(paths, everyElement(startsWith('${temporary.path}/')));
  });

  test('gallery_galleryItemCard_failedPreviewGivesPlaceholder', () async {
    final temporary = _directory();
    // A directory where the first preview file has to be: its write fails.
    final blocker = Directory(
      '${temporary.path}/demo_gallery_previews/demo-item-0.png',
    )..createSync(recursive: true);
    final repository = _demo(temporary);

    var items = await repository.list(GalleryItemKind.design);
    expect(items.first.previewPath, isNull);
    expect(items.skip(1).map((i) => i.previewPath).nonNulls, isNotEmpty);

    // The next read writes what was missing.
    blocker.deleteSync();
    items = await repository.list(GalleryItemKind.design);
    expect(File(items.first.previewPath!).existsSync(), isTrue);
  });

  test('gallery_galleryContentLoading_noTemporaryDirectory', () async {
    var fails = true;
    final temporary = _directory();
    final repository = DemoGalleryRepository(
      now: () => _now,
      temporaryDirectory: () async =>
          fails ? throw const FileSystemException('no directory') : temporary,
    );
    var items = await repository.list(GalleryItemKind.design);
    expect(items, isNotEmpty);
    expect(items.map((i) => i.previewPath), everyElement(isNull));

    fails = false;
    items = await repository.list(GalleryItemKind.design);
    expect(items.map((i) => i.previewPath).nonNulls, isNotEmpty);
  });

  // Creating the repository writes nothing: previews appear on the first use.
  test('gallery_galleryContentLoading_debugBuildUsesDemoItems', () {
    final container = ProviderContainer();
    addTearDown(container.dispose);
    expect(
      container.read(galleryRepositoryProvider),
      isA<SavedScansGalleryRepository>().having(
        (repository) => repository.others,
        'others',
        isA<DemoGalleryRepository>(),
      ),
    );
  });

  test('gallery_emptyTabState_releaseSourceIsEmpty', () async {
    const repository = EmptyGalleryRepository();
    for (final kind in GalleryItemKind.values) {
      expect(await repository.list(kind), isEmpty);
    }
  });
}
