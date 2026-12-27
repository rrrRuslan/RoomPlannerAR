import 'package:room_planner_ar/features/catalog/domain/catalog.dart';

const _maxModelBytes = 209715200;
const _maxUrlLength = 512;
final _sha256 = RegExp(r'^[0-9a-f]{64}$');

/// Builds the catalog from the validated launch documents. Element rules of
/// the contract are applied here: an element that breaks them is left out, an
/// optional URL that breaks them counts as absent.
Catalog buildCatalog({
  required Map<String, dynamic> menu,
  required Map<String, dynamic> models,
  required Map<String, dynamic>? tags,
  required ModelFormat format,
}) {
  final shownModels = [
    for (final json in _list(models, 'models')) ?_model(json, format),
  ];
  final withModels = {for (final m in shownModels) m.categoryId};
  final categories = <String, CatalogCategory>{
    for (final json in _list(menu, 'categories'))
      if (_name(json, 100) case final name?)
        json['id'] as String: CatalogCategory(
          id: json['id'] as String,
          name: name,
          posterUrl: assetUrl(json['posterUrl']),
          available: json['active'] == true && withModels.contains(json['id']),
        ),
  };

  final rooms = <CatalogRoom>[];
  // Tags by the rooms that use them, hidden rooms included.
  final activeRoomTags = <Object?>{};
  final inactiveRoomTags = <Object?>{};
  for (final json in _list(menu, 'rooms')) {
    final active = json['active'] == true;
    (active ? activeRoomTags : inactiveRoomTags).add(json['tagId']);
    final name = _name(json, 100);
    if (name == null) continue;
    final ids = (json['categoryIds'] as List?)?.cast<String>() ?? const [];
    rooms.add(
      CatalogRoom(
        id: json['id'] as String,
        name: name,
        active: active,
        posterUrl: assetUrl(json['posterUrl']),
        iconUrl: assetUrl(json['iconUrl']),
        tagId: json['tagId'] as String?,
        categories: [
          for (final id in {...ids}) ?categories[id],
        ],
      ),
    );
  }

  final shownTags = [
    for (final json in _list(tags, 'tags'))
      if (_name(json, 50) case final name?)
        if (json['typeId'] case final String typeId)
          CatalogTag(
            id: json['id'] as String,
            typeId: typeId,
            name: name,
            iconUrl: assetUrl(json['iconUrl']),
          ),
  ];
  final types = <CatalogTagType>[];
  for (final json in _list(tags, 'tagTypes')) {
    final name = _name(json, 50);
    if (name == null) continue;
    final isRoom = json['isRoom'] == true;
    final own = [
      for (final tag in shownTags)
        if (tag.typeId == json['id'])
          tag.copyWith(
            locked:
                isRoom &&
                inactiveRoomTags.contains(tag.id) &&
                !activeRoomTags.contains(tag.id),
          ),
    ];
    if (own.isEmpty) continue;
    types.add(
      CatalogTagType(
        id: json['id'] as String,
        name: name,
        isRoom: isRoom,
        tags: own,
      ),
    );
  }

  return Catalog(
    rooms: [...rooms.where((r) => r.active), ...rooms.where((r) => !r.active)],
    models: shownModels,
    tagTypes: types,
  );
}

/// A file URL of the contract (`HttpsUrl`): absolute HTTPS, ASCII, at most
/// 512 characters. Anything else counts as absent.
Uri? assetUrl(Object? value) {
  if (value is! String || value.length > _maxUrlLength) return null;
  if (value.codeUnits.any((c) => c <= 0x20 || c > 0x7E)) return null;
  final uri = Uri.tryParse(value);
  if (uri == null || uri.scheme != 'https' || uri.host.isEmpty) return null;
  return uri;
}

Iterable<Map<String, dynamic>> _list(Map<String, dynamic>? json, String key) =>
    (json?[key] as List?)?.cast<Map<String, dynamic>>() ?? const [];

String? _name(Map<String, dynamic> json, int max) {
  final name = json['name'];
  if (name is! String || name.trim().isEmpty || name.runes.length > max) {
    return null;
  }
  return name;
}

CatalogModel? _model(Map<String, dynamic> json, ModelFormat format) {
  final name = _name(json, 100);
  final version = json['version'];
  final categoryId = json['categoryId'];
  final placement = json['placement'] as Map<String, dynamic>?;
  final surface = PlacementSurface.values.asNameMap()[placement?['surface']];
  final platform = format == ModelFormat.usdz ? 'ios' : 'android';
  final file = (json['files'] as Map<String, dynamic>?)?[platform] as Map?;
  final url = assetUrl(file?['url']);
  final size = file?['sizeBytes'];
  final sha = file?['sha256'];
  if (name == null ||
      version is! int ||
      version < 1 ||
      version > 2147483647 ||
      categoryId is! String ||
      surface == null ||
      url == null ||
      size is! int ||
      size < 1 ||
      size > _maxModelBytes ||
      sha is! String ||
      !_sha256.hasMatch(sha)) {
    return null;
  }
  final floor = surface == PlacementSurface.floor;
  return CatalogModel(
    id: json['id'] as String,
    name: name,
    version: version,
    categoryId: categoryId,
    surface: surface,
    previewUrl: assetUrl(json['previewUrl']),
    tagIds: {...?(json['tagIds'] as List?)?.cast<String>()},
    canHoldItems: floor && placement?['canHoldItems'] == true,
    canBePlacedOnItem: floor && placement?['canBePlacedOnItem'] == true,
    file: ModelFile(url: url, sizeBytes: size, sha256: sha, format: format),
  );
}
