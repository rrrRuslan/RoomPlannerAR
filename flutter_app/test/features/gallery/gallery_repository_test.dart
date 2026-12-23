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

DemoGalleryRepository _demo() =>
    DemoGalleryRepository(now: () => _now, previewDirectory: _directory());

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

  test('gallery_galleryContentLoading_retryAfterFailedRead', () async {
    // A file where the preview directory has to be: the first write fails.
    final path = '${_directory().path}/previews';
    final blocker = File(path)..createSync();
    final repository = DemoGalleryRepository(
      now: () => _now,
      previewDirectory: Directory(path),
    );
    await expectLater(
      repository.list(GalleryItemKind.design),
      throwsA(isA<FileSystemException>()),
    );

    blocker.deleteSync();
    expect(await repository.list(GalleryItemKind.design), isNotEmpty);
  });

  // Creating the repository writes nothing: previews appear on the first use.
  test('gallery_galleryContentLoading_debugBuildUsesDemoItems', () {
    final container = ProviderContainer();
    addTearDown(container.dispose);
    expect(
      container.read(galleryRepositoryProvider),
      isA<DemoGalleryRepository>(),
    );
  });

  test('gallery_emptyTabState_releaseSourceIsEmpty', () async {
    const repository = EmptyGalleryRepository();
    for (final kind in GalleryItemKind.values) {
      expect(await repository.list(kind), isEmpty);
    }
  });
}
