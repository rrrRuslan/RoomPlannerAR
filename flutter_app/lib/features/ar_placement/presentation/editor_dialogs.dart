import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_alert_dialog.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// "Discard Changes"; completes with `true` for "Discard".
class DiscardChangesDialog extends StatelessWidget {
  const DiscardChangesDialog({super.key});

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return AppAlertDialog(
      title: l10n.editorDiscardTitle,
      message: l10n.editorDiscardMessage,
      actions: [
        AppDialogAction(l10n.arCancel, () => Navigator.of(context).pop(false)),
        AppDialogAction(
          l10n.editorDiscard,
          () => Navigator.of(context).pop(true),
          isDestructive: true,
        ),
      ],
    );
  }
}

/// Before deleting a model with [count] items on it. Not reachable before item
/// on item placement (slice 7b).
class DeleteBaseDialog extends StatelessWidget {
  const DeleteBaseDialog({required this.count, super.key});

  final int count;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return AppAlertDialog(
      title: l10n.editorDeleteBaseTitle,
      message: l10n.editorDeleteBaseMessage(count),
      actions: [
        AppDialogAction(l10n.arCancel, () => Navigator.of(context).pop(false)),
        AppDialogAction(
          l10n.editorDelete,
          () => Navigator.of(context).pop(true),
          isDestructive: true,
        ),
      ],
    );
  }
}

/// [DiscardChangesDialog] as a route the editor can take away. A tap beside it
/// closes it on Android only.
Route<bool> discardChangesRoute(BuildContext context) => DialogRoute<bool>(
  context: context,
  barrierDismissible: Theme.of(context).platform != TargetPlatform.iOS,
  themes: InheritedTheme.capture(
    from: context,
    to: Navigator.of(context, rootNavigator: true).context,
  ),
  builder: (_) => const DiscardChangesDialog(),
);
