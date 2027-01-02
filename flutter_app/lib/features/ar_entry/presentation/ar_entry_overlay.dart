import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_alert_dialog.dart';
import 'package:room_planner_ar/features/ar_entry/domain/ar_entry_state.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_blocked_view.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/lower_accuracy_dialog.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/permissions/presentation/camera_dialogs.dart';
import 'package:room_planner_ar/features/permissions/presentation/camera_explanation_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// What lies over the main screen while AR cannot start yet. Pure rendering,
/// and what "back" and a tap beside a dialog do.
class ArEntryOverlay extends StatelessWidget {
  const ArEntryOverlay({
    required this.state,
    required this.onCancel,
    required this.onRetry,
    required this.onContinue,
    required this.onOpenSettings,
    required this.onGotIt,
    super.key,
  });

  final ArEntryState state;
  final VoidCallback onCancel;
  final VoidCallback onRetry;
  final VoidCallback onContinue;
  final VoidCallback onOpenSettings;
  final VoidCallback onGotIt;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final ios = Theme.of(context).platform == TargetPlatform.iOS;
    // iOS has no "back" here: the explanation and the warning have one exit.
    final held =
        ios && (state is ArEntryExplanation || state is ArEntryWarning);
    final child = switch (state) {
      ArEntryBlocked(:final reason, :final retrying) => _blocked(
        reason,
        retrying: retrying,
      ),
      ArEntryInstalling(:final retried?) => _blocked(retried, retrying: true),
      ArEntryExplanation(:final scans) => BannerInsetScope(
        extent: 0,
        child: CameraExplanationView(scans: scans, onContinue: onContinue),
      ),
      ArEntryServicesDeclined() => _dialog(
        context,
        AppAlertDialog(
          title: l10n.arEntryServicesNeededTitle,
          message: l10n.arEntryServicesNeededMessage,
          actions: [AppDialogAction(l10n.arEntryOk, onCancel, isDefault: true)],
        ),
      ),
      ArEntryCameraDialog(:final dialog, :final scan) => _dialog(
        context,
        CameraDialogView(
          scan: scan,
          dialog: dialog,
          onDismiss: onCancel,
          onOpenSettings: onOpenSettings,
        ),
      ),
      // Only "Got it" and the Android "back" close it.
      ArEntryWarning() => _dialog(
        context,
        LowerAccuracyDialog(onGotIt: onGotIt),
        dismissible: false,
      ),
      _ => const SizedBox.shrink(),
    };
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && !held) onCancel();
      },
      child: child,
    );
  }

  Widget _blocked(ArBlock reason, {required bool retrying}) => BannerInsetScope(
    extent: kArBlockedBarHeight,
    child: ArBlockedView(
      reason: reason,
      retrying: retrying,
      onRetry: onRetry,
      onClose: onCancel,
    ),
  );

  /// Over the scrim. On Android a tap beside a dialog closes it, on iOS not.
  Widget _dialog(
    BuildContext context,
    Widget dialog, {
    bool dismissible = true,
  }) {
    final android = Theme.of(context).platform == TargetPlatform.android;
    return Stack(
      children: [
        Positioned.fill(
          child: GestureDetector(
            behavior: HitTestBehavior.opaque,
            excludeFromSemantics: true,
            onTap: dismissible && android ? onCancel : null,
            child: ColoredBox(color: Theme.of(context).colorScheme.scrim),
          ),
        ),
        dialog,
      ],
    );
  }
}
