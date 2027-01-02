import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/semantics.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/core/ui/entry_guard.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_controls.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

const _circle = 56.0;
const _margin = AppSpacing.lg;
const _padding = AppSpacing.sm;

/// The places of the panel, from left to right.
enum PanelSlot { cancel, second, center, fourth, save }

/// One row unless the font is large, the screen narrow or a word does not fit.
bool editorPanelFitsOneRow(BuildContext context, double width) {
  if (arLargeFont(context) || width < 360) return false;
  final l10n = AppLocalizations.of(context);
  final slot = (width - 2 * _margin - 2 * _padding) / PanelSlot.values.length;
  for (final text in [l10n.arCancel, l10n.editorSave]) {
    final painter = TextPainter(
      text: TextSpan(text: text, style: Theme.of(context).textTheme.titleSmall),
      textDirection: Directionality.of(context),
      textScaler: MediaQuery.textScalerOf(context),
      maxLines: 1,
    )..layout();
    final fits = painter.width <= slot;
    painter.dispose();
    if (!fits) return false;
  }
  return true;
}

/// Where [slot] is across a panel of [width]; for the arrows of the tips.
double editorPanelSlotX(PanelSlot slot, double width, {required bool oneRow}) {
  const inner = _margin + _padding;
  if (oneRow) {
    final each = (width - 2 * inner) / PanelSlot.values.length;
    return inner + each * (slot.index + 0.5);
  }
  return switch (slot) {
    PanelSlot.cancel => width / 4,
    PanelSlot.save => width * 3 / 4,
    _ => inner + (width - 2 * inner) / 3 * (slot.index - 1 + 0.5),
  };
}

/// The action panel of the editor (`ar-editor.md`, 2). What is not built yet
/// (save, photo, video, replace) stands in its place as unavailable.
///
/// Only the buttons take touches: everything else reaches the camera.
class EditorPanel extends StatelessWidget {
  const EditorPanel({
    required this.mode,
    required this.onCancel,
    required this.onAdd,
    required this.onRemove,
    required this.onConfirm,
    required this.onDelete,
    required this.onDone,
    super.key,
  });

  final EditorMode mode;
  final VoidCallback onCancel;
  final VoidCallback onAdd;
  final VoidCallback onRemove;

  /// Also while the confirmation is not available.
  final VoidCallback onConfirm;
  final VoidCallback onDelete;
  final VoidCallback onDone;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final mode = this.mode;
    final idle = mode is EditorIdle || mode is EditorLoading;
    final cancel = _TextSlot(
      l10n.arCancel,
      order: 3,
      onTap: idle ? onCancel : null,
    );
    // "Save" is not built yet (slice 11).
    final save = _TextSlot(l10n.editorSave, order: 7, accent: true);
    final circles = switch (mode) {
      EditorIdle() || EditorLoading() => [
        _IconSlot(Icons.photo_camera, l10n.editorTakePhoto, order: 4),
        _IconSlot(
          Icons.add,
          l10n.editorAddItem,
          order: 5,
          filled: true,
          onTap: mode is EditorIdle ? onAdd : null,
        ),
        _IconSlot(Icons.videocam, l10n.editorRecordVideo, order: 6),
      ],
      EditorPending(:final canConfirm) => [
        _IconSlot(
          Icons.delete,
          l10n.editorRemoveItem,
          order: 4,
          onTap: onRemove,
        ),
        _IconSlot(
          Icons.check,
          l10n.editorPlaceItem,
          order: 5,
          filled: true,
          enabled: canConfirm,
          onTap: onConfirm,
        ),
        // Replacing is slice 7b.
        _IconSlot(Icons.swap_vert, l10n.editorReplaceItem, order: 6),
      ],
      EditorSelected() => [
        _IconSlot(
          Icons.delete,
          l10n.editorDeleteItem,
          order: 4,
          onTap: onDelete,
        ),
        _IconSlot(
          Icons.check,
          l10n.editorDone,
          order: 5,
          filled: true,
          onTap: onDone,
        ),
        _IconSlot(Icons.swap_vert, l10n.editorReplaceItem, order: 6),
      ],
    };
    final still = MediaQuery.disableAnimationsOf(context);
    return LayoutBuilder(
      builder: (context, constraints) {
        final oneRow = editorPanelFitsOneRow(context, constraints.maxWidth);
        return Padding(
          padding: const EdgeInsets.fromLTRB(
            _margin,
            0,
            _margin,
            AppSpacing.sm,
          ),
          child: AnimatedSwitcher(
            duration: still ? Duration.zero : const Duration(milliseconds: 150),
            // The second tap of a double tap must not press the next state.
            child: EntryGuard(
              key: ValueKey(idle ? EditorIdle : mode.runtimeType),
              child: oneRow
                  ? _Pill(
                      children: [
                        for (final slot in [cancel, ...circles, save])
                          Expanded(child: Center(child: slot)),
                      ],
                    )
                  : Column(
                      mainAxisSize: MainAxisSize.min,
                      spacing: AppSpacing.sm,
                      children: [
                        _Pill(
                          children: [
                            for (final slot in circles)
                              Expanded(child: Center(child: slot)),
                          ],
                        ),
                        Row(
                          spacing: AppSpacing.sm,
                          children: [
                            // Read after the circles.
                            Expanded(child: cancel.alone(order: 7)),
                            Expanded(child: save.alone(order: 8)),
                          ],
                        ),
                      ],
                    ),
            ),
          ),
        );
      },
    );
  }
}

class _Pill extends StatelessWidget {
  const _Pill({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) => Stack(
    children: [
      Positioned.fill(
        child: IgnorePointer(
          child: DecoratedBox(
            decoration: BoxDecoration(
              color: arOverlay(context),
              borderRadius: BorderRadius.circular(AppRadius.full),
            ),
          ),
        ),
      ),
      ConstrainedBox(
        constraints: const BoxConstraints(minHeight: 68),
        child: Padding(
          padding: const EdgeInsets.symmetric(
            horizontal: _padding,
            vertical: 6,
          ),
          child: Row(children: children),
        ),
      ),
    ],
  );
}

class _IconSlot extends StatelessWidget {
  const _IconSlot(
    this.icon,
    this.label, {
    required this.order,
    this.onTap,
    this.filled = false,
    this._enabled,
  });

  final IconData icon;
  final String label;
  final double order;
  final VoidCallback? onTap;
  final bool filled;

  /// Looks and reads as unavailable, but still takes a tap.
  final bool? _enabled;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final extra = context.extraColors;
    final enabled = _enabled ?? onTap != null;
    final color = !enabled
        ? extra.textTertiary
        : filled
        ? scheme.onPrimary
        : scheme.onSurface;
    return Semantics(
      container: true,
      sortKey: OrdinalSortKey(order),
      button: true,
      enabled: enabled,
      label: label,
      onTap: enabled ? onTap : null,
      excludeSemantics: true,
      child: Material(
        color: !filled
            ? extra.glass
            : enabled
            ? scheme.primary
            : Colors.transparent,
        shape: const CircleBorder(),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: onTap,
          overlayColor: _pressed(scheme.onSurface),
          child: SizedBox.square(
            dimension: _circle,
            child: Icon(icon, size: 24, color: color),
          ),
        ),
      ),
    );
  }
}

/// "Cancel" and "Save".
class _TextSlot extends StatelessWidget {
  const _TextSlot(
    this.label, {
    required this.order,
    this.onTap,
    this.accent = false,
    this.pill = false,
  });

  final String label;
  final double order;
  final VoidCallback? onTap;
  final bool accent;

  /// On its own overlay, in the second row.
  final bool pill;

  _TextSlot alone({required double order}) =>
      _TextSlot(label, order: order, onTap: onTap, accent: accent, pill: true);

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final extra = context.extraColors;
    final color = onTap == null
        ? extra.textTertiary
        : accent
        ? extra.textAction
        : theme.colorScheme.onSurface;
    return Semantics(
      container: true,
      sortKey: OrdinalSortKey(order),
      button: true,
      enabled: onTap != null,
      label: label,
      onTap: onTap,
      excludeSemantics: true,
      child: Material(
        color: pill ? arOverlay(context) : Colors.transparent,
        shape: const StadiumBorder(),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: onTap,
          overlayColor: _pressed(theme.colorScheme.onSurface),
          child: ConstrainedBox(
            constraints: BoxConstraints(
              minWidth: _circle,
              minHeight: pill ? kMinTouchTarget : _circle,
            ),
            child: Center(
              heightFactor: 1,
              widthFactor: pill ? null : 1,
              child: FittedBox(
                fit: BoxFit.scaleDown,
                child: Text(
                  label,
                  style: theme.textTheme.titleSmall?.copyWith(color: color),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

WidgetStateProperty<Color?> _pressed(Color color) =>
    WidgetStatePropertyAll(color.withValues(alpha: 0.12));
