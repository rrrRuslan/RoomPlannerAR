import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/ar_entry/domain/ar_entry_state.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_entry_controller.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_entry_overlay.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

/// The main screen with the steps before AR over it: [builder] gets whether
/// the create action shows progress and the create action itself.
class ArEntryHost extends ConsumerStatefulWidget {
  const ArEntryHost({required this.onOpenAr, required this.builder, super.key});

  /// Called once, when every step is done; completes when the AR screen is
  /// left.
  final Future<void> Function(GalleryItemKind kind) onOpenAr;
  final Widget Function(
    BuildContext context,
    bool creating,
    ValueChanged<GalleryItemKind> create,
  )
  builder;

  @override
  ConsumerState<ArEntryHost> createState() => _ArEntryHostState();
}

class _ArEntryHostState extends ConsumerState<ArEntryHost> {
  /// The route of what covers the main screen, while something does.
  Route<void>? _cover;

  @override
  void initState() {
    super.initState();
    // A screen built anew finds the steps where they are.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final state = ref.read(arEntryProvider);
      // An AR screen that is open already stays the only one.
      if (state is! ArEntryOpening) _follow(state);
    });
  }

  @override
  void dispose() {
    final cover = _cover;
    if (cover != null && cover.isActive) {
      // Not while the tree is being torn down.
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (cover.isActive) cover.navigator?.removeRoute(cover);
      });
    }
    super.dispose();
  }

  void _follow(ArEntryState state) {
    if (state.covers && _cover == null) {
      final reduced = MediaQuery.disableAnimationsOf(context);
      final cover = PageRouteBuilder<void>(
        opaque: false,
        transitionDuration: Duration(milliseconds: reduced ? 100 : 150),
        pageBuilder: (context, _, _) => const _Cover(),
        transitionsBuilder: (context, animation, _, child) =>
            FadeTransition(opacity: animation, child: child),
      );
      _cover = cover;
      unawaited(Navigator.of(context).push(cover));
    } else if (!state.covers && _cover != null) {
      final cover = _cover!;
      _cover = null;
      if (cover.isActive) cover.navigator?.removeRoute(cover);
    }
    if (state case ArEntryOpening(:final kind)) unawaited(_openAr(kind));
  }

  Future<void> _openAr(GalleryItemKind kind) async {
    final entry = ref.read(arEntryProvider.notifier);
    try {
      await widget.onOpenAr(kind);
    } finally {
      entry.finished();
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(arEntryProvider, (_, next) => _follow(next));
    final creating = ref.watch(
      arEntryProvider.select((state) => state.creating),
    );
    return widget.builder(
      context,
      creating,
      (kind) => unawaited(ref.read(arEntryProvider.notifier).start(kind)),
    );
  }
}

class _Cover extends ConsumerWidget {
  const _Cover();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final entry = ref.read(arEntryProvider.notifier);
    return ArEntryOverlay(
      state: ref.watch(arEntryProvider),
      onCancel: entry.cancel,
      onRetry: entry.retry,
      onContinue: entry.requestCamera,
      onOpenSettings: entry.openSettings,
      onGotIt: entry.acknowledge,
    );
  }
}
