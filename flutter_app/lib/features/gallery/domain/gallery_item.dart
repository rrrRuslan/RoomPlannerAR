import 'package:freezed_annotation/freezed_annotation.dart';

part 'gallery_item.freezed.dart';

/// The two tabs of the gallery.
enum GalleryItemKind { design, scan }

/// A saved design or scan as the gallery shows it.
@freezed
abstract class GalleryItem with _$GalleryItem {
  const factory GalleryItem({
    required String id,
    required GalleryItemKind kind,
    required String name,

    /// The moment of saving, UTC.
    required DateTime savedAt,

    /// Path of the preview image file; the screen reads it when it shows the
    /// card. No path, no file or an unreadable one means the placeholder.
    String? previewPath,
  }) = _GalleryItem;
}
