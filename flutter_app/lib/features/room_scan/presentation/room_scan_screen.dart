import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/ui/app_alert_dialog.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_controller.dart';
import 'package:room_planner_ar/features/room_scan/data/room_scan_provider.dart';
import 'package:room_planner_ar/features/room_scan/domain/name_state.dart';
import 'package:room_planner_ar/features/room_scan/presentation/guided_controller.dart';
import 'package:room_planner_ar/features/room_scan/presentation/room_scan_view.dart';
import 'package:room_planner_ar/features/room_scan/presentation/scan_controller.dart';
import 'package:room_planner_ar/features/room_scan/presentation/scan_name_dialog.dart';
import 'package:room_planner_ar/features/room_scan/presentation/scan_save_controller.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The route of the room scan. [onExit] leaves it, after a save too.
class RoomScanScreen extends ConsumerStatefulWidget {
  const RoomScanScreen({required this.onExit, super.key});

  final VoidCallback onExit;

  @override
  ConsumerState<RoomScanScreen> createState() => _RoomScanScreenState();
}

class _RoomScanScreenState extends ConsumerState<RoomScanScreen> {
  late final BannerSuppression _banners;

  /// A dialog is on the way or open.
  bool _asking = false;

  /// "Discard scan?" of a scan going on, which a lost scan closes.
  Route<bool>? _discardCorners;

  /// What the native side draws the lengths with.
  ScanLabels? _labels;

  @override
  void initState() {
    super.initState();
    // The scan screens have no connection banners (`room-scan.md`, 8).
    _banners = ref.read(bannerSuppressionProvider.notifier);
    Future.microtask(_banners.suppress);
  }

  @override
  void dispose() {
    Future.microtask(_banners.release);
    super.dispose();
  }

  /// "Back" of Android and the close button of the guided scan; iOS has no
  /// swipe back here.
  void _back() {
    switch (ref.read(scanScreenControllerProvider)) {
      case RoomScanRunning(
        capture: GuidedCapture(:final step, :final cornerCount),
      ):
        final form = ref.read(guidedScanFormProvider);
        final actions = ref.read(guidedScanFormProvider.notifier);
        if (form.choosingOpening) {
          actions.closeChooser();
        } else if (step is MarkingOpeningStep || step is EditingOpeningStep) {
          unawaited(actions.cancelOpening());
        } else if (cornerCount > 0) {
          unawaited(_confirmDiscardCorners());
        } else {
          widget.onExit();
        }
      case RoomScanProcessing():
        break;
      case RoomScanCompleted():
        unawaited(_confirmDiscard());
      case RoomScanStarting() ||
          RoomScanStartFailed() ||
          RoomScanReady() ||
          RoomScanRunning() ||
          RoomScanProcessingFailed() ||
          RoomScanInterrupted():
        widget.onExit();
    }
  }

  Future<void> _confirmDiscard() async {
    if (_asking) return;
    _asking = true;
    final discard = await showDialog<bool>(
      context: context,
      barrierDismissible: Theme.of(context).platform != TargetPlatform.iOS,
      builder: (context) {
        final l10n = AppLocalizations.of(context);
        return AppAlertDialog(
          title: l10n.scanDiscardTitle,
          message: l10n.scanDiscardMessage,
          actions: [
            AppDialogAction(
              l10n.scanCancel,
              () => Navigator.of(context).pop(false),
            ),
            AppDialogAction(
              l10n.scanDiscard,
              () => Navigator.of(context).pop(true),
              isDestructive: true,
            ),
          ],
        );
      },
    );
    _asking = false;
    if (mounted && discard == true) widget.onExit();
  }

  Future<void> _confirmDiscardCorners() async {
    if (_asking) return;
    _asking = true;
    final route = DialogRoute<bool>(
      context: context,
      builder: (context) {
        final l10n = AppLocalizations.of(context);
        return AppAlertDialog(
          title: l10n.scanDiscardTitle,
          message: l10n.scanDiscardCorners,
          actions: [
            AppDialogAction(
              l10n.scanKeepScanning,
              () => Navigator.of(context).pop(false),
            ),
            AppDialogAction(
              l10n.scanDiscard,
              () => Navigator.of(context).pop(true),
              isDestructive: true,
            ),
          ],
        );
      },
    );
    _discardCorners = route;
    final discard = await Navigator.of(
      context,
      rootNavigator: true,
    ).push(route);
    _discardCorners = null;
    _asking = false;
    if (mounted && discard == true) widget.onExit();
  }

  /// The texts and colors of the lengths over the camera (Android).
  void _setLabels(DeviceFormats formats) {
    final theme = Theme.of(context);
    if (theme.platform != TargetPlatform.android) return;
    final l10n = AppLocalizations.of(context);
    final labels = ScanLabels(
      textStyle: theme.textTheme.labelLarge!.copyWith(
        color: theme.colorScheme.onSurface,
      ),
      background: context.extraColors.surfaceElevated,
      decimalSeparator: formats.decimalSeparator,
      meters: l10n.lengthMeters('{value}'),
      feetAndInches: l10n.lengthFeetInches('{feet}', '{inches}'),
      inches: l10n.lengthInches('{inches}'),
    );
    final last = _labels;
    if (last != null &&
        last.textStyle == labels.textStyle &&
        last.background == labels.background &&
        last.decimalSeparator == labels.decimalSeparator) {
      return;
    }
    _labels = labels;
    unawaited(ref.read(roomScanProvider).guided.setLabels(labels));
  }

  Future<void> _name(RoomModel model) async {
    if (_asking) return;
    _asking = true;
    final saved = await showDialog<bool>(
      context: context,
      barrierDismissible: false,
      builder: (context) => _NameDialogRoute(model: model),
    );
    _asking = false;
    // The plan of the saved scan comes with `floor-plan`; until then the scan
    // is seen in the list.
    if (mounted && saved == true) widget.onExit();
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(scanScreenControllerProvider);
    final scan = ref.read(scanScreenControllerProvider.notifier);
    final formats = ref.watch(deviceFormattingProvider);
    final guided = ref.watch(guidedScanFormProvider);
    ref.listen(scanScreenControllerProvider, (_, next) {
      // The scan is lost: its dialog goes with it.
      if (next is! RoomScanRunning) {
        if (_discardCorners case final route? when route.isActive) {
          Navigator.of(context, rootNavigator: true).removeRoute(route);
        }
      }
    });
    _setLabels(formats);
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _back();
      },
      child: RoomScanView(
        state: state,
        camera: const ArView(),
        formats: formats,
        guided: guided,
        actions: ref.read(guidedScanFormProvider.notifier),
        onClose: _back,
        onExit: widget.onExit,
        onStart: () => unawaited(scan.start()),
        onFinish: () => unawaited(scan.finish()),
        onRestart: () => unawaited(scan.restart()),
        onClosePreview: () => unawaited(_confirmDiscard()),
        onDone: () {
          if (state case RoomScanCompleted(:final model)) {
            unawaited(_name(model));
          }
        },
      ),
    );
  }
}

class _NameDialogRoute extends ConsumerStatefulWidget {
  const _NameDialogRoute({required this.model});

  final RoomModel model;

  @override
  ConsumerState<_NameDialogRoute> createState() => _NameDialogRouteState();
}

class _NameDialogRouteState extends ConsumerState<_NameDialogRoute> {
  final _text = TextEditingController();
  final _focus = FocusNode();

  @override
  void dispose() {
    _text.dispose();
    _focus.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(scanSaveProvider, (_, next) {
      switch (next) {
        case NameSaved():
          Navigator.of(context).pop(true);
        case NameEditing(error: _?):
          _focus.requestFocus();
        case NameEditing() || NameSaving():
      }
    });
    final state = ref.watch(scanSaveProvider);
    final save = ref.read(scanSaveProvider.notifier);
    return PopScope(
      // "Back" does nothing while saving.
      canPop: state is! NameSaving,
      child: ScanNameDialog(
        state: state,
        controller: _text,
        focusNode: _focus,
        onChanged: save.edited,
        onSave: () => unawaited(save.save(_text.text, widget.model)),
        onCancel: () => Navigator.of(context).pop(false),
      ),
    );
  }
}
