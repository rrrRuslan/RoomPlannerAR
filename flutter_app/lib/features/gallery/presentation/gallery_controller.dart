import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';

part 'gallery_controller.g.dart';

@riverpod
class GalleryController extends _$GalleryController {
  @override
  Future<GalleryState> build() async {
    final online = ref.watch(isOnlineProvider).value ?? true;
    try {
      final items = await ref.watch(galleryRepositoryProvider).listDesigns();
      if (items.isEmpty) return const GalleryState.empty();
      return online ? GalleryState.content(items) : GalleryState.offline(items);
    } on Object {
      return const GalleryState.error();
    }
  }

  Future<void> retry() async {
    ref.invalidateSelf();
    await future;
  }
}
