import 'dart:convert';
import 'dart:io';

import 'package:path_provider/path_provider.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

/// In-memory demo items for debug builds and tests only: every date group,
/// long names, items with and without a preview. The previews are files, like
/// those of saved items, in the temporary directory of the app; they are
/// written on the first use. An item whose preview cannot be written is listed
/// without one, and the next call tries again.
class DemoGalleryRepository implements GalleryRepository {
  DemoGalleryRepository({
    required DateTime Function() now,
    this._temporaryDirectory = getTemporaryDirectory,
  }) {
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
        ),
      );
      if (hasPreview) _withoutPreview.add(id);
    }
  }

  final Future<Directory> Function() _temporaryDirectory;
  final _items = <GalleryItem>[];

  /// Items whose preview is still to be written.
  final _withoutPreview = <String>{};

  Future<void>? _writing;

  /// Callers at the same time share one attempt.
  Future<void> _ensurePreviews() =>
      _writing ??= _writePreviews().whenComplete(() => _writing = null);

  Future<void> _writePreviews() async {
    if (_withoutPreview.isEmpty) return;
    // A single grey pixel.
    final preview = base64Decode(
      'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAAAAAA6fptVAAAACklEQVR4nGNoAAAA'
      'ggCBd81ytgAAAABJRU5ErkJggg==',
    );
    final Directory directory;
    try {
      final temporary = await _temporaryDirectory();
      directory = Directory('${temporary.path}/demo_gallery_previews');
      await directory.create(recursive: true);
    } on Exception {
      return;
    }
    for (final id in [..._withoutPreview]) {
      final path = '${directory.path}/$id.png';
      try {
        await File(path).writeAsBytes(preview);
      } on FileSystemException {
        continue;
      }
      // Looked up again: the item may have been deleted meanwhile.
      final index = _items.indexWhere((item) => item.id == id);
      if (index >= 0) {
        _items[index] = _items[index].copyWith(previewPath: path);
      }
      _withoutPreview.remove(id);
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
