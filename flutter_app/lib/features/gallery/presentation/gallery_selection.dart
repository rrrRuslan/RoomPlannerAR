import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'gallery_selection.g.dart';

/// The selection mode: the ids picked in it, or null outside the mode.
@riverpod
class GallerySelection extends _$GallerySelection {
  @override
  Set<String>? build() => null;

  void start() => state = const {};

  void stop() => state = null;

  void toggle(String id) {
    final selected = state;
    if (selected == null) return;
    state = selected.contains(id)
        ? selected.difference({id})
        : {...selected, id};
  }
}
