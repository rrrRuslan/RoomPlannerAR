import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// What a deletion takes (`gallery.md`, 5.2): the picked items, all of the
/// tab, or all that the search found.
enum DeleteScope { selected, all, found }

/// Asks before deleting [count] items (`gallery.md`, 3.9): a Material dialog
/// on Android, the system look on iOS. True only for the delete action.
Future<bool> confirmDeletion(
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
    // A tap beside it does nothing.
    final confirmed = await showCupertinoDialog<bool>(
      context: context,
      // The system blue, not the accent of the app.
      builder: (context) => CupertinoTheme(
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
      ),
    );
    return confirmed ?? false;
  }

  final colors = context.extraColors;
  final confirmed = await showDialog<bool>(
    context: context,
    barrierColor: theme.colorScheme.scrim,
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
        titlePadding: const EdgeInsets.all(AppSpacing.lg),
        contentPadding: const EdgeInsets.symmetric(horizontal: AppSpacing.lg),
        actionsPadding: const EdgeInsets.all(AppSpacing.lg),
        buttonPadding: EdgeInsets.zero,
        // The text scrolls, the actions stay; when they do not fit in a row,
        // the delete action is on top.
        scrollable: true,
        actionsOverflowDirection: VerticalDirection.up,
        title: Text(title, style: theme.textTheme.headlineSmall),
        content: SizedBox(
          width: double.maxFinite,
          child: Text(
            message,
            style: theme.textTheme.bodyMedium?.copyWith(
              color: theme.colorScheme.onSurfaceVariant,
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
  return confirmed ?? false;
}
