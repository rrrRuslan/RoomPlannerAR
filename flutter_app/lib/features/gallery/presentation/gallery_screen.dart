import 'dart:async';

import 'package:flutter/semantics.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/app_lifecycle.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/platform/wall_clock.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_query.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_bottom_bar.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_controller.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_delete_dialog.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_delete_progress.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_fab.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_search_query.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_selection.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_selection_bar.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_snackbar.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_tab.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view_mode.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The main screen. It reads the storage again every time it is seen again:
/// back from another screen or back in the app.
class GalleryScreen extends ConsumerStatefulWidget {
  const GalleryScreen({
    this.onOpenComingSoon,
    this.onOpenGuide,
    this.onCreate,
    this.creating = false,
    this.onOpenDebugCatalog,
    super.key,
  });

  /// Debug builds only: the catalog has no editor to open it from yet.
  final VoidCallback? onOpenDebugCatalog;

  /// Opens the screen that stands for what later slices add.
  final VoidCallback? onOpenComingSoon;

  /// The "Guide" action of the header.
  final VoidCallback? onOpenGuide;

  /// The create action; without it the stub opens.
  final ValueChanged<GalleryItemKind>? onCreate;

  /// The steps before AR run: further taps must not start them again.
  final bool creating;

  @override
  ConsumerState<GalleryScreen> createState() => _GalleryScreenState();
}

class _GalleryScreenState extends ConsumerState<GalleryScreen> {
  final _messenger = GlobalKey<ScaffoldMessengerState>();

  /// Each tab keeps its own place in its list.
  final _scroll = {
    for (final kind in GalleryItemKind.values) kind: ScrollController(),
  };

  /// No other route covers the screen.
  bool _visible = true;

  /// Height of the top part below the safe area: the connection banner sits
  /// under it.
  final _topExtent = ValueNotifier<double>(kToolbarHeight);

  /// Where a screen reader goes after the delete dialog.
  final _deleteKey = GlobalKey();
  final _counterKey = GlobalKey();

  /// The message on screen is about a failed refresh, which a successful read
  /// takes away; the one about a deletion stays for its time.
  bool _refreshMessage = false;

  /// Items are being deleted.
  bool _deleting = false;

  /// Something is being opened: further taps must not open a second screen.
  bool _launching = false;

  /// The guide was asked for. It starts no AR, so nothing shows progress.
  bool _openingGuide = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final visible = ModalRoute.of(context)?.isCurrent ?? true;
    final back = visible && !_visible;
    _visible = visible;
    // The rebuild of this change already shows the button as usual.
    if (back) _launching = _openingGuide = false;
    // Providers must not change while the tree is being built.
    if (back) Future.microtask(_readAgain);
  }

  @override
  void dispose() {
    for (final controller in _scroll.values) {
      controller.dispose();
    }
    _topExtent.dispose();
    super.dispose();
  }

  bool get _scans => ref.read(scansAvailableProvider).value ?? false;

  /// Without scans there is only Designs, whatever was selected.
  GalleryItemKind get _kind =>
      _scans ? ref.read(galleryTabProvider) : GalleryItemKind.design;

  GalleryController _controller(GalleryItemKind kind) =>
      ref.read(galleryControllerProvider(kind).notifier);

  void _readAgain() {
    if (!mounted) return;
    // A profile that could not be read is asked for again.
    if (!_scans) ref.invalidate(scansAvailableProvider);
    _controller(GalleryItemKind.design).reload();
    if (_scans) _controller(GalleryItemKind.scan).reload();
  }

  void _create(GalleryItemKind kind) {
    final create = widget.onCreate;
    if (create == null) return _open();
    if (!_busy) create(kind);
  }

  bool get _busy => _launching || _openingGuide || widget.creating;

  void _open() {
    if (_busy) return;
    setState(() => _launching = true);
    widget.onOpenComingSoon?.call();
  }

  /// The other view starts at the start, in both tabs.
  void _toggleView() {
    for (final scroll in _scroll.values) {
      if (scroll.hasClients) scroll.jumpTo(0);
    }
    ref.read(galleryGridViewProvider.notifier).toggle();
  }

  void _openGuide() {
    if (_busy) return;
    _openingGuide = true;
    widget.onOpenGuide?.call();
  }

  void _select(GalleryItemKind kind) {
    if (kind != _kind) {
      ref.read(galleryTabProvider.notifier).select(kind);
      // The message belongs to a tab: it goes with it.
      _messenger.currentState?.removeCurrentSnackBar();
      _showFailure(kind, ref.read(galleryControllerProvider(kind)).value);
      return;
    }
    // A tap on the selected tab goes back to the start of its list.
    final scroll = _scroll[kind]!;
    if (!scroll.hasClients) return;
    if (MediaQuery.disableAnimationsOf(context)) {
      scroll.jumpTo(0);
    } else {
      scroll.animateTo(
        0,
        duration: const Duration(milliseconds: 250),
        curve: Curves.easeOut,
      );
    }
  }

  /// Picked items that are still there: a re-read may have taken some away.
  int _picked(GalleryState? state, Set<String> selected) => switch (state) {
    GalleryContent(:final items) || GalleryOffline(:final items) =>
      items.where((item) => selected.contains(item.id)).length,
    _ => 0,
  };

  /// Moves a screen reader to [key] once the screen shows it.
  void _readFrom(GlobalKey key) {
    if (!mounted) return;
    WidgetsBinding.instance
      ..addPostFrameCallback((_) {
        key.currentContext?.findRenderObject()?.sendSemanticsEvent(
          const FocusSemanticEvent(),
        );
      })
      ..scheduleFrame();
  }

  /// Asks, deletes and tells what could not be deleted.
  Future<void> _delete(GalleryItemKind kind) async {
    final items = switch (ref.read(galleryControllerProvider(kind)).value) {
      GalleryContent(:final items) || GalleryOffline(:final items) => items,
      _ => const <GalleryItem>[],
    };
    final query = ref.read(gallerySearchProvider);
    final visible = query.isEmpty ? items : searchByName(items, query);
    final selected = ref.read(gallerySelectionProvider) ?? const {};
    final picked = {
      for (final item in visible)
        if (selected.contains(item.id)) item.id,
    };
    // Fixed now: what the dialog says is what is deleted.
    final ids = idsToDelete(visible: visible, selected: picked);
    if (ids.isEmpty) return;
    final answer = await confirmDeletion(
      context,
      kind: kind,
      scope: picked.isNotEmpty
          ? DeleteScope.selected
          : query.isNotEmpty
          ? DeleteScope.found
          : DeleteScope.all,
      count: ids.length,
      formats: ref.read(deviceFormattingProvider),
    );
    if (!mounted) return;
    if (!answer.confirmed) {
      // Only then is the screen back for a screen reader.
      await answer.closed;
      _readFrom(_deleteKey);
      return;
    }
    ref.read(gallerySelectionProvider.notifier).stop();
    setState(() => _deleting = true);
    var failed = const <String>{};
    try {
      failed = await _controller(kind).delete(ids);
    } finally {
      if (mounted) setState(() => _deleting = false);
    }
    unawaited(answer.closed.then((_) => _readFrom(_counterKey)));
    final messenger = _messenger.currentState;
    if (failed.isEmpty || !mounted || messenger == null) return;
    final l10n = AppLocalizations.of(context);
    final number = ref
        .read(deviceFormattingProvider)
        .formatNumber(failed.length);
    messenger.removeCurrentSnackBar();
    _refreshMessage = false;
    messenger.showSnackBar(
      gallerySnackBar(
        context,
        message: kind == GalleryItemKind.scan
            ? l10n.galleryDeleteFailedScans(failed.length, number)
            : l10n.galleryDeleteFailedDesigns(failed.length, number),
      ),
    );
  }

  void _showFailure(GalleryItemKind kind, GalleryState? state) {
    final messenger = _messenger.currentState;
    if (messenger == null) return;
    if (state
        case GalleryContent(refreshFailed: true) ||
            GalleryEmpty(refreshFailed: true)) {
      final l10n = AppLocalizations.of(context);
      final controller = _controller(kind);
      messenger.removeCurrentSnackBar();
      _refreshMessage = true;
      messenger
          .showSnackBar(
            gallerySnackBar(
              context,
              message: kind == GalleryItemKind.scan
                  ? l10n.galleryRefreshFailedScans
                  : l10n.galleryRefreshFailedDesigns,
              actionLabel: l10n.galleryRetry,
              onAction: controller.reload,
            ),
          )
          .closed
          .then((reason) {
            if (mounted &&
                (reason == SnackBarClosedReason.swipe ||
                    reason == SnackBarClosedReason.dismiss)) {
              controller.dismissRefreshFailure();
            }
          });
    }
  }

  void _onState(GalleryItemKind kind, AsyncValue<GalleryState> next) {
    if (kind != _kind) return;
    // Nothing left to select.
    if (next.value is GalleryEmpty) {
      ref.read(gallerySelectionProvider.notifier).stop();
    }
    switch (next.value) {
      // The message stays while a read runs.
      case GalleryContent(refreshing: true) || GalleryEmpty(refreshing: true):
        break;
      case GalleryContent(refreshFailed: true) ||
          GalleryEmpty(refreshFailed: true):
        _showFailure(kind, next.value);
      default:
        // A read that succeeded, or nothing to keep on screen.
        if (!next.isLoading && _refreshMessage) {
          _messenger.currentState?.hideCurrentSnackBar();
        }
    }
  }

  @override
  Widget build(BuildContext context) {
    final scans = ref.watch(scansAvailableProvider).value ?? false;
    final tab = ref.watch(galleryTabProvider);
    final checkingAr = ref.watch(arSupportCheckProvider).isLoading;
    final kind = scans ? tab : GalleryItemKind.design;
    // Both tabs stay read, so switching shows no loading again.
    for (final each in [
      GalleryItemKind.design,
      if (scans) GalleryItemKind.scan,
    ]) {
      ref
        ..listen(
          galleryControllerProvider(each),
          (_, next) => _onState(each, next),
        )
        ..watch(galleryControllerProvider(each));
    }
    ref.listen(appLifecycleProvider, (_, next) {
      if (next == AppLifecycleState.resumed && _visible) _readAgain();
    });
    final state = ref.watch(galleryControllerProvider(kind));
    final selected = ref.watch(gallerySelectionProvider);
    // A retry after the error shows loading again; the value of the error is
    // kept by the provider meanwhile.
    final value = state.isLoading && state.value is GalleryError
        ? null
        : state.value;
    return ValueListenableBuilder(
      valueListenable: _topExtent,
      builder: (context, extent, child) =>
          BannerInsetScope(extent: extent, child: child!),
      child: PopScope(
        canPop: !_deleting,
        child: Stack(
          children: [
            GalleryMessenger(
              messengerKey: _messenger,
              child: GalleryView(
                busy: _deleting,
                counterKey: _counterKey,
                state:
                    value ??
                    (state.isLoading
                        ? const GalleryState.loading()
                        // The controller maps every Exception to a state; only an
                        // Error reaches here.
                        : const GalleryState.error()),
                kind: kind,
                onRetry: _controller(kind).reload,
                onGuide: _launching ? null : _openGuide,
                onDebugCatalog: widget.onOpenDebugCatalog,
                onTopExtent: (extent) => _topExtent.value = extent,
                checkingAr: checkingAr,
                grid: ref.watch(galleryGridViewProvider),
                onToggleView: _toggleView,
                query: ref.watch(gallerySearchProvider),
                onQueryChanged: ref.read(gallerySearchProvider.notifier).change,
                now: ref.watch(wallClockProvider)(),
                formats: ref.watch(deviceFormattingProvider),
                scrollController: _scroll[kind],
                onOpen: _launching ? null : (_) => _open(),
                selected: selected,
                onSelectItems: ref
                    .read(gallerySelectionProvider.notifier)
                    .start,
                onDone: ref.read(gallerySelectionProvider.notifier).stop,
                onToggleItem: (item) =>
                    ref.read(gallerySelectionProvider.notifier).toggle(item.id),
                bottomBar: selected != null
                    ? GallerySelectionBar(
                        count: _picked(value, selected),
                        formats: ref.watch(deviceFormattingProvider),
                        onDelete: () => _delete(kind),
                        deleteKey: _deleteKey,
                      )
                    : GalleryBottomBar(
                        selected: scans ? kind : null,
                        onSelect: _select,
                        action: GalleryFab(
                          scans: scans,
                          launching: _launching,
                          checking: checkingAr || widget.creating,
                          onAddDesign: () => _create(GalleryItemKind.design),
                          onAddScan: () => _create(GalleryItemKind.scan),
                        ),
                      ),
              ),
            ),
            if (_deleting) const GalleryDeleteProgress(),
          ],
        ),
      ),
    );
  }
}
