import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_grouping.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_card.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The line above the list: how many items the tab has.
class GalleryCounter extends StatelessWidget {
  const GalleryCounter({required this.count, required this.formats, super.key});

  final int count;
  final DeviceFormats formats;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Padding(
      padding: const EdgeInsets.fromLTRB(
        AppSpacing.lg,
        AppSpacing.lg,
        AppSpacing.lg,
        0,
      ),
      child: Align(
        alignment: AlignmentDirectional.centerStart,
        child: Text(
          AppLocalizations.of(context)
              .galleryItemCount(count, formats.formatNumber(count)),
          style: theme.textTheme.bodySmall?.copyWith(
            color: theme.colorScheme.onSurfaceVariant,
          ),
        ),
      ),
    );
  }
}

/// The content of a tab: the counter, then the date groups with their cards.
/// Groups are computed on every build from [now].
class GalleryList extends StatelessWidget {
  const GalleryList({
    required this.items,
    required this.formats,
    required this.now,
    this.controller,
    this.onOpen,
    super.key,
  });

  final List<GalleryItem> items;
  final DeviceFormats formats;
  final DateTime now;
  final ScrollController? controller;
  final ValueChanged<GalleryItem>? onOpen;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final style = Theme.of(context).textTheme.headlineSmall;
    // Headers and cards in one flat list, so that cards are built lazily.
    final entries = <Object>[
      for (final section in groupByDate(
        items,
        now: now,
        toLocal: formats.toLocal,
      )) ...[section.group, ...section.items],
    ];
    return ListView.builder(
      controller: controller,
      padding: EdgeInsets.only(
        top: MediaQuery.paddingOf(context).top,
        bottom: MediaQuery.paddingOf(context).bottom + AppSpacing.lg,
      ),
      itemCount: entries.length + 1,
      itemBuilder: (context, index) {
        if (index == 0) {
          return GalleryCounter(count: items.length, formats: formats);
        }
        final entry = entries[index - 1];
        final top = entry is GalleryGroup && index > 1
            ? AppSpacing.xxl
            : AppSpacing.lg;
        return Padding(
          padding: EdgeInsets.fromLTRB(AppSpacing.lg, top, AppSpacing.lg, 0),
          child: switch (entry) {
            final GalleryGroup group => Semantics(
              header: true,
              child: Text(switch (group) {
                GalleryGroup.previous7Days => l10n.galleryGroup7,
                GalleryGroup.previous30Days => l10n.galleryGroup30,
                GalleryGroup.older => l10n.galleryGroupOlder,
              }, style: style),
            ),
            _ => GalleryCard(
              key: ValueKey((entry as GalleryItem).id),
              item: entry,
              date: formats.formatDateTime(entry.savedAt),
              onTap: onOpen == null ? null : () => onOpen!(entry),
            ),
          },
        );
      },
    );
  }
}
