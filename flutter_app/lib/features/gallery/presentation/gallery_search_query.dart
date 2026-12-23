import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'gallery_search_query.g.dart';

/// The search text: one for both tabs, kept while the app runs.
@Riverpod(keepAlive: true)
class GallerySearch extends _$GallerySearch {
  @override
  String build() => '';

  void change(String query) => state = query;
}
