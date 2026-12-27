import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_controller.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_flow.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_state_body.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// "Catalog": rooms and the categories of the selected one (`catalog.md`, 2).
class CatalogScreen extends ConsumerStatefulWidget {
  const CatalogScreen({required this.insertion, super.key});

  final ModelInsertion insertion;

  @override
  ConsumerState<CatalogScreen> createState() => _CatalogScreenState();
}

class _CatalogScreenState extends ConsumerState<CatalogScreen> {
  final _messenger = GlobalKey<ScaffoldMessengerState>();
  final _categoryKeys = <String, GlobalKey>{};

  GlobalKey _keyOf(String category) =>
      _categoryKeys[category] ??= GlobalKey(debugLabel: category);

  Future<void> _open(String categoryId, String roomId) async {
    await openCategory(context, categoryId, roomId, widget.insertion);
    // A screen reader returns to the card it left from.
    if (mounted) focusSemantics(_keyOf(categoryId));
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(catalogProvider);
    final selected = ref.watch(roomSelectionProvider);
    return CatalogPage(
      title: AppLocalizations.of(context).catalogTitle,
      messengerKey: _messenger,
      body: switch (state) {
        CatalogContent(:final catalog) =>
          catalog.room(selected) == null
              // The stored choice is being read.
              ? const SizedBox.shrink()
              : _Content(
                  catalog: catalog,
                  room: catalog.room(selected)!,
                  keyOf: _keyOf,
                  onOpen: (category) => unawaited(_open(category, selected!)),
                ),
        _ => CatalogStateBody(state: state),
      },
    );
  }
}

class _Content extends ConsumerStatefulWidget {
  const _Content({
    required this.catalog,
    required this.room,
    required this.keyOf,
    required this.onOpen,
  });

  final Catalog catalog;
  final CatalogRoom room;
  final GlobalKey Function(String category) keyOf;
  final ValueChanged<String> onOpen;

  @override
  ConsumerState<_Content> createState() => _ContentState();
}

class _ContentState extends ConsumerState<_Content>
    with SingleTickerProviderStateMixin {
  /// The categories fade in when the room changes.
  late final _fade = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 200),
    value: 1,
  );

  @override
  void didUpdateWidget(_Content oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.room.id != widget.room.id &&
        !MediaQuery.disableAnimationsOf(context)) {
      _fade.forward(from: 0);
    }
  }

  @override
  void dispose() {
    _fade.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final room = widget.room;
    return LayoutBuilder(
      builder: (context, constraints) {
        final columns = catalogColumns(context, constraints.maxWidth);
        final width =
            (constraints.maxWidth - AppSpacing.lg * (columns + 1)) / columns;
        return CustomScrollView(
          slivers: [
            SliverToBoxAdapter(
              child: _Rooms(
                rooms: widget.catalog.rooms,
                selected: room.id,
                onSelect: ref.read(roomSelectionProvider.notifier).select,
              ),
            ),
            if (room.categories.isEmpty)
              SliverFillRemaining(
                hasScrollBody: false,
                child: Center(
                  child: Text(
                    l10n.catalogNoCategories,
                    style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                      color: Theme.of(context).colorScheme.onSurfaceVariant,
                    ),
                  ),
                ),
              )
            else
              SliverPadding(
                padding: EdgeInsets.fromLTRB(
                  AppSpacing.lg,
                  0,
                  AppSpacing.lg,
                  MediaQuery.paddingOf(context).bottom + AppSpacing.lg,
                ),
                sliver: SliverFadeTransition(
                  opacity: _fade,
                  sliver: CatalogGrid(
                    count: room.categories.length,
                    columns: columns,
                    gap: AppSpacing.lg,
                    itemBuilder: (context, i) {
                      final category = room.categories[i];
                      return _CategoryCard(
                        key: widget.keyOf(category.id),
                        category: category,
                        list: columns == 1,
                        width: columns == 1 ? 96 : width,
                        onOpen: () => widget.onOpen(category.id),
                      );
                    },
                  ),
                ),
              ),
          ],
        );
      },
    );
  }
}

class _Rooms extends ConsumerStatefulWidget {
  const _Rooms({
    required this.rooms,
    required this.selected,
    required this.onSelect,
  });

  final List<CatalogRoom> rooms;
  final String selected;
  final ValueChanged<String> onSelect;

  @override
  ConsumerState<_Rooms> createState() => _RoomsState();
}

class _RoomsState extends ConsumerState<_Rooms> {
  final _keys = <String, GlobalKey>{};

  @override
  void initState() {
    super.initState();
    // The strip opens already at the selected room.
    _show(Duration.zero);
  }

  @override
  void didUpdateWidget(_Rooms oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.selected != widget.selected) {
      _show(
        MediaQuery.disableAnimationsOf(context)
            ? Duration.zero
            : const Duration(milliseconds: 200),
      );
    }
  }

  void _show(Duration duration) {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final card = _keys[widget.selected]?.currentContext;
      if (!mounted || card == null) return;
      final object = card.findRenderObject()!;
      // Only the strip moves, not the page.
      unawaited(
        Scrollable.of(card, axis: Axis.horizontal).position.ensureVisible(
          object,
          alignmentPolicy: ScrollPositionAlignmentPolicy.keepVisibleAtEnd,
          duration: duration,
        ),
      );
    });
  }

  @override
  Widget build(BuildContext context) {
    final scale = MediaQuery.textScalerOf(context).scale(100) / 100;
    final screen = MediaQuery.sizeOf(context).width;
    final width = scale > 1.3 ? (screen - 64).clamp(0.0, 200.0) : 144.0;
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      padding: const EdgeInsets.all(AppSpacing.lg),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: AppSpacing.sm,
        children: [
          for (final room in widget.rooms)
            _RoomCard(
              key: _keys[room.id] ??= GlobalKey(),
              room: room,
              width: width,
              selected: room.id == widget.selected,
              onTap: () => widget.onSelect(room.id),
            ),
        ],
      ),
    );
  }
}

class _RoomCard extends StatelessWidget {
  const _RoomCard({
    required this.room,
    required this.width,
    required this.selected,
    required this.onTap,
    super.key,
  });

  final CatalogRoom room;
  final double width;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final radius = BorderRadius.circular(AppRadius.lg);
    final onTap = room.active ? this.onTap : null;
    final poster = AspectRatio(
      aspectRatio: 21 / 20,
      child: ClipRRect(
        borderRadius: radius,
        child: ColoredBox(
          color: scheme.surfaceContainerHighest,
          child: CatalogPicture(
            url: room.posterUrl,
            width: width,
            fit: BoxFit.cover,
          ),
        ),
      ),
    );
    return Semantics(
      container: true,
      button: true,
      selected: selected,
      enabled: room.active,
      label: room.active ? room.name : l10n.catalogA11yComingSoon(room.name),
      onTap: onTap,
      excludeSemantics: true,
      child: SizedBox(
        width: width,
        child: PressSurface(
          onTap: onTap,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Stack(
                children: [
                  Opacity(opacity: room.active ? 1 : 0.4, child: poster),
                  if (selected) ...[
                    Positioned.fill(
                      child: DecoratedBox(
                        decoration: BoxDecoration(
                          borderRadius: radius,
                          border: Border.all(color: scheme.primary, width: 3),
                        ),
                      ),
                    ),
                    Positioned(
                      top: AppSpacing.sm,
                      right: AppSpacing.sm,
                      child: _Circle(
                        size: 24,
                        color: scheme.primary,
                        child: Icon(
                          Icons.check,
                          size: 16,
                          color: scheme.onPrimary,
                        ),
                      ),
                    ),
                  ],
                  if (!room.active)
                    Positioned(
                      left: AppSpacing.sm,
                      right: AppSpacing.sm,
                      bottom: AppSpacing.sm,
                      child: Center(child: _ComingSoonPill()),
                    ),
                ],
              ),
              const SizedBox(height: AppSpacing.sm),
              Row(
                children: [
                  if (room.iconUrl != null) ...[
                    SizedBox.square(
                      dimension: 20,
                      child: CatalogPicture(
                        url: room.iconUrl,
                        width: 20,
                        tint: scheme.onSurface,
                        placeholder: false,
                      ),
                    ),
                    const SizedBox(width: AppSpacing.sm),
                  ],
                  Expanded(
                    child: Text(
                      room.name,
                      style: theme.textTheme.titleSmall?.copyWith(
                        color: room.active ? null : scheme.onSurfaceVariant,
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _ComingSoonPill extends StatelessWidget {
  @override
  Widget build(BuildContext context) => DecoratedBox(
    decoration: BoxDecoration(
      color: context.extraColors.surfaceElevated,
      borderRadius: BorderRadius.circular(AppRadius.full),
    ),
    child: Padding(
      padding: const EdgeInsets.symmetric(
        horizontal: AppSpacing.sm,
        vertical: AppSpacing.xs,
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        spacing: AppSpacing.xs,
        children: [
          const Icon(Icons.schedule, size: 16),
          Flexible(
            child: Text(
              AppLocalizations.of(context).catalogComingSoon,
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.labelMedium,
            ),
          ),
        ],
      ),
    ),
  );
}

class _Circle extends StatelessWidget {
  const _Circle({required this.size, required this.color, required this.child});

  final double size;
  final Color color;
  final Widget child;

  @override
  Widget build(BuildContext context) => Container(
    width: size,
    height: size,
    decoration: BoxDecoration(color: color, shape: BoxShape.circle),
    child: Center(child: child),
  );
}

class _CategoryCard extends StatelessWidget {
  const _CategoryCard({
    required this.category,
    required this.list,
    required this.width,
    required this.onOpen,
    super.key,
  });

  final CatalogCategory category;

  /// One column: the picture at the left.
  final bool list;
  final double width;
  final VoidCallback onOpen;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    final available = category.available;
    final onTap = available ? onOpen : null;
    final picture = AspectRatio(
      aspectRatio: 5 / 4,
      child: Stack(
        fit: StackFit.expand,
        children: [
          Opacity(
            opacity: available ? 1 : 0.4,
            child: CatalogPicture(url: category.posterUrl, width: width),
          ),
          if (!available)
            Center(
              child: _Circle(
                size: 32,
                color: context.extraColors.surfaceElevated,
                child: Icon(Icons.schedule, size: 20, color: scheme.onSurface),
              ),
            ),
        ],
      ),
    );
    final title = TitlePlate(
      name: category.name,
      note: available ? null : l10n.catalogComingSoon,
    );
    return Semantics(
      container: true,
      button: true,
      enabled: available,
      label: available
          ? category.name
          : l10n.catalogA11yComingSoon(category.name),
      onTap: onTap,
      excludeSemantics: true,
      child: Material(
        color: scheme.surfaceContainerHighest,
        borderRadius: BorderRadius.circular(AppRadius.md),
        clipBehavior: Clip.antiAlias,
        child: PressSurface(
          onTap: onTap,
          child: list
              ? ConstrainedBox(
                  constraints: const BoxConstraints(minHeight: 96),
                  child: Row(
                    spacing: AppSpacing.md,
                    children: [
                      SizedBox(width: 96, child: picture),
                      Expanded(child: title),
                    ],
                  ),
                )
              : Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [picture, title],
                ),
        ),
      ),
    );
  }
}
