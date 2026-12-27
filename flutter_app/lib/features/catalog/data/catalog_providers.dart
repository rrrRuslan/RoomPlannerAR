import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/network/dio_provider.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/storage/local_text.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog_builder.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

part 'catalog_providers.g.dart';

@riverpod
ModelFormat modelFormat(Ref ref) =>
    ref.watch(appPlatformProvider) == AppPlatform.ios
    ? ModelFormat.usdz
    : ModelFormat.glb;

/// Host and port file URLs must have. A debug build against a local HTTP
/// backend gets its HTTPS files from elsewhere, so only their form is checked.
@riverpod
Uri? assetOrigin(Ref ref) => assetOriginOf(apiBaseUrl, debug: kDebugMode);

Uri? assetOriginOf(String baseUrl, {required bool debug}) {
  final base = Uri.parse(baseUrl);
  return debug && base.scheme == 'http' ? null : base;
}

/// The catalog over the launch data, fresh or cached. It asks for nothing:
/// loading, "Retry" and the retry after reconnect belong to [LaunchLoader].
@riverpod
CatalogState catalog(Ref ref) {
  final (menu, models, tags) = ref.watch(
    launchLoaderProvider.select(
      (s) => (
        s.part(LaunchPart.menu).json,
        s.part(LaunchPart.models).json,
        s.part(LaunchPart.tags).json,
      ),
    ),
  );
  if (menu != null && models != null) {
    final catalog = buildCatalog(
      menu: menu,
      models: models,
      tags: tags,
      format: ref.watch(modelFormatProvider),
      apiOrigin: ref.watch(assetOriginProvider),
    );
    return catalog.isEmpty
        ? const CatalogState.empty()
        : CatalogState.content(catalog);
  }
  final (finished, offline) = ref.watch(
    launchLoaderProvider.select(
      (s) =>
          (s.attempt == AttemptStatus.finished, s.catalogMissingBecauseOffline),
    ),
  );
  if (!finished) return const CatalogState.loading();
  return offline ? const CatalogState.offline() : const CatalogState.error();
}

/// The id of the room the user chose, kept between launches.
@Riverpod(keepAlive: true)
LocalText selectedRoomStore(Ref ref) => FileText.noBackup('catalog-room');
