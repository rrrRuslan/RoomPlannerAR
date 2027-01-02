import 'package:flutter/foundation.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/gallery/data/demo_gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/room_scan/data/scan_store.dart';

part 'gallery_repository.g.dart';

/// Saved designs and scans on the device; never needs the network.
abstract interface class GalleryRepository {
  /// Reads the items of [kind] anew on every call. Throws an [Exception]
  /// when the storage cannot be read.
  Future<List<GalleryItem>> list(GalleryItemKind kind);

  /// Removes all data of the items, previews included. Returns the ids that
  /// could not be removed; those stay in [list]. Ids that are not stored for
  /// [kind] count as removed: they are not in the result.
  Future<Set<String>> delete(GalleryItemKind kind, Set<String> ids);
}

/// The designs of release builds until they can be saved
/// (`design-persistence`): nothing is stored.
class EmptyGalleryRepository implements GalleryRepository {
  const EmptyGalleryRepository();

  @override
  Future<List<GalleryItem>> list(GalleryItemKind kind) async => const [];

  @override
  Future<Set<String>> delete(GalleryItemKind kind, Set<String> ids) async =>
      const {};
}

/// The saved scans from their storage next to the items of [others], which
/// has the designs and, in debug builds, demo scans.
class SavedScansGalleryRepository implements GalleryRepository {
  const SavedScansGalleryRepository(this._scans, this.others);

  final ScanStore _scans;

  /// Has the designs, and the demo items of debug builds.
  final GalleryRepository others;

  @override
  Future<List<GalleryItem>> list(GalleryItemKind kind) async {
    final rest = await others.list(kind);
    if (kind != GalleryItemKind.scan) return rest;
    return [
      for (final scan in await _scans.list())
        GalleryItem(
          id: scan.id,
          kind: GalleryItemKind.scan,
          name: scan.name,
          savedAt: scan.savedAt,
          previewPath: scan.thumbnailPath,
        ),
      ...rest,
    ];
  }

  @override
  Future<Set<String>> delete(GalleryItemKind kind, Set<String> ids) async => {
    if (kind == GalleryItemKind.scan) ...await _scans.delete(ids),
    ...await others.delete(kind, ids),
  };
}

// The demo items exist only in debug builds (ADR-011): `kDebugMode` is a
// compile-time constant, so release and profile builds drop the class.
@Riverpod(keepAlive: true)
GalleryRepository galleryRepository(Ref ref) => SavedScansGalleryRepository(
  ref.watch(scanStoreProvider),
  kDebugMode
      ? DemoGalleryRepository(now: DateTime.now)
      : const EmptyGalleryRepository(),
);
