import 'package:freezed_annotation/freezed_annotation.dart';

part 'catalog.freezed.dart';

/// Format of a model file: the one this platform can open.
enum ModelFormat { usdz, glb }

/// Surface a model is placed on (`ar-placement`).
enum PlacementSurface { floor, wall, ceiling }

@freezed
abstract class ModelFile with _$ModelFile {
  const factory ModelFile({
    required Uri url,
    required int sizeBytes,
    required String sha256,
    required ModelFormat format,
  }) = _ModelFile;
}

/// A model that passed the suitability rules of the contract; [file] is the
/// one of this platform.
@freezed
abstract class CatalogModel with _$CatalogModel {
  const factory CatalogModel({
    required String id,
    required String name,
    required int version,
    required String categoryId,
    required PlacementSurface surface,
    required ModelFile file,
    Uri? previewUrl,
    @Default({}) Set<String> tagIds,
    @Default(false) bool canHoldItems,
    @Default(false) bool canBePlacedOnItem,
  }) = _CatalogModel;
}

/// A category as one room lists it. Not [available] ("Coming soon") when it is
/// inactive or has no model to show.
@freezed
abstract class CatalogCategory with _$CatalogCategory {
  const factory CatalogCategory({
    required String id,
    required String name,
    required bool available,
    Uri? posterUrl,
  }) = _CatalogCategory;
}

@freezed
abstract class CatalogRoom with _$CatalogRoom {
  const factory CatalogRoom({
    required String id,
    required String name,
    required bool active,
    Uri? posterUrl,
    Uri? iconUrl,
    String? tagId,
    @Default([]) List<CatalogCategory> categories,
  }) = _CatalogRoom;
}

@freezed
abstract class CatalogTag with _$CatalogTag {
  const factory CatalogTag({
    required String id,
    required String typeId,
    required String name,
    Uri? iconUrl,

    /// A tag of an inactive room: shown, never selected.
    @Default(false) bool locked,
  }) = _CatalogTag;
}

/// A tag type with at least one tag to show.
@freezed
abstract class CatalogTagType with _$CatalogTagType {
  const factory CatalogTagType({
    required String id,
    required String name,
    required List<CatalogTag> tags,
    @Default(false) bool isRoom,
  }) = _CatalogTagType;
}

/// What the catalog screens show: only suitable elements, already ordered.
@freezed
abstract class Catalog with _$Catalog {
  const factory Catalog({
    /// Active rooms first, data order inside each group.
    required List<CatalogRoom> rooms,
    required List<CatalogModel> models,
    @Default([]) List<CatalogTagType> tagTypes,
  }) = _Catalog;
  const Catalog._();

  /// No active room, or no model in a category of a shown room: the "empty"
  /// state.
  bool get isEmpty {
    if (!rooms.any((r) => r.active)) return true;
    final listed = {
      for (final room in rooms)
        for (final category in room.categories) category.id,
    };
    return !models.any((m) => listed.contains(m.categoryId));
  }

  List<CatalogModel> modelsOf(String categoryId) => [
    for (final m in models)
      if (m.categoryId == categoryId) m,
  ];

  CatalogRoom? room(String? id) {
    for (final r in rooms) {
      if (r.id == id) return r;
    }
    return null;
  }

  /// The category as any room lists it, open or not.
  CatalogCategory? category(String id) {
    for (final room in rooms) {
      for (final c in room.categories) {
        if (c.id == id) return c;
      }
    }
    return null;
  }

  /// The category if it can be opened.
  CatalogCategory? openCategory(String id) {
    for (final r in rooms) {
      for (final c in r.categories) {
        if (c.id == id && r.active && c.available) return c;
      }
    }
    return null;
  }
}

/// Screen state of the catalog (`model-catalog`, "Catalog availability
/// states").
@freezed
sealed class CatalogState with _$CatalogState {
  const factory CatalogState.loading() = CatalogLoading;
  const factory CatalogState.content(Catalog catalog) = CatalogContent;
  const factory CatalogState.empty() = CatalogEmpty;
  const factory CatalogState.offline() = CatalogOffline;
  const factory CatalogState.error() = CatalogError;
}
