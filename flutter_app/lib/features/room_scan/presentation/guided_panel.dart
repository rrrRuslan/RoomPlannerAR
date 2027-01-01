import 'dart:async';
import 'dart:math';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/formats/length_label.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/room_scan/domain/guided_form.dart';
import 'package:room_planner_ar/features/room_scan/domain/length_input.dart';
import 'package:room_planner_ar/features/room_scan/presentation/guided_actions.dart';
import 'package:room_planner_ar/features/room_scan/presentation/length_field.dart';
import 'package:room_planner_ar/features/room_scan/presentation/scan_parts.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The wall height the native side accepts: 1.50 to 6.00 m, or 4 ft 11 in to
/// 19 ft 8 in.
const _minHeight = 1.5, _maxHeight = 6.0;
const _minHeightImperial = 59 * metersPerInch,
    _maxHeightImperial = 236 * metersPerInch;

String openingTypeLabel(AppLocalizations l10n, OpeningType type) =>
    switch (type) {
      OpeningType.door => l10n.scanDoor,
      OpeningType.window => l10n.scanWindow,
      OpeningType.opening => l10n.scanOpening,
    };

ButtonStyle _wide(
  BuildContext context, {
  required Color background,
  required Color foreground,
}) {
  final theme = Theme.of(context);
  return TextButton.styleFrom(
    backgroundColor: background,
    foregroundColor: foreground,
    disabledBackgroundColor: theme.colorScheme.onSurface.withValues(
      alpha: 0.12,
    ),
    disabledForegroundColor: theme.colorScheme.onSurface.withValues(
      alpha: 0.38,
    ),
    minimumSize: const Size.fromHeight(kMinTouchTarget),
    padding: const EdgeInsets.symmetric(
      horizontal: AppSpacing.lg,
      vertical: AppSpacing.md,
    ),
    shape: RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(AppRadius.lg),
    ),
    textStyle: theme.textTheme.titleMedium,
  );
}

Widget _primary(BuildContext context, String label, VoidCallback? onTap) {
  final scheme = Theme.of(context).colorScheme;
  return TextButton(
    onPressed: onTap,
    style: _wide(
      context,
      background: scheme.primary,
      foreground: scheme.onPrimary,
    ),
    child: Text(label, textAlign: TextAlign.center),
  );
}

Widget _secondary(BuildContext context, String label, VoidCallback onTap) {
  final scheme = Theme.of(context).colorScheme;
  return TextButton(
    onPressed: onTap,
    style: _wide(
      context,
      background: scheme.surfaceContainerHighest,
      foreground: scheme.onSurface,
    ),
    child: Text(label, textAlign: TextAlign.center),
  );
}

/// A surface at the bottom edge, over the camera; above the keyboard.
class _BottomSurface extends StatelessWidget {
  const _BottomSurface({required this.child, required this.share});

  final Widget child;

  /// Of the screen height, at most.
  final double share;

  @override
  Widget build(BuildContext context) {
    final media = MediaQuery.of(context);
    final keyboard = media.viewInsets.bottom;
    return Padding(
      padding: EdgeInsets.only(bottom: keyboard),
      child: ConstrainedBox(
        constraints: BoxConstraints(
          maxHeight: min(
            media.size.height * share,
            media.size.height - keyboard - media.padding.top,
          ),
        ),
        child: Material(
          color: context.extraColors.surfaceElevated,
          borderRadius: const BorderRadius.vertical(
            top: Radius.circular(AppRadius.lg),
          ),
          clipBehavior: Clip.antiAlias,
          child: SafeArea(
            top: false,
            bottom: keyboard == 0,
            child: SizedBox(width: double.infinity, child: child),
          ),
        ),
      ),
    );
  }
}

/// The closed outline: the height, the openings and "Finish"
/// (`room-scan.md`, 4.2).
class OutlinePanel extends StatelessWidget {
  const OutlinePanel({
    required this.capture,
    required this.form,
    required this.formats,
    required this.actions,
    required this.onFinish,
    super.key,
  });

  final GuidedCapture capture;
  final GuidedForm form;
  final DeviceFormats formats;
  final GuidedActions actions;
  final VoidCallback onFinish;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    String length(double meters) =>
        lengthLabel(l10n, formats, meters, imperial: form.imperial);
    final height =
        form.height ??
        LengthInput.of(
          capture.wallHeight.meters ?? 2.5,
          imperial: form.imperial,
          formats: formats,
        );
    final problem = capture.wallHeight.problem;
    return _BottomSurface(
      share: scanStacked(context) ? 0.75 : 0.55,
      child: Padding(
        padding: const EdgeInsets.all(AppSpacing.lg),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: AppSpacing.md,
          children: [
            Row(
              spacing: AppSpacing.sm,
              children: [
                Semantics(
                  button: true,
                  label: l10n.scanUndoCorner,
                  onTap: () => unawaited(actions.undo()),
                  excludeSemantics: true,
                  child: TextButton(
                    onPressed: () => unawaited(actions.undo()),
                    style: TextButton.styleFrom(
                      minimumSize: const Size.square(kMinTouchTarget),
                      foregroundColor: context.extraColors.textAction,
                      textStyle: theme.textTheme.titleMedium,
                    ),
                    child: Text(l10n.scanUndo),
                  ),
                ),
                Expanded(
                  child: Semantics(
                    header: true,
                    child: Text(
                      l10n.scanOutlineReady,
                      style: theme.textTheme.titleMedium,
                    ),
                  ),
                ),
              ],
            ),
            Flexible(
              child: SingleChildScrollView(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  spacing: AppSpacing.md,
                  children: [
                    LengthField(
                      name: l10n.scanHeightField,
                      input: height,
                      isError: problem != null,
                      onChanged: (value) => unawaited(actions.setHeight(value)),
                    ),
                    if (problem != null)
                      FieldError(
                        text: switch (problem) {
                          HeightProblem.outOfRange => l10n.scanHeightRange(
                            form.imperial
                                ? length(_minHeightImperial)
                                : formats.formatNumber(
                                    _minHeight,
                                    minFractionDigits: 2,
                                    maxFractionDigits: 2,
                                  ),
                            length(
                              form.imperial ? _maxHeightImperial : _maxHeight,
                            ),
                          ),
                          HeightProblem.lowerThanOpening =>
                            l10n.scanHeightLowerThanOpenings,
                        },
                      ),
                    for (final opening in capture.openings)
                      _OpeningRow(
                        label: l10n.scanOpeningRow(
                          openingTypeLabel(l10n, opening.type),
                          form.imperial
                              ? l10n.scanSizeImperial(
                                  length(opening.width),
                                  length(opening.height),
                                )
                              : l10n.scanSizeMetric(
                                  formats.formatNumber(
                                    opening.width,
                                    minFractionDigits: 2,
                                    maxFractionDigits: 2,
                                  ),
                                  formats.formatNumber(
                                    opening.height,
                                    minFractionDigits: 2,
                                    maxFractionDigits: 2,
                                  ),
                                ),
                        ),
                        onTap: () => unawaited(actions.editOpening(opening.id)),
                      ),
                    _secondary(
                      context,
                      l10n.scanAddOpening,
                      actions.chooseOpening,
                    ),
                  ],
                ),
              ),
            ),
            _primary(
              context,
              l10n.scanFinish,
              problem == null ? onFinish : null,
            ),
          ],
        ),
      ),
    );
  }
}

class _OpeningRow extends StatelessWidget {
  const _OpeningRow({required this.label, required this.onTap});

  final String label;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return MergeSemantics(
      child: Semantics(
        button: true,
        child: InkWell(
          onTap: onTap,
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: kMinTouchTarget),
            child: Row(
              children: [
                Expanded(
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      vertical: AppSpacing.sm,
                    ),
                    child: Text(label, style: theme.textTheme.bodyLarge),
                  ),
                ),
                Icon(
                  Icons.chevron_right,
                  color: theme.colorScheme.onSurfaceVariant,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// A modal sheet drawn by the screen itself: it goes away with the state that
/// showed it, on a lost scan too. A tap outside closes it.
class ScanSheet extends StatelessWidget {
  const ScanSheet({required this.onClose, required this.child, super.key});

  final VoidCallback onClose;
  final Widget child;

  @override
  Widget build(BuildContext context) => BlockSemantics(
    child: Stack(
      fit: StackFit.expand,
      children: [
        ModalBarrier(
          color: Theme.of(context).colorScheme.scrim,
          onDismiss: onClose,
          semanticsLabel: AppLocalizations.of(context).scanCancel,
        ),
        Align(
          alignment: Alignment.bottomCenter,
          child: _BottomSurface(
            share: 0.9,
            child: SingleChildScrollView(
              padding: const EdgeInsets.all(AppSpacing.lg),
              child: child,
            ),
          ),
        ),
      ],
    ),
  );
}

/// "Add opening": what to mark.
class OpeningTypeSheet extends StatelessWidget {
  const OpeningTypeSheet({required this.actions, super.key});

  final GuidedActions actions;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    return ScanSheet(
      onClose: actions.closeChooser,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (final type in OpeningType.values)
            Semantics(
              button: true,
              child: InkWell(
                onTap: () => unawaited(actions.addOpening(type)),
                child: Container(
                  constraints: const BoxConstraints(minHeight: kMinTouchTarget),
                  alignment: Alignment.centerLeft,
                  padding: const EdgeInsets.symmetric(vertical: AppSpacing.md),
                  child: Text(
                    openingTypeLabel(l10n, type),
                    style: theme.textTheme.bodyLarge,
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

/// The sizes of an opening (`room-scan.md`, 4.3).
class OpeningSheet extends StatelessWidget {
  const OpeningSheet({required this.form, required this.actions, super.key});

  final OpeningForm form;
  final GuidedActions actions;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final problem = form.problem;
    final sill = form.sill;
    final cancel = _secondary(
      context,
      l10n.scanCancel,
      () => unawaited(actions.cancelOpening()),
    );
    final save = _primary(
      context,
      l10n.scanSave,
      () => unawaited(actions.saveOpening()),
    );
    return ScanSheet(
      onClose: () => unawaited(actions.cancelOpening()),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: AppSpacing.md,
        children: [
          Semantics(
            header: true,
            child: Text(
              openingTypeLabel(l10n, form.type),
              style: theme.textTheme.headlineSmall,
            ),
          ),
          LengthField(
            name: l10n.scanWidth,
            input: form.width,
            isError: problem != null,
            action: TextInputAction.next,
            onChanged: (value) =>
                actions.changeOpening(form.copyWith(width: value)),
          ),
          LengthField(
            name: l10n.scanHeight,
            input: form.height,
            isError: problem != null,
            action: sill == null ? TextInputAction.done : TextInputAction.next,
            onChanged: (value) =>
                actions.changeOpening(form.copyWith(height: value)),
          ),
          if (sill != null)
            LengthField(
              name: l10n.scanSillHeight,
              input: sill,
              isError: problem != null,
              onChanged: (value) =>
                  actions.changeOpening(form.copyWith(sill: value)),
            ),
          if (problem != null)
            FieldError(
              text: switch (problem) {
                OpeningProblem.wrongSize => l10n.scanOpeningWrongSize,
                OpeningProblem.doesNotFitWall => l10n.scanOpeningDoesNotFit,
                OpeningProblem.tallerThanWalls => l10n.scanOpeningTooTall,
                OpeningProblem.overlaps => l10n.scanOpeningOverlaps,
              },
            ),
          if (scanStacked(context))
            Column(spacing: AppSpacing.sm, children: [save, cancel])
          else
            Row(
              spacing: AppSpacing.md,
              children: [
                Expanded(child: cancel),
                Expanded(child: save),
              ],
            ),
          if (!form.isNew)
            TextButton(
              onPressed: () => unawaited(actions.deleteOpening()),
              style: TextButton.styleFrom(
                minimumSize: const Size.fromHeight(kMinTouchTarget),
                foregroundColor: theme.colorScheme.error,
                textStyle: theme.textTheme.titleMedium,
              ),
              child: Text(l10n.scanDelete),
            ),
        ],
      ),
    );
  }
}
