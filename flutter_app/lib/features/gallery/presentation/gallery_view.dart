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
    required this.formats,
    this.onRetry,
    this.bottomBar,
    this.scrollController,
    this.onOpen,
    super.key,
  });

  final GalleryState state;

  /// The tab: its texts and icon.
  final GalleryItemKind kind;

  /// The current moment: the date groups are relative to it.
  final DateTime now;
  final VoidCallback? onRetry;

  /// Lies over the content, which scrolls clear of it.
  final Widget? bottomBar;
  final ScrollController? scrollController;
  final ValueChanged<GalleryItem>? onOpen;

  /// Device formats, from `deviceFormattingProvider`.
  final DeviceFormats formats;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final scans = kind == GalleryItemKind.scan;
    return Scaffold(
      appBar: AppBar(
        title: Text(scans ? l10n.galleryTitleScans : l10n.galleryTitleDesigns),
      ),
      extendBody: true,
      bottomNavigationBar: bottomBar,
      body: switch (state) {
        GalleryLoading() => const GallerySkeleton(),
        GalleryEmpty() => Column(
          children: [
            GalleryCounter(count: 0, formats: formats),
            Expanded(
              child: _AboveBar(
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
            ),
          ],
        ),
        GalleryError() => _AboveBar(
          child: StateView.error(
            context,
            message: scans ? l10n.galleryErrorScans : l10n.galleryErrorDesigns,
            onRetry: () => onRetry?.call(),
          ),
        ),
        GalleryContent(:final items) ||
        GalleryOffline(:final items) => GalleryList(
          key: PageStorageKey(kind),
          controller: scrollController,
          onOpen: onOpen,
          items: items,
          formats: formats,
          now: now,
        ),
      },
    );
  }
}

/// Centres a state in the area above the bottom bar.
class _AboveBar extends StatelessWidget {
  const _AboveBar({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) => Padding(
    padding: EdgeInsets.only(bottom: MediaQuery.paddingOf(context).bottom),
    child: child,
  );
}
