import 'dart:async';
import 'dart:math';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/ar_placement/domain/editor_state.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_cards.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_panel.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_tip_bubble.dart';
import 'package:room_planner_ar/features/ar_session/domain/ar_screen_state.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_announce.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_controls.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_hint_card.dart';
import 'package:room_planner_ar/features/onboarding/domain/editor_tip.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

const kSurfaceAnnouncementGap = Duration(seconds: 2);

/// Everything of the editor over the camera (`ar-editor.md`). Pure rendering;
/// it also tells a screen reader what changed in the scene.
class EditorView extends StatefulWidget {
  const EditorView({
    required this.screen,
    required this.editor,
    required this.onCancel,
    required this.onAdd,
    required this.onRemove,
    required this.onConfirm,
    required this.onDelete,
    required this.onDone,
    this.bannerBottom = 0,
    this.tip,
    this.onTipAction,
    super.key,
  });

  final ArScreenState screen;
  final EditorState editor;
  final VoidCallback onCancel;
  final VoidCallback onAdd;
  final VoidCallback onRemove;
  final VoidCallback onConfirm;
  final VoidCallback onDelete;
  final VoidCallback onDone;

  /// The onboarding tip above the panel, and its "Next" or "Start".
  final EditorTip? tip;
  final VoidCallback? onTipAction;

  /// Bottom edge of the connection banner from the top of the screen.
  final double bannerBottom;

  /// Limited tracking: the models and the controls but "Cancel" are hidden.
  static bool limited(ArScreenState screen, EditorState editor) =>
      screen.hint != null || editor.restoreHint;

  @override
  State<EditorView> createState() => _EditorViewState();
}

class _EditorViewState extends State<EditorView> {
  Timer? _quiet;
  bool _surfaceSaid = false;

  @override
  void didUpdateWidget(EditorView oldWidget) {
    super.didUpdateWidget(oldWidget);
    _followScene(oldWidget.editor.scene, widget.editor.scene);
  }

  @override
  void dispose() {
    _quiet?.cancel();
    super.dispose();
  }

  String _name(String modelId) => widget.editor.names[modelId] ?? '';

  void _followScene(ArEditorState before, ArEditorState after) {
    final from = before.mode;
    final to = after.mode;
    if (from == to && before.placed.length == after.placed.length) return;
    final l10n = AppLocalizations.of(context);
    if (to is EditorPending) {
      if (from is! EditorPending) {
        // The message about placing says the name of the model.
        _surfaceSaid = to.surfaceFits;
      } else if (from.surfaceFits != to.surfaceFits) {
        _saySurface();
      }
      return;
    }
    _quiet?.cancel();
    _quiet = null;
    String? nameOf(List<PlacedModel> models, String itemId) {
      for (final model in models) {
        if (model.itemId == itemId) return _name(model.modelId);
      }
      return null;
    }

    if (to is EditorSelected) {
      if (from == to) return;
      unawaited(HapticFeedback.selectionClick());
      final name = nameOf(after.placed, to.itemId);
      if (name != null) arAnnounce(context, l10n.editorA11ySelected(name));
      return;
    }
    if (from is EditorPending) {
      arAnnounce(
        context,
        after.placed.length > before.placed.length
            ? l10n.editorA11yPlaced(_name(from.modelId))
            : l10n.editorA11yRemoved(_name(from.modelId)),
      );
    } else if (from is EditorSelected) {
      final deleted = after.placed.length < before.placed.length;
      final name = nameOf(before.placed, from.itemId);
      arAnnounce(
        context,
        deleted && name != null
            ? l10n.editorA11yRemoved(name)
            : l10n.editorA11yCleared,
      );
    }
  }

  /// A change of the reticle, but not more often than every two seconds; then
  /// the latest one counts.
  void _saySurface() {
    if (_quiet != null) return;
    final mode = widget.editor.scene.mode;
    if (mode is! EditorPending || mode.surfaceFits == _surfaceSaid) return;
    if (EditorView.limited(widget.screen, widget.editor)) return;
    _surfaceSaid = mode.surfaceFits;
    final l10n = AppLocalizations.of(context);
    arAnnounce(
      context,
      mode.surfaceFits
          ? l10n.editorA11ySurfaceFits
          : l10n.editorA11ySurfaceDoesNotFit(_surfaceHint(l10n, mode.surface)),
    );
    _quiet = Timer(kSurfaceAnnouncementGap, () {
      _quiet = null;
      if (mounted) _saySurface();
    });
  }

  static String _surfaceHint(AppLocalizations l10n, ModelSurface surface) =>
      switch (surface) {
        ModelSurface.floor => l10n.editorHintFloor,
        ModelSurface.wall => l10n.editorHintWall,
        ModelSurface.ceiling => l10n.editorHintCeiling,
      };

  Widget? _message(AppLocalizations l10n) {
    final editor = widget.editor;
    final mode = editor.scene.mode;
    final notice = editor.notice;
    if (notice != null) {
      return EditorMessage(
        key: ValueKey(notice),
        text: switch (notice) {
          SurfaceHintNotice(:final surface) => _surfaceHint(l10n, surface),
          AddFailedNotice() => l10n.editorAddFailed,
        },
      );
    }
    if (editor.addingShown) {
      return EditorMessage(
        key: const ValueKey('adding'),
        text: l10n.editorAdding,
        busy: true,
      );
    }
    if (mode is EditorPending) {
      return EditorMessage(
        key: const ValueKey('place'),
        text: l10n.editorPlaceHint,
        spoken: l10n.editorA11yPending(
          _name(mode.modelId),
          l10n.editorPlaceHint,
        ),
      );
    }
    return null;
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final screen = widget.screen;
    final editor = widget.editor;
    final limited = EditorView.limited(screen, editor);
    final card = arCardOf(screen);
    final top = MediaQuery.paddingOf(context).top;
    final message = _message(l10n);
    final still = MediaQuery.disableAnimationsOf(context);
    return SafeArea(
      child: Column(
        children: [
          Expanded(
            child: Stack(
              fit: StackFit.expand,
              children: [
                AnimatedSwitcher(
                  duration: Duration(milliseconds: still ? 100 : 200),
                  child: limited
                      ? Padding(
                          padding: const EdgeInsets.symmetric(
                            vertical: AppSpacing.lg,
                          ),
                          child: Center(
                            child: editor.restoreHint
                                ? RestorePositionCard(snapshot: editor.snapshot)
                                : card == null
                                ? null
                                : ArHintCard(
                                    card: card,
                                    quiet: screen.quietHint,
                                  ),
                          ),
                        )
                      : card == ArCard.sceneReady
                      ? const Center(child: ArHintCard(card: ArCard.sceneReady))
                      : const SizedBox.shrink(),
                ),
                if (!limited)
                  Padding(
                    padding: EdgeInsets.only(
                      top: max(
                        AppSpacing.sm,
                        widget.bannerBottom - top + AppSpacing.sm,
                      ),
                      bottom: AppSpacing.sm,
                    ),
                    // Both fit between the top and the panel, and scroll.
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        if (message != null)
                          Flexible(child: message)
                        else
                          const SizedBox.shrink(),
                        if (widget.tip case final tip?)
                          Flexible(
                            child: EditorTipBubble(
                              tip: tip,
                              onAction: widget.onTipAction!,
                            ),
                          ),
                      ],
                    ),
                  ),
              ],
            ),
          ),
          if (limited)
            ArControls(left: (label: l10n.arCancel, onTap: widget.onCancel))
          else
            EditorPanel(
              mode: editor.scene.mode,
              onCancel: widget.onCancel,
              onAdd: widget.onAdd,
              onRemove: widget.onRemove,
              onConfirm: widget.onConfirm,
              onDelete: widget.onDelete,
              onDone: widget.onDone,
            ),
        ],
      ),
    );
  }
}
