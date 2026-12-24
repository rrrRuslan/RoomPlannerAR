import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// What a deletion takes (`gallery.md`, 5.2): the picked items, all of the
/// tab, or all that the search found.
enum DeleteScope { selected, all, found }

/// The answer of the delete dialog: whether the delete action was taken, and
/// when the dialog has left the screen.
typedef DeletionAnswer = ({bool confirmed, Future<void> closed});

/// Asks before deleting [count] items (`gallery.md`, 3.9): a Material dialog
/// on Android, the system look on iOS.
Future<DeletionAnswer> confirmDeletion(
  BuildContext context, {
  required GalleryItemKind kind,
  required DeleteScope scope,
  required int count,
  required DeviceFormats formats,
}) async {
  final l10n = AppLocalizations.of(context);
  final theme = Theme.of(context);
  final scans = kind == GalleryItemKind.scan;
  final number = formats.formatNumber(count);
  // With reduced motion the dialog only fades, in 100 ms.
  final reduced = MediaQuery.disableAnimationsOf(context);
  const fade = Duration(milliseconds: 100);
  final title = switch (scope) {
    DeleteScope.selected =>
      scans
          ? l10n.galleryDeleteSelectedScans(count, number)
          : l10n.galleryDeleteSelectedDesigns(count, number),
    DeleteScope.all =>
      scans
          ? l10n.galleryDeleteAllScans(count, number)
          : l10n.galleryDeleteAllDesigns(count, number),
    DeleteScope.found =>
      scans
          ? l10n.galleryDeleteFoundScans(count, number)
          : l10n.galleryDeleteFoundDesigns(count, number),
  };
  final message = scope == DeleteScope.found
      ? l10n.galleryDeleteFoundMessage(count)
      : l10n.galleryDeleteMessage(count);
  final action = scope == DeleteScope.selected
      ? l10n.galleryDelete
      : l10n.galleryDeleteAll;

  if (theme.platform == TargetPlatform.iOS) {
    Widget dialog(BuildContext context) => CupertinoTheme(
      // The system blue, not the accent of the app.
      data: CupertinoTheme.of(context)
          .copyWith(primaryColor: CupertinoColors.systemBlue),
      child: CupertinoAlertDialog(
        title: Text(title),
        content: Text(message),
        actions: [
          CupertinoDialogAction(
            isDefaultAction: true,
            onPressed: () => Navigator.of(context).pop(false),
            child: Text(l10n.galleryCancel),
          ),
          CupertinoDialogAction(
            isDestructiveAction: true,
            onPressed: () => Navigator.of(context).pop(true),
            child: Text(action),
          ),
        ],
      ),
    );
    // A tap beside it does nothing.
    return _ask(
      context,
      reduced
          // The system transition scales, on a spring of its own.
          ? RawDialogRoute<bool>(
              pageBuilder: (context, _, _) => dialog(context),
              barrierDismissible: false,
              barrierColor: CupertinoDynamicColor.resolve(
                kCupertinoModalBarrierColor,
                context,
              ),
              transitionDuration: fade,
              transitionBuilder: (context, animation, _, child) =>
                  FadeTransition(opacity: animation, child: child),
            )
          : CupertinoDialogRoute<bool>(
              context: context,
              builder: dialog,
              barrierDismissible: false,
            ),
    );
  }

  final colors = context.extraColors;
  final route = DialogRoute<bool>(
    context: context,
    barrierColor: theme.colorScheme.scrim,
    animationStyle: reduced
        ? const AnimationStyle(duration: fade, reverseDuration: fade)
        : null,
    builder: (context) {
      Widget button(String text, Color color, {required bool result}) =>
          TextButton(
            onPressed: () => Navigator.of(context).pop(result),
            style: TextButton.styleFrom(
              minimumSize: const Size.square(kMinTouchTarget),
              foregroundColor: color,
            ),
            child: Text(text),
          );
      return AlertDialog(
        backgroundColor: colors.surfaceElevated,
        surfaceTintColor: Colors.transparent,
        insetPadding: const EdgeInsets.all(AppSpacing.xxl),
        // `AlertDialog` shrinks these two with a larger font, to a third; the
        // margins of 16 are inside the title and the text instead.
        titlePadding: EdgeInsets.zero,
        contentPadding: EdgeInsets.zero,
        actionsPadding: const EdgeInsets.all(AppSpacing.lg),
        buttonPadding: EdgeInsets.zero,
        // The text scrolls, the actions stay; when they do not fit in a row,
        // the delete action is on top.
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
          button(l10n.galleryCancel, colors.textAction, result: false),
          const SizedBox(width: AppSpacing.sm),
          button(action, theme.colorScheme.error, result: true),
        ],
      );
    },
  );
  return _ask(context, route);
}

Future<DeletionAnswer> _ask(
  BuildContext context,
  ModalRoute<bool> route,
) async {
  final answer = await Navigator.of(context, rootNavigator: true).push(route);
  return (confirmed: answer ?? false, closed: route.completed);
}
