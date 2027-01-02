import 'dart:math';

import 'package:flutter/semantics.dart';

import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_panel.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_announce.dart';
import 'package:room_planner_ar/features/onboarding/domain/editor_tip.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

const _arrow = Size(16, 8);

/// A tip above the panel with an arrow to its button (`ar-editor.md`, 6). It
/// dims nothing, and only the bubble itself takes touches.
class EditorTipBubble extends StatefulWidget {
  const EditorTipBubble({required this.tip, required this.onAction, super.key});

  final EditorTip tip;

  /// "Next" or "Start".
  final VoidCallback onAction;

  @override
  State<EditorTipBubble> createState() => _EditorTipBubbleState();
}

class _EditorTipBubbleState extends State<EditorTipBubble> {
  EditorTip? _said;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final extra = context.extraColors;
    final tip = widget.tip;
    final (text, slots) = switch ((tip.set, tip.step)) {
      (EditorTipSet.basics, 0) => (l10n.editorTipAdd, [PanelSlot.center]),
      (EditorTipSet.basics, 1) => (l10n.editorTipSave, [PanelSlot.save]),
      (EditorTipSet.basics, _) => (
        l10n.editorTipCapture,
        [PanelSlot.second, PanelSlot.fourth],
      ),
      (EditorTipSet.editing, 0) => (l10n.editorTipRemove, [PanelSlot.second]),
      (EditorTipSet.editing, 1) => (l10n.editorTipConfirm, [PanelSlot.center]),
      (EditorTipSet.editing, _) => (l10n.editorTipReplace, [PanelSlot.fourth]),
    };
    if (_said != tip) {
      _said = tip;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) arAnnounce(this.context, text);
      });
    }
    return LayoutBuilder(
      builder: (context, constraints) {
        final screen = constraints.maxWidth;
        final width = min(screen - 2 * AppSpacing.xxl, 320.0);
        final oneRow = editorPanelFitsOneRow(context, screen);
        final edge = (screen - width) / 2 + AppRadius.md + _arrow.width / 2;
        return Semantics(
          container: true,
          explicitChildNodes: true,
          sortKey: const OrdinalSortKey(2),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Flexible(
                child: Container(
                  width: width,
                  padding: const EdgeInsets.all(AppSpacing.lg),
                  decoration: BoxDecoration(
                    color: extra.surfaceElevated,
                    borderRadius: BorderRadius.circular(AppRadius.md),
                    boxShadow: AppElevation.floating,
                  ),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    spacing: AppSpacing.sm,
                    children: [
                      Flexible(
                        child: SingleChildScrollView(
                          child: Text(
                            text,
                            textAlign: TextAlign.center,
                            style: theme.textTheme.bodyMedium,
                          ),
                        ),
                      ),
                      SizedBox(
                        width: double.infinity,
                        child: TextButton(
                          onPressed: widget.onAction,
                          style: TextButton.styleFrom(
                            minimumSize: const Size.fromHeight(kMinTouchTarget),
                            backgroundColor: theme.colorScheme.surfaceContainer,
                            foregroundColor: extra.textAction,
                            textStyle: theme.textTheme.titleSmall,
                          ),
                          child: Text(
                            tip.step < kEditorTipSteps - 1
                                ? l10n.editorTipNext
                                : l10n.editorTipStart,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
              IgnorePointer(
                child: CustomPaint(
                  size: Size(screen, _arrow.height),
                  painter: _Arrows([
                    for (final slot in slots)
                      editorPanelSlotX(
                        slot,
                        screen,
                        oneRow: oneRow,
                      ).clamp(edge, screen - edge),
                  ], extra.surfaceElevated),
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}

class _Arrows extends CustomPainter {
  _Arrows(this.xs, this.color);

  final List<double> xs;
  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    for (final x in xs) {
      canvas.drawPath(
        Path()
          ..moveTo(x - _arrow.width / 2, 0)
          ..lineTo(x + _arrow.width / 2, 0)
          ..lineTo(x, _arrow.height)
          ..close(),
        Paint()..color = color,
      );
    }
  }

  @override
  bool shouldRepaint(_Arrows old) =>
      old.color != color || old.xs.join() != xs.join();
}
