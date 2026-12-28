import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/domain/tag_filter.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_state_body.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_controller.dart';
import 'package:room_planner_ar/features/catalog/presentation/filter_sheet.dart';
import 'package:room_planner_ar/features/catalog/presentation/model_card.dart';
import 'package:room_planner_ar/features/catalog/presentation/model_downloads.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The models of one category (`catalog.md`, 3), for adding a model or for
/// replacing a placed one.
class CategoryScreen extends ConsumerStatefulWidget {
  const CategoryScreen({
    required this.categoryId,
    required this.insertion,
    this.roomId,
    this.replacement,
    super.key,
  });

  final String categoryId;
  final String? roomId;
  final ModelInsertion insertion;
  final Replacement? replacement;

  @override
  ConsumerState<CategoryScreen> createState() => _CategoryScreenState();
}

class _CategoryScreenState extends ConsumerState<CategoryScreen> {
  /// One per opening of the screen: rebuilds keep it.
  late final _opening = CategoryOpening(
    widget.categoryId,
    widget.roomId,
    widget.insertion,
    replacement: widget.replacement,
  );
  final _messenger = GlobalKey<ScaffoldMessengerState>();
  final _filterKey = GlobalKey();

  /// A new filter shows another list: it starts at the top.
  final _scroll = ScrollController(keepScrollOffset: false);
  bool _sheetOpen = false;

  /// "Not enough space" that waits for the sheet to close.
  bool _noSpace = false;

  /// Stays on screen while it leaves.
  String _title = '';
  bool _leaving = false;
  CategoryState? _last;

  CategoryController get _controller =>
      ref.read(categoryControllerProvider(_opening).notifier);

  /// The category is gone: back to "Catalog", over anything opened above.
  void _close() {
    if (_leaving) return;
    _leaving = true;
    WidgetsBinding.instance
      ..addPostFrameCallback((_) {
        if (!mounted) return;
        final route = ModalRoute.of(context);
        Navigator.of(context)
          ..popUntil((r) => r == route)
          ..pop();
      })
      ..scheduleFrame();
  }

  @override
  void dispose() {
    _scroll.dispose();
    super.dispose();
  }

  /// Also for the cards the filter hides.
  void _onFailures(
    Map<String, DownloadFailure>? before,
    Map<String, DownloadFailure> now,
  ) {
    final catalog = ref.read(catalogProvider);
    if (_leaving || catalog is! CatalogContent) return;
    final l10n = AppLocalizations.of(context);
    final models = catalog.catalog.modelsOf(widget.categoryId);
    for (final MapEntry(key: id, value: reason) in now.entries) {
      if (before?[id] == reason) continue;
      final model = models.where((m) => m.id == id).firstOrNull;
      if (model == null) continue;
      if (reason != DownloadFailure.storageFull) {
        catalogAnnounce(context, l10n.catalogA11yFailed(model.name));
      } else if (_sheetOpen) {
        _noSpace = true;
      } else {
        showCatalogMessage(context, _messenger, l10n.catalogNoSpace);
      }
    }
  }

  void _toTop() {
    if (_scroll.hasClients) _scroll.jumpTo(0);
  }

  Future<void> _select(CatalogModel model) async {
    final message = AppLocalizations.of(context).catalogOfflineDownload;
    final outcome = await _controller.select(model);
    if (mounted && outcome == SelectOutcome.offline) {
      showCatalogMessage(context, _messenger, message);
    }
  }

  void _announceResults() {
    final state = ref.read(categoryControllerProvider(_opening));
    if (state is! CategoryOpen) return;
    final count = state.models.length;
    catalogAnnounce(
      context,
      AppLocalizations.of(context).catalogA11yResults(
        count,
        ref.read(deviceFormattingProvider).formatNumber(count),
      ),
    );
  }

  Future<void> _filter() async {
    final controller = _controller..openFilter();
    final route = filterRoute(context, _opening);
    _sheetOpen = true;
    final applied = await Navigator.of(context).push(route) ?? false;
    if (mounted) {
      // Closed any other way than "Show": the draft goes.
      controller.closeFilter();
      if (applied) _toTop();
    }
    // The screen is back for a screen reader only when the sheet has left.
    await route.completed;
    _sheetOpen = false;
    if (!mounted || _leaving) return;
    focusSemantics(_filterKey);
    if (_noSpace) {
      _noSpace = false;
      showCatalogMessage(
        context,
        _messenger,
        AppLocalizations.of(context).catalogNoSpace,
      );
    }
    // After the focus, so that reading the button does not cut it off.
    if (applied) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) _announceResults();
      });
    }
  }

  /// Nothing is left to filter: the sheet would cover the explanation.
  void _closeSheet() {
    WidgetsBinding.instance
      ..addPostFrameCallback((_) {
        if (!mounted || !_sheetOpen) return;
        final route = ModalRoute.of(context);
        Navigator.of(context).popUntil((r) => r == route);
      })
      ..scheduleFrame();
  }

  @override
  Widget build(BuildContext context) {
    final current = ref.watch(categoryControllerProvider(_opening));
    final replacing = widget.replacement != null;
    final gone = current is CategoryClosed && !replacing;
    // Once left, or with the category gone, the screen keeps what it showed
    // while it slides away.
    final state = _leaving || gone ? _last ?? current : current;
    _last = state;
    ref.listen(modelDownloadsProvider.select((s) => s.failed), _onFailures);
    if (state case CategoryOpen(:final name)) {
      _title = name;
    } else if (replacing) {
      // Nothing to choose from, but the category itself may still be there.
      if (ref.watch(catalogProvider) case CatalogContent(:final catalog)) {
        _title = catalog.category(widget.categoryId)?.name ?? _title;
      }
    }
    if (gone) _close();
    if (current is CategoryClosed && replacing && _sheetOpen) _closeSheet();
    final l10n = AppLocalizations.of(context);
    final open = state is CategoryOpen ? state : null;
    return PopScope(
      // Every way out goes through here: the button, the gestures, and the
      // closing of the whole catalog. The screen itself is disposed later.
      onPopInvokedWithResult: (didPop, _) {
        if (didPop) {
          _leaving = true;
          _controller.leave();
        }
      },
      child: CatalogPage(
        title: _title.isEmpty ? l10n.catalogTitle : _title,
        messengerKey: _messenger,
        action: open == null || open.tagTypes.isEmpty
            ? null
            : IconButton(
                key: _filterKey,
                onPressed: () => unawaited(_filter()),
                tooltip: l10n.catalogFilter,
                icon: const Icon(Icons.filter_list, size: 24),
                color: context.extraColors.textAction,
              ),
        pinned: open == null || open.groups.isEmpty
            ? null
            : _Chips(
                groups: open.groups,
                onRemove: (group) {
                  _controller.removeGroup(group);
                  _toTop();
                  _announceResults();
                },
              ),
        body: switch (state) {
          CategoryClosed() =>
            replacing
                ? _Unavailable(state: ref.watch(catalogProvider))
                : const SizedBox.shrink(),
          CategoryOpen(:final models) =>
            models.isEmpty
                ? StateView(
                    icon: Icons.search_off,
                    iconColor: Theme.of(context).colorScheme.onSurfaceVariant,
                    title: l10n.catalogFilterEmptyTitle,
                    message: l10n.catalogFilterEmptyHint,
                    secondaryLabel: l10n.catalogClearAll,
                    onSecondary: () {
                      _controller.clearFilter();
                      _toTop();
                      _announceResults();
                    },
                    topAligned: true,
                    topPadding: AppSpacing.xxl,
                  )
                : _Models(
                    models: models,
                    controller: _scroll,
                    onSelect: _select,
                  ),
        },
      ),
    );
  }
}

/// Replacing with nothing to choose from: no data, or no fitting model.
class _Unavailable extends StatelessWidget {
  const _Unavailable({required this.state});

  final CatalogState state;

  @override
  Widget build(BuildContext context) {
    if (state is! CatalogContent && state is! CatalogEmpty) {
      return CatalogStateBody(state: state);
    }
    final l10n = AppLocalizations.of(context);
    return StateView(
      icon: Icons.weekend,
      iconColor: Theme.of(context).colorScheme.onSurfaceVariant,
      title: l10n.catalogReplaceUnavailableTitle,
      message: l10n.catalogReplaceUnavailableHint,
      primaryLabel: l10n.catalogBack,
      onPrimary: () => unawaited(Navigator.of(context).maybePop()),
    );
  }
}

class _Models extends StatelessWidget {
  const _Models({
    required this.models,
    required this.controller,
    required this.onSelect,
  });

  final List<CatalogModel> models;
  final ScrollController controller;
  final ValueChanged<CatalogModel> onSelect;

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, constraints) {
      final columns = catalogColumns(context, constraints.maxWidth);
      final width =
          (constraints.maxWidth -
              AppSpacing.lg * 2 -
              AppSpacing.sm * (columns - 1)) /
          columns;
      return CustomScrollView(
        controller: controller,
        slivers: [
          SliverPadding(
            padding: EdgeInsets.fromLTRB(
              AppSpacing.lg,
              AppSpacing.lg,
              AppSpacing.lg,
              MediaQuery.paddingOf(context).bottom + AppSpacing.lg,
            ),
            sliver: CatalogGrid(
              count: models.length,
              columns: columns,
              gap: AppSpacing.sm,
              itemBuilder: (context, i) => ModelCard(
                key: ValueKey(models[i].id),
                model: models[i],
                list: columns == 1,
                width: columns == 1 ? 96 : width,
                plateWidth: columns == 1 ? width - 96 - AppSpacing.md : width,
                onTap: () => onSelect(models[i]),
              ),
            ),
          ),
        ],
      );
    },
  );
}

/// One chip per type with applied tags (`catalog.md`, 3.1).
class _Chips extends ConsumerWidget {
  const _Chips({required this.groups, required this.onRemove});

  final List<TagGroup> groups;
  final ValueChanged<TagGroup> onRemove;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final formats = ref.watch(deviceFormattingProvider);
    final line = MediaQuery.textScalerOf(context).scale(18);
    final chip = line + 14 < 32 ? 32.0 : line + 14;
    final height = chip < kMinTouchTarget ? kMinTouchTarget : chip;
    final small = theme.textTheme.bodySmall!;
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      padding: const EdgeInsets.symmetric(
        horizontal: AppSpacing.lg,
        vertical: AppSpacing.xs,
      ),
      child: Row(
        spacing: AppSpacing.sm,
        children: [
          for (final group in groups)
            () {
              final count = group.tags.length;
              final number = formats.formatNumber(count);
              final value = count == 1 ? group.tags.single.name : number;
              return Semantics(
                container: true,
                button: true,
                label: l10n.catalogA11yRemoveFilter(
                  group.type.name,
                  count == 1 ? value : l10n.catalogA11yTagCount(count, number),
                ),
                onTap: () => onRemove(group),
                excludeSemantics: true,
                child: Stack(
                  children: [
                    Positioned.fill(
                      top: (height - chip) / 2,
                      bottom: (height - chip) / 2,
                      child: DecoratedBox(
                        decoration: BoxDecoration(
                          borderRadius: BorderRadius.circular(AppRadius.full),
                          border: Border.all(color: theme.colorScheme.outline),
                        ),
                      ),
                    ),
                    Padding(
                      padding: const EdgeInsets.only(left: AppSpacing.md),
                      child: Row(
                        children: [
                          Text.rich(
                            TextSpan(
                              children: _parts(
                                l10n.catalogChip(group.type.name, value),
                                value,
                                small.copyWith(
                                  color: theme.colorScheme.onSurfaceVariant,
                                ),
                                small,
                              ),
                            ),
                          ),
                          InkResponse(
                            onTap: () => onRemove(group),
                            child: SizedBox(
                              width: kMinTouchTarget,
                              height: height,
                              child: const Icon(Icons.close, size: 16),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              );
            }(),
        ],
      ),
    );
  }

  /// The value in the main colour, the rest of the resource in the quiet one.
  static List<TextSpan> _parts(
    String text,
    String value,
    TextStyle quiet,
    TextStyle main,
  ) {
    final at = text.lastIndexOf(value);
    if (at < 0) return [TextSpan(text: text, style: main)];
    return [
      TextSpan(text: text.substring(0, at), style: quiet),
      TextSpan(text: value, style: main),
      TextSpan(text: text.substring(at + value.length), style: quiet),
    ];
  }
}
