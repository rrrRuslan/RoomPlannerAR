import 'dart:convert';
import 'dart:io';

import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

/// In-memory demo items for debug builds and tests only: every date group,
/// long names, items with and without a preview. The previews are files, like
/// those of saved items, in the temporary directory.
class DemoGalleryRepository implements GalleryRepository {
  DemoGalleryRepository({
    required DateTime Function() now,
    Directory? previewDirectory,
  }) {
    final directory =
        previewDirectory ??
        Directory('${Directory.systemTemp.path}/demo_gallery_previews');
    directory.createSync(recursive: true);
    final today = now().toUtc();
    // A single grey pixel.
    final preview = base64Decode(
      'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAAAAAA6fptVAAAACklEQVR4nGNoAAAA'
      'ggCBd81ytgAAAABJRU5ErkJggg==',
    );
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
      final file = File('${directory.path}/$id.png');
      if (hasPreview) file.writeAsBytesSync(preview);
      _items.add(
        GalleryItem(
          id: id,
          kind: kind,
          name: name,
          savedAt: today.subtract(Duration(days: daysAgo)),
          previewPath: hasPreview ? file.path : null,
        ),
      );
    }
  }

  final _items = <GalleryItem>[];

  @override
  Future<List<GalleryItem>> list(GalleryItemKind kind) async => [
    for (final item in _items)
      if (item.kind == kind) item,
  ];

  @override
  Future<Set<String>> delete(GalleryItemKind kind, Set<String> ids) async {
    final failed = <String>{};
    _items.removeWhere((item) {
      if (item.kind != kind || !ids.contains(item.id)) return false;
      try {
        final path = item.previewPath;
        if (path != null && File(path).existsSync()) File(path).deleteSync();
        return true;
      } on FileSystemException {
        failed.add(item.id);
        return false;
      }
    });
    return failed;
  }
}
