import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';

/// A message of the gallery (`gallery.md`, 3.4). With an action it stays until
/// the action, a swipe (or "Dismiss" of a screen reader) or until the screen
/// takes it away; without one it leaves after 4 s.
SnackBar gallerySnackBar(
  BuildContext context, {
  required String message,
  String? actionLabel,
  VoidCallback? onAction,
}) {
  final theme = Theme.of(context);
  return SnackBar(
    content: Text(
      message,
      style: theme.textTheme.bodyMedium?.copyWith(
        color: theme.colorScheme.onSurface,
      ),
    ),
    action: actionLabel == null
        ? null
        : SnackBarAction(
            label: actionLabel,
            textColor: context.extraColors.textAction,
            onPressed: onAction!,
          ),
    persist: actionLabel != null,
    behavior: SnackBarBehavior.floating,
    elevation: 8,
    margin: const EdgeInsets.fromLTRB(
      AppSpacing.lg,
      0,
      AppSpacing.lg,
      AppSpacing.sm,
    ),
    // Without it the shadow is cut at the edges of the message.
    clipBehavior: Clip.none,
    dismissDirection: DismissDirection.horizontal,
  );
}

/// The place of the gallery messages: they belong to the gallery, so they are
/// not carried over to the screens opened above it.
class GalleryMessenger extends StatelessWidget {
  const GalleryMessenger({
    required this.messengerKey,
    required this.child,
    super.key,
  });

  final GlobalKey<ScaffoldMessengerState> messengerKey;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Theme(
      // The style of the message action.
      data: theme.copyWith(
        textButtonTheme: TextButtonThemeData(
          style: TextButton.styleFrom(textStyle: theme.textTheme.titleSmall),
        ),
      ),
      child: ScaffoldMessenger(key: messengerKey, child: child),
    );
  }
}
