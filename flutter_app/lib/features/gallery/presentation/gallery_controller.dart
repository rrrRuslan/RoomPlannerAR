import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/design_summary.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';

part 'gallery_controller.g.dart';

@riverpod
class GalleryController extends _$GalleryController {
  @override
  Future<GalleryState> build() => _read();

  /// Re-reads the storage. Shown items stay on screen if the read fails;
  /// without items the full error state is shown (and loading while retrying).
  ///
  /// While re-reading, the shown items are kept with `refreshing` set, so the
  /// screen can show progress and a repeated failure is a new state change
  /// (it notifies listeners again).
  // TODO: also re-read whenever the main screen becomes visible again
  // ("Gallery content loading"); implemented in the `add-gallery` change.
  Future<void> reload() async {
    final previous = _shownItems();
    state = previous == null
        ? const AsyncLoading()
        : AsyncData(GalleryState.content(previous, refreshing: true));
    state = await AsyncValue.guard(() => _read(previous: previous));
  }

  List<DesignSummary>? _shownItems() => switch (state.value) {
    GalleryContent(:final items) || GalleryOffline(:final items) => items,
    _ => null,
  };

  Future<GalleryState> _read({List<DesignSummary>? previous}) async {
    try {
      final items = await ref.read(galleryRepositoryProvider).listDesigns();
      if (items.isEmpty) return const GalleryState.empty();
      // Reading is local: connectivity only labels the state, it never
      // triggers a re-read.
      final online = ref.read(isOnlineProvider).value ?? true;
      return online ? GalleryState.content(items) : GalleryState.offline(items);
    } on Exception {
      return previous == null
          ? const GalleryState.error()
          : GalleryState.content(previous, refreshFailed: true);
    }
  }
}
