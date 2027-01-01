import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_controller.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_dialogs.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_view.dart';
import 'package:room_planner_ar/features/ar_session/domain/ar_screen_state.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_flow.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';

/// The editor of the AR screen: its way to the catalog and back, leaving it and
/// the system "back".
class EditorHost extends ConsumerStatefulWidget {
  const EditorHost({required this.screen, required this.onExit, super.key});

  final ArScreenState screen;
  final VoidCallback onExit;

  @override
  ConsumerState<EditorHost> createState() => _EditorHostState();
}

class _EditorHostState extends ConsumerState<EditorHost> {
  bool _inCatalog = false;
  bool _asking = false;

  ArEditorController get _controller =>
      ref.read(arEditorControllerProvider.notifier);

  Future<void> _add() async {
    if (_inCatalog) return;
    // Kept: the editor may be gone for a moment when the catalog closes.
    final controller = _controller;
    setState(() => _inCatalog = true);
    final ready = await openCatalog(context);
    if (ready != null) unawaited(controller.add(ready));
    if (mounted) setState(() => _inCatalog = false);
  }

  /// "Leave the editor": with placed models only after "Discard".
  Future<void> _leave() async {
    if (_asking) return;
    if (ref.read(arEditorControllerProvider).scene.placed.isEmpty) {
      return widget.onExit();
    }
    setState(() => _asking = true);
    final discard = await confirmDiscardChanges(context);
    if (!mounted) return;
    setState(() => _asking = false);
    if (discard) widget.onExit();
  }

  /// The system "back" of Android; on iOS there is none here.
  void _back() {
    final editor = ref.read(arEditorControllerProvider);
    if (EditorView.limited(widget.screen, editor)) {
      unawaited(_leave());
      return;
    }
    switch (editor.scene.mode) {
      case EditorPending():
        unawaited(_controller.remove());
      case EditorSelected():
        unawaited(_controller.done());
      case EditorIdle() || EditorLoading():
        unawaited(_leave());
    }
  }

  @override
  Widget build(BuildContext context) {
    final editor = ref.watch(arEditorControllerProvider);
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (didPop || Theme.of(context).platform == TargetPlatform.iOS) return;
        _back();
      },
      child: EditorView(
        screen: widget.screen,
        editor: editor,
        bannerBottom: ref.watch(bannerBottomProvider),
        onCancel: () => unawaited(_leave()),
        onAdd: () => unawaited(_add()),
        onRemove: () => unawaited(_controller.remove()),
        onConfirm: () => unawaited(_controller.confirm()),
        onDelete: () => unawaited(_controller.delete()),
        onDone: () => unawaited(_controller.done()),
      ),
    );
  }
}
