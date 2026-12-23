import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_header.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_list.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_menu.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_skeleton.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Pure rendering of a [GalleryState]; no providers, no logic.
class GalleryView extends StatefulWidget {
  const GalleryView({
    required this.state,
    required this.now,
    this.kind = GalleryItemKind.design,
    required this.formats,
    this.onRetry,
    this.bottomBar,
    this.scrollController,
    this.onOpen,
    this.onGuide,
    this.onTopExtent,
    this.grid = false,
    this.onToggleView,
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

  final VoidCallback? onGuide;

  /// Told how tall the top part is now, below the safe area.
  final ValueChanged<double>? onTopExtent;

  /// Grid instead of list.
  final bool grid;
  final VoidCallback? onToggleView;

  @override
  State<GalleryView> createState() => _GalleryViewState();
}

class _GalleryViewState extends State<GalleryView> {
  /// Where the list of the tab is scrolled to.
  double _offset = 0;
  double? _reported;

  /// Only a list scrolls the large title away; the other states keep it.
  double _collapsed(BuildContext context) => switch (widget.state) {
    GalleryContent() ||
    GalleryOffline() => _offset.clamp(0, galleryLargeTitleHeight(context)),
    _ => 0,
  };

  bool _onScroll(ScrollMetrics metrics, int depth) {
    if (depth == 0 &&
        metrics.axis == Axis.vertical &&
        metrics.pixels != _offset) {
      setState(() => _offset = metrics.pixels);
    }
    return false;
  }

  void _report(double extent) {
    if (extent == _reported) return;
    _reported = extent;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) widget.onTopExtent?.call(extent);
    });
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final scans = widget.kind == GalleryItemKind.scan;
    final collapsed = _collapsed(context);
    _report(galleryHeaderHeight(context, collapsed: collapsed));
    return Scaffold(
      extendBody: true,
      bottomNavigationBar: widget.bottomBar,
      body: Stack(
        children: [
          Positioned.fill(
            child: NotificationListener<ScrollMetricsNotification>(
              onNotification: (n) => _onScroll(n.metrics, n.depth),
              child: NotificationListener<ScrollUpdateNotification>(
                onNotification: (n) => _onScroll(n.metrics, n.depth),
                child: Builder(
                  builder: (context) {
                    // The content scrolls under the top part.
                    final media = MediaQuery.of(context);
                    return MediaQuery(
                      data: media.copyWith(
                        padding: media.padding.copyWith(
                          top: media.padding.top + galleryHeaderHeight(context),
                        ),
                      ),
                      child: _content(context),
                    );
                  },
                ),
              ),
            ),
          ),
          Positioned(
            top: 0,
            left: 0,
            right: 0,
            child: GalleryHeader(
              title: scans ? l10n.galleryTitleScans : l10n.galleryTitleDesigns,
              collapsed: collapsed,
              actions: [
                IconButton(
                  onPressed: widget.onGuide,
                  tooltip: l10n.galleryGuide,
                  icon: const Icon(Icons.help_outline, size: 24),
                  color: context.extraColors.textAction,
                ),
                _more(context),
              ],
            ),
          ),
        ],
      ),
    );
  }

  /// "More"; nothing to do while loading and after a failed read.
  Widget _more(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final colors = context.extraColors;
    final enabled = switch (widget.state) {
      GalleryLoading() || GalleryError() => false,
      _ => widget.onToggleView != null,
    };
    return GalleryMenu(
      width: 250,
      items: [
        (
          label: widget.grid ? l10n.galleryViewList : l10n.galleryViewGrid,
          icon: widget.grid ? Icons.view_list : Icons.grid_view,
          onSelected: () => widget.onToggleView?.call(),
        ),
      ],
      builder: (context, open, focus) => IconButton(
        focusNode: focus,
        onPressed: enabled ? open : null,
        tooltip: l10n.galleryMore,
        icon: const Icon(Icons.more_horiz, size: 24),
        color: colors.textAction,
        disabledColor: colors.textTertiary,
      ),
    );
  }

  Widget _content(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final kind = widget.kind;
    final formats = widget.formats;
    final scans = kind == GalleryItemKind.scan;
    return switch (widget.state) {
      GalleryLoading() => GallerySkeleton(grid: widget.grid),
      GalleryEmpty() => _BelowTop(
        child: Column(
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
      ),
      GalleryError() => _BelowTop(
        child: _AboveBar(
          child: StateView.error(
            context,
            message: scans ? l10n.galleryErrorScans : l10n.galleryErrorDesigns,
            onRetry: () => widget.onRetry?.call(),
          ),
        ),
      ),
      GalleryContent(:final items) ||
      GalleryOffline(:final items) => GalleryList(
        key: PageStorageKey((kind, widget.grid)),
        grid: widget.grid,
        controller: widget.scrollController,
        onOpen: widget.onOpen,
        items: items,
        formats: formats,
        now: widget.now,
      ),
    };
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

/// For a state that does not scroll under the top part.
class _BelowTop extends StatelessWidget {
  const _BelowTop({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) => Padding(
    padding: EdgeInsets.only(top: MediaQuery.paddingOf(context).top),
    child: child,
  );
}
