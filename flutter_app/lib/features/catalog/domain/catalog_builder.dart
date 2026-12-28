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
  Uri? apiOrigin,
}) {
  Uri? url(Object? value) => assetUrl(value, apiOrigin);
  final shownModels = _firstById([
    for (final json in _list(models, 'models')) ?_model(json, format, url),
  ], (m) => m.id);
  final withModels = {for (final m in shownModels) m.categoryId};
  final categories = <String, CatalogCategory>{};
  for (final json in _list(menu, 'categories')) {
    final name = _name(json, 100);
    if (name == null) continue;
    final id = _id(json['id'])!;
    categories.putIfAbsent(
      id,
      () => CatalogCategory(
        id: id,
        name: name,
        posterUrl: url(json['posterUrl']),
        available: json['active'] == true && withModels.contains(id),
      ),
    );
  }

  final rooms = <String, CatalogRoom>{};
  // Tags by the rooms that use them, hidden rooms included.
  final activeRoomTags = <String?>{};
  final inactiveRoomTags = <String?>{};
  for (final json in _list(menu, 'rooms')) {
    final id = _id(json['id'])!;
    if (rooms.containsKey(id)) continue;
    final active = json['active'] == true;
    final tagId = _id(json['tagId']);
    (active ? activeRoomTags : inactiveRoomTags).add(tagId);
    final name = _name(json, 100);
    if (name == null) continue;
    rooms[id] = CatalogRoom(
      id: id,
      name: name,
      active: active,
      posterUrl: url(json['posterUrl']),
      iconUrl: url(json['iconUrl']),
      tagId: tagId,
      categories: [
        for (final category in _ids(json['categoryIds'])) ?categories[category],
      ],
    );
  }

  final shownTags = _firstById([
    for (final json in _list(tags, 'tags'))
      if (_name(json, 50) case final name?)
        if (_id(json['typeId']) case final typeId?)
          CatalogTag(
            id: _id(json['id'])!,
            typeId: typeId,
            name: name,
            iconUrl: url(json['iconUrl']),
          ),
  ], (t) => t.id);
  final types = <String, CatalogTagType>{};
  for (final json in _list(tags, 'tagTypes')) {
    final name = _name(json, 50);
    if (name == null) continue;
    final id = _id(json['id'])!;
    final isRoom = json['isRoom'] == true;
    final own = [
      for (final tag in shownTags)
        if (tag.typeId == id)
          tag.copyWith(
            locked:
                isRoom &&
                inactiveRoomTags.contains(tag.id) &&
                !activeRoomTags.contains(tag.id),
          ),
    ];
    if (own.isEmpty) continue;
    types.putIfAbsent(
      id,
      () => CatalogTagType(id: id, name: name, isRoom: isRoom, tags: own),
    );
  }

  return Catalog(
    rooms: [
      ...rooms.values.where((r) => r.active),
      ...rooms.values.where((r) => !r.active),
    ],
    models: shownModels,
    tagTypes: [...types.values],
  );
}

/// Every picture the documents refer to, shown or not.
Set<Uri> referencedPictures(
  Map<String, dynamic> menu,
  Map<String, dynamic> models,
  Map<String, dynamic> tags, {
  Map<String, dynamic>? guide,
}) => {
  for (final (document, key, field) in [
    (menu, 'rooms', 'posterUrl'),
    (menu, 'rooms', 'iconUrl'),
    (menu, 'categories', 'posterUrl'),
    (models, 'models', 'previewUrl'),
    (tags, 'tags', 'iconUrl'),
    (guide, 'topics', 'iconUrl'),
  ])
    for (final json in _list(document, key)) ?assetUrl(json[field]),
};

/// A file URL of the contract (`HttpsUrl`): absolute HTTPS, ASCII, at most
/// 512 characters, on the host and port of the API when [apiOrigin] is known.
/// Anything else counts as absent.
Uri? assetUrl(Object? value, [Uri? apiOrigin]) {
  if (value is! String || value.length > _maxUrlLength) return null;
  if (value.codeUnits.any((c) => c <= 0x20 || c > 0x7E)) return null;
  final uri = Uri.tryParse(value);
  if (uri == null || uri.scheme != 'https' || uri.host.isEmpty) return null;
  if (apiOrigin != null &&
      (uri.host != apiOrigin.host || uri.port != apiOrigin.port)) {
    return null;
  }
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

/// Identifiers are compared as written by this client: in lower case.
String? _id(Object? value) => value is String ? value.toLowerCase() : null;

Set<String> _ids(Object? value) => {
  for (final id in (value as List?)?.cast<String>() ?? const <String>[])
    id.toLowerCase(),
};

/// The first element of an id wins.
List<T> _firstById<T>(List<T> items, String Function(T) id) {
  final seen = <String>{};
  return [
    for (final item in items)
      if (seen.add(id(item))) item,
  ];
}

CatalogModel? _model(
  Map<String, dynamic> json,
  ModelFormat format,
  Uri? Function(Object?) assetUrlOf,
) {
  final name = _name(json, 100);
  final version = json['version'];
  final categoryId = _id(json['categoryId']);
  final placement = json['placement'] as Map<String, dynamic>?;
  final surface = PlacementSurface.values.asNameMap()[placement?['surface']];
  final platform = format == ModelFormat.usdz ? 'ios' : 'android';
  final file = (json['files'] as Map<String, dynamic>?)?[platform] as Map?;
  final url = assetUrlOf(file?['url']);
  final size = file?['sizeBytes'];
  final sha = file?['sha256'];
  if (name == null ||
      version is! int ||
      version < 1 ||
      version > 2147483647 ||
      categoryId == null ||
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
    id: _id(json['id'])!,
    name: name,
    version: version,
    categoryId: categoryId,
    surface: surface,
    previewUrl: assetUrlOf(json['previewUrl']),
    tagIds: _ids(json['tagIds']),
    canHoldItems: floor && placement?['canHoldItems'] == true,
    canBePlacedOnItem: floor && placement?['canBePlacedOnItem'] == true,
    file: ModelFile(url: url, sizeBytes: size, sha256: sha, format: format),
  );
}
