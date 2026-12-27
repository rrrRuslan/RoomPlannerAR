import 'dart:async';

import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/domain/tag_filter.dart';
import 'package:room_planner_ar/features/catalog/presentation/model_downloads.dart';

part 'category_controller.freezed.dart';
part 'category_controller.g.dart';

@freezed
sealed class CategoryState with _$CategoryState {
  /// The category vanished or cannot be opened: go back to "Catalog".
  const factory CategoryState.closed() = CategoryClosed;

  /// An empty [models] means "no items for the filter".
  const factory CategoryState.open({
    required String name,
    required List<CatalogModel> models,
    required List<CatalogTagType> tagTypes,
    required List<TagGroup> groups,

    /// Non-null while the filter sheet is open.
    FilterDraft? draft,

    /// N of "Show (N)".
    @Default(0) int draftCount,
  }) = CategoryOpen;
}

/// One opening of a category screen. Compared by identity: create one per
/// push and keep it, so that reopening during the exit transition of the old
/// screen gets its own list and the filter of the room again.
class CategoryOpening {
  CategoryOpening(
    this.categoryId,
    this.roomId,
    this.insertion, {
    this.replacement,
  });

  final String categoryId;

  /// The room the category was opened from; `null` when replacing a model.
  final String? roomId;

  /// Receives the chosen model.
  final ModelInsertion insertion;

  /// Set when a placed model of this category is being replaced.
  final Replacement? replacement;
}

/// What the editor knows about the placed model that is to be replaced
/// (`model-catalog`, "Model replacement selection").
typedef Replacement = ({
  PlacementSurface surface,

  /// Other models stand on it: only models that can hold items will do.
  bool holdsItems,

  /// It stands on another model: only models that can be put on one will do.
  bool standsOnItem,
});

/// One open category. The filter lives as long as the screen: reopening the
/// category starts from the room tag again.
@riverpod
class CategoryController extends _$CategoryController {
  late ModelList _list;
  Set<String> _applied = {};
  FilterDraft? _draft;

  @override
  CategoryState build(CategoryOpening opening) {
    final downloads = ref.read(modelDownloadsProvider.notifier);
    final list = _list = downloads.openList(
      opening.categoryId,
      opening.insertion,
    );
    // Another provider must not change inside a life-cycle callback.
    ref.onDispose(() => Future.microtask(() => downloads.closeList(list)));
    Future.microtask(downloads.refresh).ignore();

    final catalog = ref.read(catalogProvider);
    final tagId = catalog is CatalogContent
        ? catalog.catalog.room(opening.roomId)?.tagId
        : null;
    _applied = {?tagId};
    _draft = null;
    // Deferred: the catalog may be recomputed while widgets are building.
    ref.listen(catalogProvider, (_, _) {
      Future.microtask(() {
        if (ref.mounted) state = _compute();
      });
    });
    return _compute();
  }

  CategoryState _compute() {
    final catalog = ref.read(catalogProvider);
    if (catalog is! CatalogContent) return const CategoryState.closed();
    final data = catalog.catalog;
    final all = _candidates(data);
    final name = opening.replacement == null
        ? data.openCategory(opening.categoryId)?.name
        : all.isEmpty
        ? null
        : data.category(opening.categoryId)?.name;
    if (name == null) return const CategoryState.closed();
    final types = data.tagTypes;
    // Without the tags document nothing is known to be gone.
    if (types.isNotEmpty) {
      _applied = selectableTags(_applied, types);
      _draft = _draft?.prune(types);
    }
    return CategoryState.open(
      name: name,
      models: filterModels(all, _applied, types),
      tagTypes: types,
      groups: tagGroups(_applied, types),
      draft: _draft,
      draftCount: _draft == null
          ? 0
          : filterModels(all, _draft!.current, types).length,
    );
  }

  /// The models of the category; when replacing, those that fit the place.
  List<CatalogModel> _candidates(Catalog data) {
    final replace = opening.replacement;
    return [
      for (final model in data.modelsOf(opening.categoryId))
        if (replace == null ||
            (model.surface == replace.surface &&
                (!replace.holdsItems || model.canHoldItems) &&
                (!replace.standsOnItem || model.canBePlacedOnItem)))
          model,
    ];
  }

  /// Call as soon as the user goes back: the screen is disposed only after
  /// its exit transition, and a download may end during it.
  void leave() => ref.read(modelDownloadsProvider.notifier).closeList(_list);

  Future<SelectOutcome> select(CatalogModel model) =>
      ref.read(modelDownloadsProvider.notifier).select(_list, model);

  /// "×" of a chip.
  void removeGroup(TagGroup group) {
    _applied = _applied.difference(group.tagIds);
    state = _compute();
  }

  /// "Clear All" of the empty result.
  void clearFilter() {
    _applied = {};
    state = _compute();
  }

  void openFilter() => editFilter((_) => FilterDraft(selected: {..._applied}));

  /// Every action inside the sheet, e.g. `editFilter((d) => d.toggle(tag))`.
  void editFilter(FilterDraft Function(FilterDraft draft) change) {
    _draft = change(_draft ?? FilterDraft(selected: {..._applied}));
    state = _compute();
  }

  /// "Show (N)".
  void applyFilter() {
    _applied = _draft?.selected ?? _applied;
    closeFilter();
  }

  /// Closing without applying drops the draft.
  void closeFilter() {
    _draft = null;
    state = _compute();
  }
}
