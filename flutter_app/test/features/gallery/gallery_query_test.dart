import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_query.dart';

final _items = [
  for (final name in ['Kitchen', 'Old kitchen', 'Bedroom', 'Кухня'])
    GalleryItem(
      id: name,
      kind: GalleryItemKind.design,
      name: name,
      savedAt: DateTime.utc(2026),
    ),
];

List<String> _search(String query) => [
  for (final item in searchByName(_items, query)) item.name,
];

void main() {
  test('gallery_searchByName_matchingItems', () {
    expect(_search('KITCH'), ['Kitchen', 'Old kitchen']);
    expect(_search('кУХ'), ['Кухня']);
  });

  test('gallery_searchByName_noResults', () {
    expect(_search('garage'), isEmpty);
  });

  test('gallery_searchByName_emptyQueryKeepsAll', () {
    expect(_search(''), hasLength(4));
  });

  test('gallery_deleteConfirmation_deleteAllDuringSearch', () {
    expect(idsToDelete(visible: searchByName(_items, 'kitchen')), {
      'Kitchen',
      'Old kitchen',
    });
  });

  test('gallery_deleteConfirmation_deleteSelected', () {
    expect(idsToDelete(visible: _items, selected: {'Kitchen', 'Bedroom'}), {
      'Kitchen',
      'Bedroom',
    });
  });

  test('gallery_deleteConfirmation_hiddenSelectionIsNotDeleteAll', () {
    expect(
      idsToDelete(
        visible: searchByName(_items, 'kitchen'),
        selected: {'Bedroom'},
      ),
      isEmpty,
    );
  });

  test('gallery_deleteConfirmation_deleteSelectedVisibleOnly', () {
    expect(
      idsToDelete(
        visible: searchByName(_items, 'kitchen'),
        selected: {'Kitchen', 'Bedroom'},
      ),
      {'Kitchen'},
    );
  });
}
