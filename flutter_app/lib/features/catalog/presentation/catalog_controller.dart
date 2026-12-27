import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

part 'catalog_controller.g.dart';

/// The selected room of the "Catalog" screen: its id, or `null` until the
/// stored choice is read and there is content. Kept for the session, so new
/// data does not move the selection while the room is still there.
@Riverpod(keepAlive: true)
class RoomSelection extends _$RoomSelection {
  String? _chosen;
  bool _restored = false;

  @override
  String? build() {
    ref.listen(catalogProvider, (_, _) => _resolve());
    unawaited(_restore());
    return null;
  }

  Future<void> _restore() async {
    final stored = await ref.read(selectedRoomStoreProvider).read();
    if (!ref.mounted) return;
    _chosen ??= stored;
    _restored = true;
    _resolve();
  }

  /// A tap on a room card; inactive rooms cannot be chosen.
  void select(String id) {
    final catalog = ref.read(catalogProvider);
    if (catalog is! CatalogContent) return;
    if (!(catalog.catalog.room(id)?.active ?? false)) return;
    _chosen = id;
    state = id;
    unawaited(ref.read(selectedRoomStoreProvider).write(id));
  }

  void _resolve() {
    final catalog = ref.read(catalogProvider);
    if (!_restored || catalog is! CatalogContent) return;
    final rooms = catalog.catalog.rooms;
    if (!(catalog.catalog.room(_chosen)?.active ?? false)) {
      // Active rooms come first; content has at least one.
      _chosen = rooms.first.id;
    }
    state = _chosen;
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
