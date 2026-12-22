/// The five independent launch documents (`design.md`, "Терміни").
enum LaunchPart {
  clientConfig('getClientConfig', '/api/v1/client-config', 'client_config'),
  menu('getCatalogMenu', '/api/v1/catalog/menu', 'catalog_menu'),
  models('getCatalogModels', '/api/v1/catalog/models', 'catalog_models'),
  tags('getCatalogTags', '/api/v1/catalog/tags', 'catalog_tags'),
  guide('getGuide', '/api/v1/guide', 'guide');

  const LaunchPart(this.operationId, this.path, this.fileName);

  final String operationId;
  final String path;

  /// Name of the cache record, without extension.
  final String fileName;
}

/// Why a part is not fresh (`design.md` 2.1): `offline` only when the
/// connection state was "none" at some point of the attempt, otherwise
/// `server` (any other reason, also timeouts and invalid bodies).
enum PartFailure { offline, server }
