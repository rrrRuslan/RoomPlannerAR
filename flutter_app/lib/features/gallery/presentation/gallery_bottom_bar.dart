import 'dart:ui';

import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

const double _pillMinHeight = 56;

/// The floating bottom of the gallery (`gallery.md`, 1.3 and 1.4): the pill of
/// the tabs and, right of it, the action of the screen. Without tabs (iPhone
/// without LiDAR) only the action stays. Behind them the background fades in;
/// touches beside the pill and the action reach the list.
class GalleryBottomBar extends StatelessWidget {
  const GalleryBottomBar({
    this.selected,
    this.onSelect,
    this.action,
    super.key,
  });

  /// Null: no tabs.
  final GalleryItemKind? selected;
  final ValueChanged<GalleryItemKind>? onSelect;
  final Widget? action;

  @override
  Widget build(BuildContext context) {
    final background = Theme.of(context).scaffoldBackgroundColor;
    final selected = this.selected;
    return Stack(
      children: [
        Positioned.fill(
          child: IgnorePointer(
            child: DecoratedBox(
              decoration: BoxDecoration(
                gradient: LinearGradient(
                  begin: Alignment.topCenter,
                  end: Alignment.bottomCenter,
                  colors: [
                    background.withValues(alpha: 0),
                    background.withValues(alpha: 0.75),
                  ],
                ),
              ),
            ),
          ),
        ),
        Padding(
          padding: EdgeInsets.fromLTRB(
            AppSpacing.lg,
            AppSpacing.lg,
            AppSpacing.lg,
            MediaQuery.paddingOf(context).bottom + AppSpacing.sm,
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.end,
            children: [
              if (selected != null) Expanded(child: _pill(context, selected)),
              if (selected != null && action != null)
                const SizedBox(width: AppSpacing.sm),
              ?action,
            ],
          ),
        ),
      ],
    );
  }

  Widget _pill(BuildContext context, GalleryItemKind selected) {
    final l10n = AppLocalizations.of(context);
    return DecoratedBox(
      decoration: BoxDecoration(
        color: Theme.of(context).colorScheme.surfaceContainer,
        borderRadius: BorderRadius.circular(AppRadius.xl),
        boxShadow: AppElevation.floating,
      ),
      child: Padding(
        padding: const EdgeInsets.all(AppSpacing.xs),
        child: ConstrainedBox(
          constraints: const BoxConstraints(
            minHeight: _pillMinHeight - 2 * AppSpacing.xs,
          ),
          child: Semantics(
            role: SemanticsRole.tabBar,
            container: true,
            explicitChildNodes: true,
            child: IntrinsicHeight(
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  for (final (index, kind, icon, label) in [
                    (
                      1,
                      GalleryItemKind.design,
                      Icons.weekend,
                      l10n.galleryTabDesigns,
                    ),
                    (
                      2,
                      GalleryItemKind.scan,
                      Icons.view_in_ar,
                      l10n.galleryTabScans,
                    ),
                  ])
                    Expanded(
                      child: _Tab(
                        icon: icon,
                        label: label,
                        position: MaterialLocalizations.of(context)
                            .tabLabel(tabIndex: index, tabCount: 2),
                        selected: kind == selected,
                        onTap: () => onSelect?.call(kind),
                      ),
                    ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _Tab extends StatelessWidget {
  const _Tab({
    required this.icon,
    required this.label,
    required this.position,
    required this.selected,
    required this.onTap,
  });

  final IconData icon;
  final String label;

  /// "Tab 1 of 2", for a screen reader.
  final String position;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = context.extraColors;
    final color = selected
        ? colors.textAction
        : theme.colorScheme.onSurfaceVariant;
    final fill = !selected
        ? Colors.transparent
        : theme.brightness == Brightness.dark
        ? theme.colorScheme.primaryContainer
        : colors.surfaceElevated;
    final shape = BorderRadius.circular(AppRadius.full);
    return Semantics(
      role: SemanticsRole.tab,
      container: true,
      selected: selected,
      enabled: true,
      label: label,
      hint: position,
      onTap: onTap,
      excludeSemantics: true,
      child: Material(
        color: fill,
        borderRadius: shape,
        child: InkWell(
          onTap: onTap,
          borderRadius: shape,
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: kMinTouchTarget),
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: AppSpacing.xxs),
              child: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Icon(icon, size: 24, color: color),
                  const SizedBox(height: AppSpacing.xxs),
                  Text(
                    label,
                    textAlign: TextAlign.center,
                    style: theme.textTheme.labelMedium?.copyWith(color: color),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
