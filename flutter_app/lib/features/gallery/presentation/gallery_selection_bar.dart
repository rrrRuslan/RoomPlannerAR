import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The bottom of the gallery in the selection mode (`gallery.md`, 3.8): how
/// many items are picked and the delete action.
class GallerySelectionBar extends StatelessWidget {
  const GallerySelectionBar({
    required this.count,
    required this.formats,
    this.onDelete,
    this.deleteKey,
    super.key,
  });

  /// Picked items; with none the action takes all shown ones.
  final int count;
  final DeviceFormats formats;
  final VoidCallback? onDelete;

  /// On the delete action, to move a screen reader to it.
  final Key? deleteKey;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final label = count == 0 ? l10n.galleryDeleteAll : l10n.galleryDelete;
    final actionStyle = theme.textTheme.titleMedium?.copyWith(
      color: theme.colorScheme.onSurface,
    );
    final countStyle = theme.textTheme.bodySmall?.copyWith(
      color: theme.colorScheme.onSurfaceVariant,
    );
    final selected = count == 0
        ? null
        : l10n.gallerySelectedCount(count, formats.formatNumber(count));
    final action = MergeSemantics(
      key: deleteKey,
      child: TextButton(
        onPressed: onDelete,
        style: TextButton.styleFrom(
          minimumSize: const Size.square(kMinTouchTarget),
          foregroundColor: theme.colorScheme.onSurface,
        ),
        child: Text(label, style: actionStyle),
      ),
    );

    double width(String text, TextStyle? style) {
      final painter = TextPainter(
        text: TextSpan(text: text, style: style),
        textDirection: Directionality.of(context),
        textScaler: MediaQuery.textScalerOf(context),
      )..layout();
      final width = painter.width;
      painter.dispose();
      return width;
    }

    return Material(
      color: theme.scaffoldBackgroundColor.withValues(alpha: 0.75),
      shape: Border(top: BorderSide(color: theme.colorScheme.outline)),
      child: SafeArea(
        top: false,
        child: ConstrainedBox(
          constraints: const BoxConstraints(minHeight: 56),
          child: LayoutBuilder(
            builder: (context, constraints) {
              // The count stays in the middle, so the action needs the same
              // room on both sides of it.
              final sides =
                  width(label, actionStyle) + AppSpacing.lg + AppSpacing.sm;
              final fits =
                  selected == null ||
                  width(selected, countStyle) + 2 * sides <=
                      constraints.maxWidth;
              final text = selected == null
                  ? null
                  : Text(
                      selected,
                      textAlign: TextAlign.center,
                      style: countStyle,
                    );
              return Padding(
                padding: const EdgeInsets.symmetric(horizontal: AppSpacing.sm),
                child: fits
                    ? Stack(
                        alignment: Alignment.center,
                        children: [
                          ?text,
                          Align(
                            alignment: AlignmentDirectional.centerEnd,
                            heightFactor: 1,
                            child: action,
                          ),
                        ],
                      )
                    : Column(
                        mainAxisSize: MainAxisSize.min,
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          const SizedBox(height: AppSpacing.sm),
                          ?text,
                          Align(
                            alignment: AlignmentDirectional.centerEnd,
                            child: action,
                          ),
                        ],
                      ),
              );
            },
          ),
        ),
      ),
    );
  }
}
