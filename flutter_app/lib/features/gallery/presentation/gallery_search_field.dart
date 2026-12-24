import 'dart:math';

import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Height of the touch area of the search field; it grows with the font.
double gallerySearchHeight(BuildContext context) => max(
  kMinTouchTarget,
  MediaQuery.textScalerOf(context).scale(22).ceilToDouble() + 26,
);

/// The search field of the top part (`gallery.md`, 1.1 C).
class GallerySearchField extends StatelessWidget {
  const GallerySearchField({
    required this.controller,
    required this.focusNode,
    required this.enabled,
    required this.onChanged,
    super.key,
  });

  final TextEditingController controller;
  final FocusNode focusNode;

  /// Not while loading and after a failed read.
  final bool enabled;
  final ValueChanged<String> onChanged;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final colors = context.extraColors;
    final secondary = enabled
        ? theme.colorScheme.onSurfaceVariant
        : colors.textTertiary;
    final style = theme.textTheme.bodyLarge?.copyWith(
      color: enabled ? theme.colorScheme.onSurface : colors.textTertiary,
    );
    return SizedBox(
      height: gallerySearchHeight(context),
      child: Stack(
        children: [
          // 36 of the 48 are visible.
          Positioned(
            left: AppSpacing.lg,
            right: AppSpacing.lg,
            top: 6,
            bottom: 6,
            child: DecoratedBox(
              decoration: BoxDecoration(
                color: theme.colorScheme.surfaceContainer,
                borderRadius: BorderRadius.circular(AppRadius.sm),
              ),
            ),
          ),
          Positioned.fill(
            left: AppSpacing.lg,
            right: AppSpacing.lg,
            child: Row(
              children: [
                const SizedBox(width: AppSpacing.sm),
                Icon(Icons.search, size: 20, color: secondary),
                const SizedBox(width: AppSpacing.sm),
                Expanded(
                  child: TextField(
                    controller: controller,
                    focusNode: focusNode,
                    enabled: enabled,
                    onChanged: onChanged,
                    textInputAction: TextInputAction.search,
                    // A name is searched as typed: the keyboard changes
                    // nothing by itself.
                    autocorrect: false,
                    smartDashesType: SmartDashesType.disabled,
                    smartQuotesType: SmartQuotesType.disabled,
                    style: style,
                    // The field itself is the whole touch area: 13 above and
                    // below a line of 22.
                    decoration: InputDecoration(
                      isCollapsed: true,
                      contentPadding: const EdgeInsets.symmetric(vertical: 13),
                      border: InputBorder.none,
                      hintText: l10n.gallerySearch,
                      hintStyle: style?.copyWith(color: secondary),
                    ),
                  ),
                ),
                if (enabled && controller.text.isNotEmpty)
                  IconButton(
                    onPressed: () {
                      controller.clear();
                      onChanged('');
                      focusNode.requestFocus();
                    },
                    tooltip: l10n.galleryClearSearch,
                    icon: Icon(Icons.cancel, size: 20, color: secondary),
                  ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
