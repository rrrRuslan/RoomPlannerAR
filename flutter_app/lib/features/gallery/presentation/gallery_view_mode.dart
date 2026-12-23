import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'gallery_view_mode.g.dart';

/// List by default or grid; one choice for both tabs, kept while the app runs.
@Riverpod(keepAlive: true)
class GalleryGridView extends _$GalleryGridView {
  @override
  bool build() => false;

  void toggle() => state = !state;
}
