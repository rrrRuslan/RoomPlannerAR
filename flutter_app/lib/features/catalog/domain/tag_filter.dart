import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';

part 'tag_filter.freezed.dart';

/// The tags of [applied] that exist and can be selected.
Set<String> selectableTags(Set<String> applied, List<CatalogTagType> types) => {
  for (final type in types)
    for (final tag in type.tags)
      if (!tag.locked && applied.contains(tag.id)) tag.id,
};

/// Any selected tag within a type, every type with a selection together.
List<CatalogModel> filterModels(
  List<CatalogModel> models,
  Set<String> applied,
  List<CatalogTagType> types,
) {
  final groups = [for (final g in tagGroups(applied, types)) g.tagIds];
  return [
    for (final model in models)
      if (groups.every((ids) => ids.any(model.tagIds.contains))) model,
  ];
}

/// One chip above the grid: the selected tags of one type.
@freezed
abstract class TagGroup with _$TagGroup {
  const factory TagGroup(CatalogTagType type, List<CatalogTag> tags) =
      _TagGroup;
  const TagGroup._();

  Set<String> get tagIds => {for (final t in tags) t.id};
}

List<TagGroup> tagGroups(Set<String> applied, List<CatalogTagType> types) => [
  for (final type in types)
    if ([
          for (final tag in type.tags)
            if (applied.contains(tag.id)) tag,
        ]
        case final tags when tags.isNotEmpty)
      TagGroup(type, tags),
];

/// The filter sheet works on a draft: the grid changes only after "Show (N)".
/// [level] is the unsaved selection of the opened type.
@freezed
abstract class FilterDraft with _$FilterDraft {
  const factory FilterDraft({
    required Set<String> selected,
    String? openTypeId,
    Set<String>? level,
  }) = _FilterDraft;
  const FilterDraft._();

  /// What the sheet shows as checked.
  Set<String> get current => level ?? selected;

  FilterDraft _with(Set<String> next) =>
      level == null ? copyWith(selected: next) : copyWith(level: next);

  FilterDraft openType(String typeId) =>
      copyWith(openTypeId: typeId, level: {...selected});

  /// "Save" of a type level.
  FilterDraft saveType() => FilterDraft(selected: {...current});

  /// "Back" of a type level.
  FilterDraft discardType() => FilterDraft(selected: selected);

  FilterDraft toggle(CatalogTag tag) {
    if (tag.locked) return this;
    final next = {...current};
    if (!next.remove(tag.id)) next.add(tag.id);
    return _with(next);
  }

  bool allSelected(CatalogTagType type) {
    final open = [
      for (final t in type.tags)
        if (!t.locked) t.id,
    ];
    return open.isNotEmpty && current.containsAll(open);
  }

  /// "Select all": every available tag of the type on, or all of them off.
  FilterDraft toggleAll(CatalogTagType type) {
    final open = [
      for (final t in type.tags)
        if (!t.locked) t.id,
    ];
    return _with(
      allSelected(type)
          ? current.difference(open.toSet())
          : {...current, ...open},
    );
  }

  FilterDraft clearAll() => _with({});

  int selectedCount(CatalogTagType type) =>
      type.tags.where((t) => current.contains(t.id)).length;

  /// Drops what the new data no longer has.
  FilterDraft prune(List<CatalogTagType> types) {
    final typeAlive = types.any((t) => t.id == openTypeId);
    return FilterDraft(
      selected: selectableTags(selected, types),
      openTypeId: typeAlive ? openTypeId : null,
      level: typeAlive && level != null ? selectableTags(level!, types) : null,
    );
  }
}
