import 'dart:async';
import 'dart:math';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/formats/length_label.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_cards.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_announce.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_controls.dart';
import 'package:room_planner_ar/features/room_scan/domain/guided_form.dart';
import 'package:room_planner_ar/features/room_scan/presentation/guided_actions.dart';
import 'package:room_planner_ar/features/room_scan/presentation/guided_panel.dart';
import 'package:room_planner_ar/features/room_scan/presentation/scan_parts.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Everything over the camera while a room is scanned by its corners
/// (`room-scan.md`, 4). The reticle, the corners and the walls are native.
class GuidedLayer extends StatefulWidget {
  const GuidedLayer({
    required this.capture,
    required this.hint,
    required this.form,
    required this.formats,
    required this.actions,
    required this.onClose,
    required this.onFinish,
    super.key,
  });

  final GuidedCapture capture;
  final RoomScanHint? hint;
  final GuidedForm form;
  final DeviceFormats formats;
  final GuidedActions actions;

  /// The close button, which works as "Back".
  final VoidCallback onClose;
  final VoidCallback onFinish;

  @override
  State<GuidedLayer> createState() => _GuidedLayerState();
}

class _GuidedLayerState extends State<GuidedLayer> {
  /// Said to a screen reader: what is otherwise seen in the camera only.
  String _said = '';
  late bool _floorFound = widget.capture.cornerCount > 0;

  static CornerReticle? _reticle(GuidedCapture capture) =>
      switch (capture.step) {
        CornersStep(:final reticle) => reticle,
        _ => null,
      };

  @override
  void didUpdateWidget(GuidedLayer old) {
    super.didUpdateWidget(old);
    final l10n = AppLocalizations.of(context);
    final capture = widget.capture;
    final reticle = _reticle(capture);
    final said = <String>[];
    if (!_floorFound && reticle != null && reticle != CornerReticle.noFloor) {
      _floorFound = true;
      said.add(l10n.scanFloorFound);
    }
    if (capture.cornerCount > old.capture.cornerCount) {
      said.add(l10n.scanCornerMarked('${capture.cornerCount}'));
      if (capture.wallLengths.isNotEmpty) {
        said.add(
          l10n.scanWallLength(
            lengthLabel(
              l10n,
              widget.formats,
              capture.wallLengths.last,
              imperial: widget.form.imperial,
            ),
          ),
        );
      }
    }
    if (reticle == CornerReticle.closesOutline &&
        _reticle(old.capture) != reticle) {
      said.add(l10n.scanReadyToClose);
      unawaited(HapticFeedback.vibrate());
    }
    if (said.isNotEmpty) _said = said.join('. ');
  }

  /// One at a time: what has just happened, then what disturbs the camera,
  /// then what to do.
  String? _message(AppLocalizations l10n) {
    final notice = switch (widget.form.notice) {
      null => null,
      ScanNoticeKind.findFloor => l10n.scanStepFindFloor,
      ScanNoticeKind.aimAtFloor => l10n.scanStepCorner,
      ScanNoticeKind.threeCornersNeeded => l10n.scanThreeCorners,
      ScanNoticeKind.wallsCrossOrShort => l10n.scanWallsCross,
      ScanNoticeKind.notOnWall => l10n.scanNotOnWall,
      ScanNoticeKind.openingTooSmall => l10n.scanOpeningTooSmall,
      ScanNoticeKind.openingsRemoved => l10n.scanOpeningsRemoved,
    };
    final hint = switch (widget.hint) {
      null => null,
      RoomScanHint.lowLight => l10n.arLowLight,
      RoomScanHint.fastMotion => l10n.arSlowDown,
      RoomScanHint.lowTexture => l10n.arLowDetail,
      RoomScanHint.tooClose => l10n.scanTooClose,
      RoomScanHint.tooFar => l10n.scanTooFar,
      RoomScanHint.recoveringTracking => l10n.arMoveSlowly,
    };
    final step = switch (widget.capture.step) {
      CornersStep(:final reticle) => switch (reticle) {
        CornerReticle.noFloor => l10n.scanStepFindFloor,
        CornerReticle.offFloor || CornerReticle.ready => l10n.scanStepCorner,
        CornerReticle.closesOutline => l10n.scanStepClose,
      },
      MarkingOpeningStep(:final type, :final isFirstCornerMarked) =>
        isFirstCornerMarked
            ? l10n.scanStepOpposite
            : switch (type) {
                OpeningType.door => l10n.scanStepDoor,
                OpeningType.window => l10n.scanStepWindow,
                OpeningType.opening => l10n.scanStepOpening,
              },
      OutlineStep() || EditingOpeningStep() => null,
    };
    return notice ?? hint ?? step;
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final capture = widget.capture;
    final step = capture.step;
    final actions = widget.actions;
    final message = _message(l10n);
    final opening = widget.form.opening;
    final panel = step is OutlineStep || step is EditingOpeningStep;
    final marking = step is MarkingOpeningStep || step is EditingOpeningStep;
    return Stack(
      fit: StackFit.expand,
      children: [
        Column(
          children: [
            Expanded(
              child: SafeArea(
                bottom: false,
                child: Column(
                  children: [
                    Align(
                      alignment: Alignment.centerLeft,
                      child: Padding(
                        padding: const EdgeInsets.all(AppSpacing.sm),
                        child: _CloseButton(
                          label: marking
                              ? l10n.scanCancelOpening
                              : l10n.scanCancelScan,
                          onTap: widget.onClose,
                        ),
                      ),
                    ),
                    Expanded(
                      child: Align(
                        alignment: Alignment.topCenter,
                        child: message == null
                            ? null
                            : EditorMessage(text: message),
                      ),
                    ),
                    if (_said.isNotEmpty)
                      ArAnnounced(
                        message: _said,
                        child: const SizedBox(width: 1, height: 1),
                      ),
                    ..._controls(context, step),
                  ],
                ),
              ),
            ),
          ],
        ),
        if (panel)
          Align(
            alignment: Alignment.bottomCenter,
            child: OutlinePanel(
              capture: capture,
              form: widget.form,
              formats: widget.formats,
              actions: actions,
              onFinish: widget.onFinish,
            ),
          ),
        if (widget.form.choosingOpening) OpeningTypeSheet(actions: actions),
        if (opening != null) OpeningSheet(form: opening, actions: actions),
      ],
    );
  }

  /// "Undo" and "+"; a closed outline needs neither.
  List<Widget> _controls(BuildContext context, ScanStep step) {
    final l10n = AppLocalizations.of(context);
    final bool closes, active, canUndo;
    switch (step) {
      case CornersStep(:final reticle):
        closes = reticle == CornerReticle.closesOutline;
        active = closes || reticle == CornerReticle.ready;
        canUndo = widget.capture.cornerCount > 0;
      case MarkingOpeningStep(:final isOnWall, :final isFirstCornerMarked):
        closes = false;
        active = isOnWall;
        canUndo = isFirstCornerMarked;
      case OutlineStep() || EditingOpeningStep():
        return const [];
    }
    final stacked = scanStacked(context);
    final mark = _MarkButton(
      icon: closes ? Icons.check : Icons.add,
      label: closes ? l10n.scanCloseRoom : l10n.scanMarkCorner,
      active: active,
      size: stacked
          ? min(96, MediaQuery.textScalerOf(context).scale(68)).toDouble()
          : 68,
      onTap: () => unawaited(widget.actions.mark()),
    );
    final undo = canUndo
        ? _UndoPill(onTap: () => unawaited(widget.actions.undo()))
        : null;
    return [
      Padding(
        padding: const EdgeInsets.all(AppSpacing.lg),
        child: stacked
            ? Column(spacing: AppSpacing.md, children: [mark, ?undo])
            : Stack(
                alignment: Alignment.center,
                children: [
                  if (undo != null) Positioned(left: 0, child: undo),
                  SizedBox(
                    width: double.infinity,
                    child: Center(child: mark),
                  ),
                ],
              ),
      ),
    ];
  }
}

class _CloseButton extends StatelessWidget {
  const _CloseButton({required this.label, required this.onTap});

  final String label;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => Semantics(
    sortKey: const OrdinalSortKey(0),
    button: true,
    label: label,
    onTap: onTap,
    excludeSemantics: true,
    child: IconButton(
      onPressed: onTap,
      icon: const Icon(Icons.close),
      style: IconButton.styleFrom(
        fixedSize: const Size.square(kMinTouchTarget),
        backgroundColor: arOverlay(context),
        foregroundColor: Theme.of(context).colorScheme.onSurface,
      ),
    ),
  );
}

/// "+" or the check mark. When it cannot mark it looks inactive, but a tap
/// still tells why.
class _MarkButton extends StatelessWidget {
  const _MarkButton({
    required this.icon,
    required this.label,
    required this.active,
    required this.size,
    required this.onTap,
  });

  final IconData icon;
  final String label;
  final bool active;
  final double size;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Semantics(
      sortKey: const OrdinalSortKey(3),
      button: true,
      enabled: active,
      label: label,
      onTap: onTap,
      excludeSemantics: true,
      child: Material(
        color: arOverlay(context),
        shape: const CircleBorder(),
        child: InkWell(
          onTap: onTap,
          customBorder: const CircleBorder(),
          child: Container(
            width: size,
            height: size,
            padding: const EdgeInsets.all(6),
            child: DecoratedBox(
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: active ? scheme.primary : Colors.transparent,
              ),
              child: Icon(
                icon,
                color: active
                    ? scheme.onPrimary
                    : context.extraColors.textTertiary,
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _UndoPill extends StatelessWidget {
  const _UndoPill({required this.onTap});

  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    return Semantics(
      sortKey: const OrdinalSortKey(2),
      button: true,
      label: l10n.scanUndoCorner,
      onTap: onTap,
      excludeSemantics: true,
      child: TextButton.icon(
        onPressed: onTap,
        icon: const Icon(Icons.undo),
        label: Text(l10n.scanUndo),
        style: TextButton.styleFrom(
          backgroundColor: arOverlay(context),
          foregroundColor: theme.colorScheme.onSurface,
          minimumSize: const Size(80, kMinTouchTarget),
          padding: const EdgeInsets.symmetric(
            horizontal: AppSpacing.lg,
            vertical: AppSpacing.sm,
          ),
          shape: const StadiumBorder(),
          textStyle: theme.textTheme.titleMedium,
        ),
      ),
    );
  }
}
