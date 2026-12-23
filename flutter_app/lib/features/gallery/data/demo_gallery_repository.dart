import 'dart:convert';
import 'dart:io';

import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

/// In-memory demo items for debug builds and tests only: every date group,
/// long names, items with and without a preview. The previews are files, like
/// those of saved items, in the temporary directory; they are written on the
/// first use, without blocking the UI thread.
class DemoGalleryRepository implements GalleryRepository {
  DemoGalleryRepository({
    required DateTime Function() now,
    Directory? previewDirectory,
  }) : _directory =
           previewDirectory ??
           Directory('${Directory.systemTemp.path}/demo_gallery_previews') {
    final today = now().toUtc();
    for (final (kind, name, daysAgo, hasPreview) in [
      (GalleryItemKind.design, 'Kitchen', 0, true),
      (GalleryItemKind.design, 'Bedroom', 3, false),
      (GalleryItemKind.design, 'Old kitchen', 12, true),
      (
        GalleryItemKind.design,
        'Living room with a corner sofa, two bookcases and a long name',
        25,
        true,
      ),
      (GalleryItemKind.design, 'Office', 45, false),
      (GalleryItemKind.design, 'Nursery', 400, true),
      (GalleryItemKind.scan, 'Living room', 1, true),
      (GalleryItemKind.scan, 'Hallway', 20, false),
      (
        GalleryItemKind.scan,
        'Ground floor studio with the balcony and the storage corner',
        90,
        true,
      ),
    ]) {
      final id = 'demo-item-${_items.length}';
      _items.add(
        GalleryItem(
          id: id,
          kind: kind,
          name: name,
          savedAt: today.subtract(Duration(days: daysAgo)),
          previewPath: hasPreview ? '${_directory.path}/$id.png' : null,
        ),
      );
    }
  }

  final Directory _directory;
  final _items = <GalleryItem>[];

  Future<void>? _previews;

  /// Writes the previews once; after a failure the next call tries again.
  Future<void> _ensurePreviews() => _previews ??= _writePreviews().onError((
    Object error,
    StackTrace stackTrace,
  ) {
    _previews = null;
    Error.throwWithStackTrace(error, stackTrace);
  });

  Future<void> _writePreviews() async {
    // A single grey pixel.
    final preview = base64Decode(
      'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAAAAAA6fptVAAAACklEQVR4nGNoAAAA'
      'ggCBd81ytgAAAABJRU5ErkJggg==',
    );
    await _directory.create(recursive: true);
    for (final path in _items.map((item) => item.previewPath).nonNulls) {
      await File(path).writeAsBytes(preview);
    }
  }

  @override
  Future<List<GalleryItem>> list(GalleryItemKind kind) async {
    await _ensurePreviews();
    return [
      for (final item in _items)
        if (item.kind == kind) item,
    ];
  }

  @override
  Future<Set<String>> delete(GalleryItemKind kind, Set<String> ids) async {
    await _ensurePreviews();
    final failed = <String>{};
    for (final item in [..._items]) {
      if (item.kind != kind || !ids.contains(item.id)) continue;
      try {
        final path = item.previewPath;
        if (path != null && await File(path).exists()) {
          await File(path).delete();
        }
        _items.remove(item);
      } on FileSystemException {
        failed.add(item.id);
      }
    }
    return failed;
  }
}
