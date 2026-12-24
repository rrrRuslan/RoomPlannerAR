import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';

part 'gallery_controller.g.dart';

/// State of one gallery tab.
@riverpod
class GalleryController extends _$GalleryController {
  int _reads = 0;

  @override
  Future<GalleryState> build(GalleryItemKind kind) => _read();

  /// Re-reads the storage. Shown items stay on screen if the read fails;
  /// without items the full error state is shown (and loading while retrying).
  ///
  /// While re-reading, the shown items are kept with `refreshing` set, so the
  /// screen can show progress and a repeated failure is a new state change
  /// (it notifies listeners again).
  // TODO: also re-read whenever the main screen becomes visible again
  // ("Gallery content loading"); implemented in the `add-gallery` change.
  Future<void> reload() => _reload(_shownItems());

  /// Removes the items and re-reads the storage, so that only what is really
  /// left is shown. Returns the ids that could not be removed.
  Future<Set<String>> delete(Set<String> ids) async {
    Set<String> failed;
    try {
      failed = await ref.read(galleryRepositoryProvider).delete(kind, ids);
    } on Exception {
      failed = ids;
    }
    if (!ref.mounted) return failed;
    final removed = ids.difference(failed);
    // Removed items must not come back if the re-read fails.
    await _reload([
      for (final item in _shownItems() ?? const <GalleryItem>[])
        if (!removed.contains(item.id)) item,
    ]);
    return failed;
  }

  Future<void> _reload(List<GalleryItem>? shown) async {
    final previous = (shown?.isEmpty ?? true) ? null : shown;
    final read = ++_reads;
    state = previous == null
        ? const AsyncLoading()
        : AsyncData(GalleryState.content(previous, refreshing: true));
    final next = await AsyncValue.guard(() => _read(previous: previous));
    // A read started later (e.g. after a deletion) wins over this one.
    if (ref.mounted && read == _reads) state = next;
  }

  List<GalleryItem>? _shownItems() => switch (state.value) {
    GalleryContent(:final items) || GalleryOffline(:final items) => items,
    _ => null,
  };

  Future<GalleryState> _read({List<GalleryItem>? previous}) async {
    try {
      final items = await ref.read(galleryRepositoryProvider).list(kind);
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
