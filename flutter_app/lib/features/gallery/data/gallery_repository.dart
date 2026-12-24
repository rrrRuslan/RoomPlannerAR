import 'package:flutter/foundation.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/gallery/data/demo_gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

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

/// The source of release builds until designs and scans can be saved
/// (`design-persistence`, `room-scan`): nothing is stored.
class EmptyGalleryRepository implements GalleryRepository {
  const EmptyGalleryRepository();

  @override
  Future<List<GalleryItem>> list(GalleryItemKind kind) async => const [];

  @override
  Future<Set<String>> delete(GalleryItemKind kind, Set<String> ids) async =>
      const {};
}

// The demo items exist only in debug builds (ADR-011): `kDebugMode` is a
// compile-time constant, so release and profile builds drop the class.
@Riverpod(keepAlive: true)
GalleryRepository galleryRepository(Ref ref) => kDebugMode
    ? DemoGalleryRepository(now: DateTime.now)
    : const EmptyGalleryRepository();
