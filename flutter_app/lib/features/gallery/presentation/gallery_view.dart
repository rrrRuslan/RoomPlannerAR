import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_list.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_skeleton.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Pure rendering of a [GalleryState]; no providers, no logic.
class GalleryView extends StatelessWidget {
  const GalleryView({
    required this.state,
    required this.now,
    this.kind = GalleryItemKind.design,
    this.formats,
    this.refreshing = false,
    this.onRetry,
    super.key,
  });

  final GalleryState state;

  /// The tab: its texts and icon.
  final GalleryItemKind kind;

  /// The current moment: the date groups are relative to it.
  final DateTime now;
  final bool refreshing;
  final VoidCallback? onRetry;

  /// Device formats; `en-001` when not given.
  final DeviceFormats? formats;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final formats = this.formats ?? DeviceFormats();
    final scans = kind == GalleryItemKind.scan;
    return Scaffold(
      appBar: AppBar(
        title: Text(l10n.galleryTitle),
        bottom: refreshing
            ? const PreferredSize(
                preferredSize: Size.fromHeight(4),
                child: LinearProgressIndicator(),
              )
            : null,
      ),
      body: switch (state) {
        GalleryLoading() => const GallerySkeleton(),
        GalleryEmpty() => Column(
          children: [
            GalleryCounter(count: 0, formats: formats),
            Expanded(
              child: StateView(
                icon: scans ? Icons.view_in_ar : Icons.weekend,
                iconColor: Theme.of(context).colorScheme.onSurfaceVariant,
                title: scans
                    ? l10n.galleryEmptyScansTitle
                    : l10n.galleryEmptyDesignsTitle,
                message: scans
                    ? l10n.galleryEmptyScansHint
                    : l10n.galleryEmptyDesignsHint,
              ),
            ),
          ],
        ),
        GalleryError() => StateView.error(
          context,
          message: scans ? l10n.galleryErrorScans : l10n.galleryErrorDesigns,
          onRetry: () => onRetry?.call(),
        ),
        GalleryContent(:final items) || GalleryOffline(:final items) =>
          GalleryList(items: items, formats: formats, now: now),
      },
    );
  }
}
