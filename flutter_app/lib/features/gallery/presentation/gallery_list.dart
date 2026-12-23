import 'dart:async';
import 'dart:math';

import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_grouping.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_card.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_header.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The line above the list: how many items the tab has.
class GalleryCounter extends StatelessWidget {
  const GalleryCounter({
    required this.count,
    required this.formats,
    this.total,
    this.textKey,
    super.key,
  });

  /// On the text, to move a screen reader to it.
  final Key? textKey;

  /// Shown items; with a search, the matching ones.
  final int count;

  /// All items of the tab while searching, else null.
  final int? total;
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
        child: _Announced(
          key: textKey,
          text: _text(AppLocalizations.of(context)),
          style: theme.textTheme.bodySmall?.copyWith(
            color: theme.colorScheme.onSurfaceVariant,
          ),
        ),
      ),
    );
  }

  String _text(AppLocalizations l10n) {
    final total = this.total;
    return total == null
        ? l10n.galleryItemCount(count, formats.formatNumber(count))
        : l10n.gallerySearchCount(
            total,
            formats.formatNumber(count),
            formats.formatNumber(total),
          );
  }
}

/// A text a screen reader always reads as it is shown, and announces on its
/// own only after it has not changed for 500 ms, so that typing in the search
/// is not talked over.
class _Announced extends StatefulWidget {
  const _Announced({required this.text, this.style, super.key});

  final String text;
  final TextStyle? style;

  @override
  State<_Announced> createState() => _AnnouncedState();
}

class _AnnouncedState extends State<_Announced> {
  /// The text is a live region only once it stays.
  bool _settled = false;
  Timer? _pause;

  @override
  void initState() {
    super.initState();
    _wait();
  }

  @override
  void didUpdateWidget(_Announced oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.text != widget.text) _wait();
  }

  void _wait() {
    _settled = false;
    _pause?.cancel();
    _pause = Timer(
      const Duration(milliseconds: 500),
      () => setState(() => _settled = true),
    );
  }

  @override
  void dispose() {
    _pause?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Semantics(
    container: true,
    liveRegion: _settled,
    label: widget.text,
    excludeSemantics: true,
    child: Text(widget.text, style: widget.style),
  );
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
    this.grid = false,
    this.total,
    this.checkingAr = false,
    this.selected,
    this.counterKey,
    super.key,
  });

  final Key? counterKey;

  final List<GalleryItem> items;
  final DeviceFormats formats;
  final DateTime now;
  final ScrollController? controller;
  final ValueChanged<GalleryItem>? onOpen;
  final bool grid;

  /// All items of the tab while [items] are the matches of a search.
  final int? total;

  /// Designs cannot be opened until the AR support is checked.
  final bool checkingAr;

  /// The selection mode: the picked ids, null outside it.
  final Set<String>? selected;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final style = Theme.of(context).textTheme.headlineSmall;
    final columns = galleryColumns(context);
    // Headers and cards (or rows of the grid) in one flat list, so that they
    // are built lazily.
    final entries = <Object>[
      for (final section in groupByDate(
        items,
        now: now,
        toLocal: formats.toLocal,
      )) ...[
        section.group,
        if (grid)
          for (var i = 0; i < section.items.length; i += columns)
            section.items.sublist(i, min(i + columns, section.items.length))
        else
          ...section.items,
      ],
    ];
    // While searching, a short result can still be scrolled as far as the
    // large title, so that the collapsed top does not open by itself.
    final spare = total == null ? 0.0 : galleryLargeTitleHeight(context);
    final list = SliverList.builder(
      itemCount: entries.length + 1,
      itemBuilder: (context, index) {
        if (index == 0) {
          return GalleryCounter(
            textKey: counterKey,
            count: items.length,
            total: total,
            formats: formats,
          );
        }
        final entry = entries[index - 1];
        final top = entry is GalleryGroup && index > 1
            ? AppSpacing.xxl
            // Rows of one group are as close as the tiles in a row.
            : entry is List && entries[index - 2] is List
            ? AppSpacing.sm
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
            final List<GalleryItem> row => IntrinsicHeight(
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                spacing: AppSpacing.sm,
                children: [
                  for (var i = 0; i < columns; i++)
                    Expanded(
                      child: i < row.length
                          ? _card(row[i])
                          : const SizedBox.shrink(),
                    ),
                ],
              ),
            ),
            _ => _card(entry as GalleryItem),
          },
        );
      },
    );
    return CustomScrollView(
      controller: controller,
      slivers: [
        SliverPadding(
          padding: EdgeInsets.only(
            top: MediaQuery.paddingOf(context).top,
            bottom: MediaQuery.paddingOf(context).bottom + AppSpacing.lg,
          ),
          sliver: list,
        ),
        if (spare > 0)
          SliverLayoutBuilder(
            builder: (context, constraints) => SliverToBoxAdapter(
              child: SizedBox(
                height: max(
                  0,
                  constraints.viewportMainAxisExtent +
                      spare -
                      constraints.precedingScrollExtent,
                ),
              ),
            ),
          ),
      ],
    );
  }

  Widget _card(GalleryItem item) => GalleryCard(
    key: ValueKey(item.id),
    item: item,
    date: formats.formatDateTime(item.savedAt),
    grid: grid,
    checking: checkingAr && item.kind == GalleryItemKind.design,
    selected: selected?.contains(item.id),
    onTap: onOpen == null ? null : () => onOpen!(item),
  );
}

/// 3 columns; 2 with a font above 130% or on a screen narrower than 340.
int galleryColumns(BuildContext context) =>
    MediaQuery.textScalerOf(context).scale(10) > 13 ||
        MediaQuery.sizeOf(context).width < 340
    ? 2
    : 3;
