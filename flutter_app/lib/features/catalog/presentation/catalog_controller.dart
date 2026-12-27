import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

part 'catalog_controller.g.dart';

/// The room chosen in an earlier launch.
@Riverpod(keepAlive: true)
Future<String?> storedRoom(Ref ref) =>
    ref.watch(selectedRoomStoreProvider).read();

/// The room shown on the "Catalog" screen: its id, or `null` until the stored
/// choice is read and there is content. A replacement for a room that is not
/// available stays for the session, even if that room returns; it is not
/// stored, so the next launch tries the remembered room again.
@Riverpod(keepAlive: true)
class RoomSelection extends _$RoomSelection {
  String? _shown;

  @override
  String? build() {
    final stored = ref.watch(storedRoomProvider);
    final catalog = ref.watch(catalogProvider);
    if (stored.isLoading || catalog is! CatalogContent) return null;
    final data = catalog.catalog;
    for (final id in [_shown, stored.value]) {
      if (data.room(id)?.active ?? false) return _shown = id;
    }
    // Active rooms come first; content has at least one.
    return _shown = data.rooms.first.id;
  }

  /// A tap on a room card; inactive rooms cannot be chosen.
  void select(String id) {
    final catalog = ref.read(catalogProvider);
    if (catalog is! CatalogContent) return;
    if (!(catalog.catalog.room(id)?.active ?? false)) return;
    _shown = id;
    state = id;
    unawaited(ref.read(selectedRoomStoreProvider).write(id));
  }
}

/// "Retry" of the offline and error states: one attempt of the launch loader.
/// Returns `false` when there is still no connection (show the hint).
@Riverpod(keepAlive: true)
bool Function() catalogRetry(Ref ref) => () {
  final online = ref.read(isOnlineProvider).value ?? true;
  if (!online && ref.read(catalogProvider) is CatalogOffline) return false;
  unawaited(ref.read(launchLoaderProvider.notifier).retry());
  return true;
};
