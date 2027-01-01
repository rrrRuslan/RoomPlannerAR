import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';

/// An action of an [AppAlertDialog].
class AppDialogAction {
  const AppDialogAction(
    this.label,
    this.onPressed, {
    this.isDefault = false,
    this.isDestructive = false,
  });

  final String label;
  final VoidCallback onPressed;

  /// iOS only: the emphasised action.
  final bool isDefault;

  /// Removes something: in the error colour.
  final bool isDestructive;
}

/// A question or a message with its actions: a Material dialog on Android, the
/// system look on iOS. The scrim and what a tap beside it does belong to the
/// route.
class AppAlertDialog extends StatelessWidget {
  const AppAlertDialog({
    required this.title,
    required this.message,
    required this.actions,
    super.key,
  });

  final String title;
  final String message;
  final List<AppDialogAction> actions;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    if (theme.platform == TargetPlatform.iOS) {
      return CupertinoTheme(
        // The system blue, not the accent of the app.
        data: CupertinoTheme.of(context)
            .copyWith(primaryColor: CupertinoColors.systemBlue),
        child: CupertinoAlertDialog(
          title: Text(title),
          content: Text(message),
          actions: [
            for (final action in actions)
              CupertinoDialogAction(
                isDefaultAction: action.isDefault,
                isDestructiveAction: action.isDestructive,
                onPressed: action.onPressed,
                child: Text(action.label),
              ),
          ],
        ),
      );
    }
    final colors = context.extraColors;
    return AlertDialog(
      backgroundColor: colors.surfaceElevated,
      surfaceTintColor: Colors.transparent,
      insetPadding: const EdgeInsets.all(AppSpacing.xxl),
      // `AlertDialog` shrinks these with a larger font, so the margins of 16
      // are inside the title and the text.
      titlePadding: EdgeInsets.zero,
      contentPadding: EdgeInsets.zero,
      actionsPadding: const EdgeInsets.all(AppSpacing.lg),
      buttonPadding: EdgeInsets.zero,
      // The text scrolls, the actions stay.
      scrollable: true,
      actionsOverflowDirection: VerticalDirection.up,
      title: Padding(
        padding: const EdgeInsets.all(AppSpacing.lg),
        child: Text(title, style: theme.textTheme.headlineSmall),
      ),
      content: Padding(
        padding: const EdgeInsets.symmetric(horizontal: AppSpacing.lg),
        child: SizedBox(
          width: double.maxFinite,
          child: Text(
            message,
            style: theme.textTheme.bodyMedium?.copyWith(
              color: theme.colorScheme.onSurfaceVariant,
            ),
          ),
        ),
      ),
      actions: [
        for (final action in actions)
          TextButton(
            onPressed: action.onPressed,
            style: TextButton.styleFrom(
              minimumSize: const Size.square(kMinTouchTarget),
              foregroundColor: action.isDestructive
                  ? theme.colorScheme.error
                  : colors.textAction,
              textStyle: theme.textTheme.titleSmall,
            ),
            child: Text(action.label),
          ),
      ],
    );
  }
}
