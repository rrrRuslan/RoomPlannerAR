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
  Future<void> reload() async {
    final previous = _shownItems();
    if (previous == null) state = const AsyncLoading();
    state = AsyncData(await _read(previous: previous));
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
