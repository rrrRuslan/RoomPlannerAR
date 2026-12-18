import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:room_planner_ar/features/gallery/domain/design_summary.dart';

part 'gallery_state.freezed.dart';

/// Screen states from the `gallery` spec. Offline still shows the local
/// items, with a banner (see "Main screen offline").
@freezed
sealed class GalleryState with _$GalleryState {
  const factory GalleryState.loading() = GalleryLoading;
  const factory GalleryState.content(List<DesignSummary> items) =
      GalleryContent;
  const factory GalleryState.empty() = GalleryEmpty;
  const factory GalleryState.error() = GalleryError;
  const factory GalleryState.offline(List<DesignSummary> items) =
      GalleryOffline;
}
