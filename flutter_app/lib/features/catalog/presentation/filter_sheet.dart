import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/tag_filter.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_flow.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_controller.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The filter of an open category (`catalog.md`, 5); completes with `true`
/// when it was closed with "Show".
ModalBottomSheetRoute<bool> filterRoute(
  BuildContext context,
  CategoryOpening opening,
) {
  final media = MediaQuery.of(context);
  final localizations = MaterialLocalizations.of(context);
  return _FilterRoute(
    barrierLabel: localizations.scrimLabel,
    barrierOnTapHint: localizations.scrimOnTapHint(
      localizations.bottomSheetLabel,
    ),
    modalBarrierColor: Theme.of(context).colorScheme.scrim,
    settings: const RouteSettings(name: filterRouteName),
    sheetAnimationStyle: media.disableAnimations
        ? AnimationStyle.noAnimation
        : null,
    constraints: BoxConstraints(
      maxHeight: media.size.height - media.padding.top - AppSpacing.sm,
    ),
    // The surface is drawn inside, so that it follows a change of the theme.
    backgroundColor: Colors.transparent,
    elevation: 0,
    builder: (context) {
      const radius = BorderRadius.vertical(top: Radius.circular(AppRadius.lg));
      return DecoratedBox(
        decoration: const BoxDecoration(
          borderRadius: radius,
          boxShadow: AppElevation.dialog,
        ),
        child: Material(
          color: context.extraColors.surfaceElevated,
          borderRadius: radius,
          clipBehavior: Clip.antiAlias,
          child: _FilterSheet(opening: opening),
        ),
      );
    },
  );
}

/// A tap on the scrim closes the whole sheet from either level, while "Back"
/// of the system and a swipe go one level up.
class _FilterRoute extends ModalBottomSheetRoute<bool> {
  _FilterRoute({
    required super.builder,
    super.barrierLabel,
    super.barrierOnTapHint,
    super.modalBarrierColor,
    super.settings,
    super.sheetAnimationStyle,
    super.constraints,
    super.backgroundColor,
    super.elevation,
  }) : super(
         isScrollControlled: true,
         // Swipes go through [Navigator.maybePop], like "Back".
         enableDrag: false,
       );

  @override
  Widget buildModalBarrier() => AnimatedModalBarrier(
    color: animation!.drive(
      ColorTween(
        begin: barrierColor.withValues(alpha: 0),
        end: barrierColor,
      ).chain(CurveTween(curve: barrierCurve)),
    ),
    onDismiss: () => navigator?.pop(false),
    semanticsLabel: barrierLabel,
    barrierSemanticsDismissible: semanticsDismissible,
    semanticsOnTapHint: barrierOnTapHint,
  );
}

class _FilterSheet extends ConsumerStatefulWidget {
  const _FilterSheet({required this.opening});

  final CategoryOpening opening;

  @override
  ConsumerState<_FilterSheet> createState() => _FilterSheetState();
}

class _FilterSheetState extends ConsumerState<_FilterSheet> {
  final _title = GlobalKey();
  final _typeKeys = <String, GlobalKey>{};

  /// What was last shown, kept while the sheet slides away.
  CategoryOpen? _shown;

  @override
  void initState() {
    super.initState();
    focusSemantics(_title);
  }

  CategoryController get _controller =>
      ref.read(categoryControllerProvider(widget.opening).notifier);

  void _edit(FilterDraft Function(FilterDraft) change) =>
      _controller.editFilter(change);

  void _openType(String id) {
    _edit((d) => d.openType(id));
    focusSemantics(_title);
  }

  /// Back to the list of types; the screen reader to the row it came from.
  void _toTypes(FilterDraft Function(FilterDraft) change) {
    final id = _shown?.draft?.openTypeId;
    _edit(change);
    if (_typeKeys[id] case final key?) focusSemantics(key);
  }

  void _show() {
    _controller.applyFilter();
    Navigator.of(context).pop(true);
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(categoryControllerProvider(widget.opening));
    if (state is CategoryOpen && state.draft != null) _shown = state;
    final open = _shown;
    if (open == null) return const SizedBox.shrink();
    final draft = open.draft!;
    final type = open.tagTypes
        .where((t) => t.id == draft.openTypeId)
        .firstOrNull;
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final formats = ref.watch(deviceFormattingProvider);
    return PopScope(
      canPop: type == null,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _toTypes((d) => d.discardType());
      },
      child: GestureDetector(
        onVerticalDragEnd: (details) {
          if ((details.primaryVelocity ?? 0) > 300) {
            unawaited(Navigator.of(context).maybePop());
          }
        },
        child: Semantics(
          scopesRoute: true,
          explicitChildNodes: true,
          child: Padding(
            padding: EdgeInsets.fromLTRB(
              AppSpacing.lg,
              AppSpacing.lg,
              AppSpacing.lg,
              AppSpacing.lg + MediaQuery.paddingOf(context).bottom,
            ),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                // "Clear All" goes under the title when both do not fit in one
                // line: a word of the title is never broken for it.
                Wrap(
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Semantics(
                      key: _title,
                      header: true,
                      child: Text(
                        type?.name ?? l10n.catalogFilter,
                        style: theme.textTheme.titleLarge,
                      ),
                    ),
                    if (type == null)
                      TextButton(
                        onPressed: draft.current.isEmpty
                            ? null
                            : () => _edit((d) => d.clearAll()),
                        style: TextButton.styleFrom(
                          foregroundColor: theme.colorScheme.error,
                          disabledForegroundColor:
                              context.extraColors.textTertiary,
                          minimumSize: const Size(
                            kMinTouchTarget,
                            kMinTouchTarget,
                          ),
                          textStyle: theme.textTheme.titleSmall,
                        ),
                        child: Text(l10n.catalogClearAll),
                      ),
                  ],
                ),
                const SizedBox(height: AppSpacing.lg),
                Flexible(
                  child: ListView(
                    key: ValueKey(type?.id),
                    shrinkWrap: true,
                    // Content that fits must leave the swipe to the sheet.
                    primary: false,
                    padding: EdgeInsets.zero,
                    children: type == null
                        ? [
                            for (final t in open.tagTypes)
                              _typeRow(t, draft, l10n),
                          ]
                        : [
                            _Row(
                              checked: draft.allSelected(type),
                              onTap: () => _edit((d) => d.toggleAll(type)),
                              label: l10n.catalogSelectAll,
                              child: Row(
                                children: [
                                  Expanded(
                                    child: Text(
                                      l10n.catalogSelectAll,
                                      style: theme.textTheme.bodyLarge,
                                    ),
                                  ),
                                  _Box(checked: draft.allSelected(type)),
                                ],
                              ),
                            ),
                            for (final tag in type.tags)
                              _tagRow(type, tag, draft, l10n),
                          ],
                  ),
                ),
                const SizedBox(height: AppSpacing.lg),
                _Buttons(
                  back: l10n.catalogBack,
                  onBack: () => type == null
                      ? Navigator.of(context).pop(false)
                      : _toTypes((d) => d.discardType()),
                  primary: type == null
                      ? l10n.catalogShow(formats.formatNumber(open.draftCount))
                      : l10n.catalogSave,
                  onPrimary: type == null
                      ? _show
                      : () => _toTypes((d) => d.saveType()),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget _typeRow(
    CatalogTagType type,
    FilterDraft draft,
    AppLocalizations l10n,
  ) {
    final count = draft.selectedCount(type);
    final number = ref.read(deviceFormattingProvider).formatNumber(count);
    return _Row(
      key: _typeKeys[type.id] ??= GlobalKey(),
      onTap: () => _openType(type.id),
      label: count == 0
          ? l10n.catalogA11yTypeAny(type.name)
          : l10n.catalogA11yTypeSelected(type.name, count, number),
      child: _TypeLine(
        name: type.name,
        value: count == 0 ? l10n.catalogFilterAny : number,
      ),
    );
  }

  Widget _tagRow(
    CatalogTagType type,
    CatalogTag tag,
    FilterDraft draft,
    AppLocalizations l10n,
  ) {
    final theme = Theme.of(context);
    final tertiary = context.extraColors.textTertiary;
    final checked = draft.current.contains(tag.id);
    return _Row(
      checked: checked,
      onTap: tag.locked ? null : () => _edit((d) => d.toggle(tag)),
      label: tag.locked ? l10n.catalogA11yComingSoon(tag.name) : tag.name,
      child: Row(
        children: [
          if (tag.iconUrl != null) ...[
            Container(
              width: 24,
              height: 24,
              // Room icons are line art, not a swatch: no circle to clip to.
              clipBehavior: type.isRoom ? Clip.none : Clip.antiAlias,
              // Colours and materials are round, with a rim so that white
              // and black do not vanish.
              foregroundDecoration: type.isRoom
                  ? null
                  : BoxDecoration(
                      shape: BoxShape.circle,
                      border: Border.all(color: theme.colorScheme.outline),
                    ),
              decoration: type.isRoom
                  ? null
                  : const BoxDecoration(shape: BoxShape.circle),
              child: CatalogPicture(
                url: tag.iconUrl,
                width: 24,
                fit: BoxFit.cover,
                tint: !type.isRoom
                    ? null
                    : tag.locked
                    ? tertiary
                    : theme.colorScheme.onSurface,
                placeholder: false,
              ),
            ),
            const SizedBox(width: AppSpacing.md),
          ],
          Expanded(
            child: Text(
              tag.name,
              style: theme.textTheme.bodyLarge?.copyWith(
                color: tag.locked ? tertiary : null,
              ),
            ),
          ),
          if (tag.locked)
            Icon(Icons.lock, size: 24, color: tertiary)
          else
            _Box(checked: checked),
        ],
      ),
    );
  }
}

/// A row of either level; a checkbox when [checked] is given.
class _Row extends StatelessWidget {
  const _Row({
    required this.label,
    required this.onTap,
    required this.child,
    this.checked,
    super.key,
  });

  final String label;
  final VoidCallback? onTap;
  final Widget child;
  final bool? checked;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: AppSpacing.sm),
    child: Semantics(
      container: true,
      button: checked == null,
      checked: checked,
      enabled: onTap != null,
      label: label,
      onTap: onTap,
      excludeSemantics: true,
      child: Material(
        color: context.extraColors.glass,
        borderRadius: BorderRadius.circular(AppRadius.md),
        clipBehavior: Clip.antiAlias,
        child: PressSurface(
          onTap: onTap,
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: kMinTouchTarget),
            child: Padding(
              padding: const EdgeInsets.symmetric(
                horizontal: AppSpacing.lg,
                vertical: AppSpacing.md,
              ),
              child: child,
            ),
          ),
        ),
      ),
    ),
  );
}

/// A type and what is chosen in it, side by side; the value goes under the name
/// when they would not fit without breaking a word.
class _TypeLine extends StatelessWidget {
  const _TypeLine({required this.name, required this.value});

  final String name;
  final String value;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final nameText = Text(name, style: theme.textTheme.bodyLarge);
    final valueText = Text(value, style: theme.textTheme.titleSmall);
    return LayoutBuilder(
      builder: (context, constraints) {
        final room = constraints.maxWidth - AppSpacing.md - 24;
        final beside =
            textWidths(context, name, theme.textTheme.bodyLarge).word +
                AppSpacing.md +
                textWidths(context, value, theme.textTheme.titleSmall).line <=
            room;
        return Row(
          spacing: AppSpacing.md,
          children: [
            Expanded(
              child: beside
                  ? nameText
                  : Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [nameText, valueText],
                    ),
            ),
            if (beside) valueText,
            const Icon(Icons.chevron_right, size: 24),
          ],
        );
      },
    );
  }
}

class _Box extends StatelessWidget {
  const _Box({required this.checked});

  final bool checked;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      width: 24,
      height: 24,
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(AppSpacing.xs),
        color: checked ? scheme.primary : null,
        border: checked ? null : Border.all(color: scheme.onSurface, width: 2),
      ),
      child: checked
          ? Icon(Icons.check, size: 16, color: scheme.onPrimary)
          : null,
    );
  }
}

/// "Back" and the main action side by side; one under the other, the main one
/// first, when they would not fit.
class _Buttons extends StatelessWidget {
  const _Buttons({
    required this.back,
    required this.onBack,
    required this.primary,
    required this.onPrimary,
  });

  final String back;
  final VoidCallback onBack;
  final String primary;
  final VoidCallback onPrimary;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    Widget button(String label, VoidCallback onTap, Color fill, Color text) =>
        FilledButton(
          onPressed: onTap,
          style: FilledButton.styleFrom(
            backgroundColor: fill,
            foregroundColor: text,
            textStyle: theme.textTheme.titleMedium,
          ),
          child: Text(label, textAlign: TextAlign.center),
        );
    final second = button(
      back,
      onBack,
      scheme.surfaceContainerHighest,
      scheme.onSurface,
    );
    final first = button(primary, onPrimary, scheme.primary, scheme.onPrimary);
    final stacked = fontScaleOf(context) > 1.3;
    return stacked
        ? Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: AppSpacing.sm,
            children: [first, second],
          )
        : Row(
            spacing: AppSpacing.sm,
            children: [
              Expanded(child: second),
              Expanded(child: first),
            ],
          );
  }
}
