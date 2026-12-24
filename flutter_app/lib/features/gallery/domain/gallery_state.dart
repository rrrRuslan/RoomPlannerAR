import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

part 'gallery_state.freezed.dart';

/// Screen states from the `gallery` spec.
///
/// The gallery is local, so [GalleryOffline] renders exactly like
/// [GalleryContent]: connection banners belong to `connectivity`, not here.
/// `refreshFailed` keeps what is on screen, items or the empty tab, after a
/// failed refresh ("Refresh fails after content was shown"); the full
/// [GalleryError] is only when nothing was ever read. `refreshing` is set
/// while a refresh runs.
@freezed
sealed class GalleryState with _$GalleryState {
  const factory GalleryState.loading() = GalleryLoading;
  const factory GalleryState.content(
    List<GalleryItem> items, {
    @Default(false) bool refreshFailed,
    @Default(false) bool refreshing,
  }) = GalleryContent;
  const factory GalleryState.empty({
    @Default(false) bool refreshFailed,
    @Default(false) bool refreshing,
  }) = GalleryEmpty;
  const factory GalleryState.error() = GalleryError;
  const factory GalleryState.offline(List<GalleryItem> items) = GalleryOffline;
}
