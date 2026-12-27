import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_screen.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_controller.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_screen.dart';

/// Every route of the catalog starts with this: choosing a model closes them
/// all.
const _prefix = 'catalog';
const catalogRouteName = _prefix;
const categoryRouteName = '$_prefix/category';
const filterRouteName = '$_prefix/filter';

/// The catalog for adding a model: the entry the editor uses (slice 7a).
/// Completes with the chosen model, or `null` when left without one.
Future<ReadyModel?> openCatalog(BuildContext context) async {
  final session = _Session(Navigator.of(context));
  await session.navigator.push(
    MaterialPageRoute<void>(
      settings: const RouteSettings(name: catalogRouteName),
      builder: (_) => CatalogScreen(insertion: session),
    ),
  );
  return session.chosen;
}

/// The models that can replace a placed one of [categoryId] (slice 7b).
Future<ReadyModel?> openReplacement(
  BuildContext context, {
  required String categoryId,
  required Replacement replacement,
}) async {
  final session = _Session(Navigator.of(context));
  await session.navigator.push(
    MaterialPageRoute<void>(
      settings: const RouteSettings(name: categoryRouteName),
      builder: (_) => CategoryScreen(
        categoryId: categoryId,
        replacement: replacement,
        insertion: session,
      ),
    ),
  );
  return session.chosen;
}

/// A category over "Catalog".
Future<void> openCategory(
  BuildContext context,
  String categoryId,
  String roomId,
  ModelInsertion insertion,
) async {
  final route = MaterialPageRoute<void>(
    settings: const RouteSettings(name: categoryRouteName),
    builder: (_) => CategoryScreen(
      categoryId: categoryId,
      roomId: roomId,
      insertion: insertion,
    ),
  );
  unawaited(Navigator.of(context).push(route));
  // Not at the pop: the screen below is back for a screen reader only when
  // this one has left.
  await route.completed;
}

/// One visit of the catalog: keeps the chosen model and closes the screens.
class _Session implements ModelInsertion {
  _Session(this.navigator);

  final NavigatorState navigator;
  ReadyModel? chosen;

  @override
  void insert(ReadyModel ready) {
    chosen = ready;
    if (!navigator.mounted) return;
    navigator.popUntil(
      (route) => !(route.settings.name?.startsWith(_prefix) ?? false),
    );
  }
}
