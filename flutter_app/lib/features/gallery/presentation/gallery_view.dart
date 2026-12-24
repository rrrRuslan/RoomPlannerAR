import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_query.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_header.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_list.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_menu.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_search_field.dart';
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
    this.query = '',
    this.onQueryChanged,
    this.checkingAr = false,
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

  /// The search text.
  final String query;
  final ValueChanged<String>? onQueryChanged;

  /// The AR support of the device is still being checked.
  final bool checkingAr;

  @override
  State<GalleryView> createState() => _GalleryViewState();
}

class _GalleryViewState extends State<GalleryView> {
  /// Where the list of the tab is scrolled to.
  double _offset = 0;
  double? _reported;

  late final _query = TextEditingController(text: widget.query);
  final _focus = FocusNode();

  /// "Back" closes an open menu first.
  bool _menuOpen = false;

  /// The query each tab was last shown with.
  final _shownQuery = <GalleryItemKind, String>{};

  @override
  void initState() {
    super.initState();
    // "Cancel" is there while the field has the focus.
    _focus.addListener(() => setState(() {}));
    _shownQuery[widget.kind] = widget.query;
  }

  @override
  void didUpdateWidget(GalleryView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.query != _query.text) _query.text = widget.query;
    _toStartOnNewQuery();
  }

  /// A tab shown with another non-empty query starts at its start, so that the
  /// counter and the first matches are in sight; a collapsed top stays so.
  void _toStartOnNewQuery() {
    final query = widget.query;
    final shown = _shownQuery[widget.kind];
    _shownQuery[widget.kind] = query;
    if (query.isEmpty || query == shown) return;
    // After the layout: the filtered list has its extent then.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final controller = widget.scrollController;
      if (!mounted || controller == null || !controller.hasClients) return;
      final start = galleryLargeTitleHeight(context);
      if (controller.offset > start) controller.jumpTo(start);
    });
  }

  @override
  void dispose() {
    _query.dispose();
    _focus.dispose();
    super.dispose();
  }

  /// The items of the tab the search leaves; null without items.
  List<GalleryItem>? get _found => switch (widget.state) {
    GalleryContent(:final items) || GalleryOffline(:final items) =>
      widget.query.isEmpty ? items : searchByName(items, widget.query),
    _ => null,
  };

  void _change(String query) => widget.onQueryChanged?.call(query);

  void _cancel() {
    _query.clear();
    _focus.unfocus();
    _change('');
  }

  bool _onMenu(GalleryMenuNotification menu) {
    if (menu.open) {
      _menuOpen = true;
    } else {
      // The same "back" that closed it must still see it as open.
      WidgetsBinding.instance.addPostFrameCallback((_) => _menuOpen = false);
    }
    return true;
  }

  /// Only a list scrolls the large title away; the other states keep it.
  double _collapsed(BuildContext context) => (_found?.isEmpty ?? true)
      ? 0
      : _offset.clamp(0, galleryLargeTitleHeight(context));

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
    final searchable = switch (widget.state) {
      GalleryLoading() || GalleryError() => false,
      _ => true,
    };
    final scaffold = Scaffold(
      extendBody: true,
      bottomNavigationBar: widget.bottomBar,
      body: Stack(
        children: [
          Positioned.fill(
            child: NotificationListener<ScrollMetricsNotification>(
              onNotification: (n) => _onScroll(n.metrics, n.depth),
              child: NotificationListener<ScrollUpdateNotification>(
                onNotification: (n) {
                  // Scrolling the list puts the keyboard away.
                  if (n.dragDetails != null && n.depth == 0) _focus.unfocus();
                  return _onScroll(n.metrics, n.depth);
                },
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
              leading: _focus.hasFocus || widget.query.isNotEmpty
                  ? TextButton(
                      onPressed: _cancel,
                      child: Text(
                        l10n.galleryCancel,
                        maxLines: 1,
                        style: Theme.of(context).textTheme.titleMedium
                            ?.copyWith(color: context.extraColors.textAction),
                      ),
                    )
                  : null,
              search: GallerySearchField(
                controller: _query,
                focusNode: _focus,
                enabled: searchable,
                onChanged: _change,
              ),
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
    final keyboard =
        _focus.hasFocus && MediaQuery.viewInsetsOf(context).bottom > 0;
    return NotificationListener<GalleryMenuNotification>(
      onNotification: _onMenu,
      child: PopScope(
        canPop: widget.query.isEmpty && !keyboard,
        onPopInvokedWithResult: (didPop, _) {
          if (didPop || _menuOpen) return;
          // With the keyboard open "back" only puts it away.
          if (keyboard) {
            _focus.unfocus();
          } else {
            _cancel();
          }
        },
        child: scaffold,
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
      GalleryOffline(:final items) when _found!.isEmpty => _BelowTop(
        child: Column(
          children: [
            GalleryCounter(count: 0, total: items.length, formats: formats),
            Expanded(
              child: _AboveBar(
                child: StateView(
                  icon: Icons.search_off,
                  iconColor: Theme.of(context).colorScheme.onSurfaceVariant,
                  title: scans
                      ? l10n.galleryNoResultsScans
                      : l10n.galleryNoResultsDesigns,
                  message: l10n.galleryNoResultsHint,
                  topAligned: true,
                ),
              ),
            ),
          ],
        ),
      ),
      GalleryContent(:final items) ||
      GalleryOffline(:final items) => GalleryList(
        key: PageStorageKey((kind, widget.grid)),
        grid: widget.grid,
        controller: widget.scrollController,
        onOpen: widget.onOpen,
        items: _found!,
        total: widget.query.isEmpty ? null : items.length,
        checkingAr: widget.checkingAr,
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
