import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

part 'gallery_tab.g.dart';

/// The selected tab: Designs after a cold start, then kept while the app runs.
@Riverpod(keepAlive: true)
class GalleryTab extends _$GalleryTab {
  @override
  GalleryItemKind build() => GalleryItemKind.design;

  void select(GalleryItemKind kind) => state = kind;
}
