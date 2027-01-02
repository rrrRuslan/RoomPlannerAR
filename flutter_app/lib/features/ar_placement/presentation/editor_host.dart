import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/ar_placement/domain/editor_state.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_controller.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_dialogs.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_view.dart';
import 'package:room_planner_ar/features/ar_session/domain/ar_screen_state.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_flow.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/onboarding/data/editor_tip_marks.dart';
import 'package:room_planner_ar/features/onboarding/domain/editor_tip.dart';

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

  /// "Discard Changes", while it is open.
  Route<bool>? _dialog;

  /// The state of the panel the tips are shown for; null hides them.
  Type? _tipPanel;
  int _tipStep = 0;
  bool _tipDismissed = false;

  ArEditorController get _controller =>
      ref.read(arEditorControllerProvider.notifier);

  @override
  void initState() {
    super.initState();
    _syncTip(ref.read(arEditorControllerProvider));
    ref.listenManual(
      arEditorControllerProvider,
      (_, editor) => _syncTip(editor),
    );
  }

  @override
  void didUpdateWidget(EditorHost oldWidget) {
    super.didUpdateWidget(oldWidget);
    _syncTip(ref.read(arEditorControllerProvider));
  }

  @override
  void dispose() {
    // The session failed under the question: there is nothing left to discard.
    final dialog = _dialog;
    if (dialog != null && dialog.isActive) {
      // Not while the tree is being torn down.
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (dialog.isActive) dialog.navigator?.removeRoute(dialog);
      });
    }
    super.dispose();
  }

  /// The panel the tips belong to now, or null to show none.
  Type? _panelOf(EditorState editor) {
    final mode = editor.scene.mode;
    final hidden =
        _inCatalog ||
        _asking ||
        widget.screen.readyNotice ||
        EditorView.limited(widget.screen, editor) ||
        mode is EditorLoading;
    return hidden ? null : mode.runtimeType;
  }

  /// A set that was not finished starts again with every new state. Called on
  /// every change of what [_panelOf] reads.
  void _syncTip(EditorState editor) {
    final panel = _panelOf(editor);
    if (panel == _tipPanel) return;
    _tipPanel = panel;
    _tipStep = 0;
    _tipDismissed = false;
  }

  EditorTip? _tip(EditorState editor) {
    final completed = ref.watch(completedEditorTipsProvider).value;
    if (_tipPanel == null || completed == null || _tipDismissed) return null;
    final set = editor.scene.mode is EditorIdle
        ? EditorTipSet.basics
        : EditorTipSet.editing;
    return completed.contains(set) ? null : (set: set, step: _tipStep);
  }

  void _nextTip(EditorTipSet set) {
    if (_tipStep < kEditorTipSteps - 1) {
      setState(() => _tipStep++);
    } else {
      ref.read(completedEditorTipsProvider.notifier).complete(set);
    }
  }

  /// A tap on a button of the panel hides the tip.
  void _onPanel(VoidCallback action) {
    setState(() => _tipDismissed = true);
    action();
  }

  Future<void> _add() async {
    if (_inCatalog) return;
    // Kept: the editor may be gone for a moment when the catalog closes.
    final controller = _controller;
    _setCovered(() => _inCatalog = true);
    final ready = await openCatalog(context);
    if (ready != null) unawaited(controller.add(ready));
    if (mounted) _setCovered(() => _inCatalog = false);
  }

  /// Something lies over the editor, or no longer does.
  void _setCovered(VoidCallback change) => setState(() {
    change();
    _syncTip(ref.read(arEditorControllerProvider));
  });

  /// "Leave the editor": with placed models only after "Discard".
  Future<void> _leave() async {
    if (_asking) return;
    if (ref.read(arEditorControllerProvider).scene.placed.isEmpty) {
      return widget.onExit();
    }
    _setCovered(() => _asking = true);
    final dialog = discardChangesRoute(context);
    _dialog = dialog;
    final discard = await Navigator.of(
      context,
      rootNavigator: true,
    ).push(dialog);
    if (!mounted) return;
    _dialog = null;
    _setCovered(() => _asking = false);
    if (discard ?? false) widget.onExit();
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
    final tip = _tip(editor);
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
        tip: tip,
        onTipAction: tip == null ? null : () => _nextTip(tip.set),
        onCancel: () => _onPanel(() => unawaited(_leave())),
        onAdd: () => _onPanel(() => unawaited(_add())),
        onRemove: () => _onPanel(() => unawaited(_controller.remove())),
        onConfirm: () => _onPanel(() => unawaited(_controller.confirm())),
        onDelete: () => _onPanel(() => unawaited(_controller.delete())),
        onDone: () => _onPanel(() => unawaited(_controller.done())),
      ),
    );
  }
}
