import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_flow.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Stands for the editor until slices 7a and 7b: opens the catalog for adding
/// and replacing, and shows what was handed over. Debug builds only.
class CatalogDebugScreen extends ConsumerStatefulWidget {
  const CatalogDebugScreen({super.key});

  @override
  ConsumerState<CatalogDebugScreen> createState() => _CatalogDebugScreenState();
}

class _CatalogDebugScreenState extends ConsumerState<CatalogDebugScreen> {
  /// A category the catalog does not have.
  static const _missing = 'missing';

  String _category = _missing;
  PlacementSurface _surface = PlacementSurface.floor;
  bool _holds = false;
  bool _stands = false;
  ReadyModel? _ready;
  bool _left = false;

  void _show(ReadyModel? ready) {
    if (!mounted) return;
    setState(() {
      _ready = ready;
      _left = ready == null;
    });
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final ready = _ready;
    final categories = <String, String>{
      if (ref.watch(catalogProvider) case CatalogContent(:final catalog))
        for (final room in catalog.rooms)
          for (final category in room.categories) category.id: category.name,
      _missing: l10n.catalogDebugMissing,
    };
    if (!categories.containsKey(_category)) _category = categories.keys.first;
    return BannerInsetScope(
      extent: kToolbarHeight,
      child: Scaffold(
        appBar: AppBar(title: Text(l10n.catalogDebugTitle)),
        body: ListView(
          padding: const EdgeInsets.all(AppSpacing.lg),
          children: [
            Text(
              ready != null
                  ? l10n.catalogDebugSelected(
                      ready.model.name,
                      '${ready.version}',
                      ready.model.file.format.name.toUpperCase(),
                    )
                  : _left
                  ? l10n.catalogDebugLeft
                  : l10n.catalogDebugNothing,
            ),
            const SizedBox(height: AppSpacing.lg),
            FilledButton(
              onPressed: () => unawaited(openCatalog(context).then(_show)),
              child: Text(l10n.catalogDebugAdd),
            ),
            const SizedBox(height: AppSpacing.xl),
            DropdownButton<String>(
              isExpanded: true,
              value: _category,
              items: [
                for (final entry in categories.entries)
                  DropdownMenuItem(value: entry.key, child: Text(entry.value)),
              ],
              onChanged: (value) => setState(() => _category = value!),
            ),
            DropdownButton<PlacementSurface>(
              isExpanded: true,
              value: _surface,
              items: [
                for (final surface in PlacementSurface.values)
                  DropdownMenuItem(value: surface, child: Text(surface.name)),
              ],
              onChanged: (value) => setState(() => _surface = value!),
            ),
            SwitchListTile(
              title: Text(l10n.catalogDebugHolds),
              value: _holds,
              onChanged: (value) => setState(() => _holds = value),
            ),
            SwitchListTile(
              title: Text(l10n.catalogDebugStands),
              value: _stands,
              onChanged: (value) => setState(() => _stands = value),
            ),
            FilledButton(
              onPressed: () => unawaited(
                openReplacement(
                  context,
                  categoryId: _category,
                  replacement: (
                    surface: _surface,
                    holdsItems: _holds,
                    standsOnItem: _stands,
                  ),
                ).then(_show),
              ),
              child: Text(l10n.catalogDebugReplace),
            ),
          ],
        ),
      ),
    );
  }
}
