import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

/// `gallery`, "Search by name": [query] anywhere in the name, case ignored.
/// Dart case mapping does not depend on the device language.
List<GalleryItem> searchByName(Iterable<GalleryItem> items, String query) {
  final needle = query.toLowerCase();
  return [
    for (final item in items)
      if (item.name.toLowerCase().contains(needle)) item,
  ];
}

/// What the delete action removes: the selected [visible] items ("Delete"),
/// or all visible ones when nothing is selected ("Delete All"). Items hidden
/// by the search are never included.
Set<String> idsToDelete({
  required Iterable<GalleryItem> visible,
  Set<String> selected = const {},
}) => {
  for (final item in visible)
    if (selected.isEmpty || selected.contains(item.id)) item.id,
};
