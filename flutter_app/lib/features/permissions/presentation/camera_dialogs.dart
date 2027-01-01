import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_alert_dialog.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The dialogs about a camera that cannot be asked for (`ar-session.md`, 1.6).
enum CameraDialog { settings, settingsNotOpened, restricted }

class CameraDialogView extends StatelessWidget {
  const CameraDialogView({
    required this.dialog,
    required this.onDismiss,
    required this.onOpenSettings,
    this.scan = false,
    super.key,
  });

  final CameraDialog dialog;

  /// On the way to a room scan, not to a design.
  final bool scan;

  /// "Cancel" or "OK".
  final VoidCallback onDismiss;
  final VoidCallback onOpenSettings;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final ios = Theme.of(context).platform == TargetPlatform.iOS;
    final (title, message) = switch (dialog) {
      CameraDialog.settings => (
        l10n.cameraSettingsTitle,
        scan ? l10n.cameraSettingsMessageScan : l10n.cameraSettingsMessage,
      ),
      CameraDialog.settingsNotOpened => (
        l10n.cameraSettingsFailedTitle,
        ios
            ? l10n.cameraSettingsFailedMessageIos
            : l10n.cameraSettingsFailedMessageAndroid,
      ),
      CameraDialog.restricted => (
        l10n.cameraRestrictedTitle,
        l10n.cameraRestrictedMessage,
      ),
    };
    return AppAlertDialog(
      title: title,
      message: message,
      actions: dialog == CameraDialog.settings
          ? [
              AppDialogAction(l10n.cameraCancel, onDismiss),
              AppDialogAction(
                l10n.cameraOpenSettings,
                onOpenSettings,
                isDefault: true,
              ),
            ]
          : [AppDialogAction(l10n.cameraOk, onDismiss, isDefault: true)],
    );
  }
}
