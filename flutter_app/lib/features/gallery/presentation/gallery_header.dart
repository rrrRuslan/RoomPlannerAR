import 'dart:math';

import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_search_field.dart';

const double _barHeight = 56;
const double _largeTitleHeight = 48;
const double _bottomGap = 8;

/// Heights of the parts of the top of the gallery (`gallery.md`, 1.1). The
/// large title grows with the system font.
double galleryLargeTitleHeight(BuildContext context) => max(
  _largeTitleHeight,
  MediaQuery.textScalerOf(context).scale(41).ceilToDouble(),
);

/// Height of the whole top part, below the safe area, with [collapsed] of the
/// large title scrolled away.
double galleryHeaderHeight(BuildContext context, {double collapsed = 0}) =>
    _barHeight +
    galleryLargeTitleHeight(context) -
    collapsed +
    gallerySearchHeight(context) +
    _bottomGap +
    1;

/// The pinned top of the gallery: the actions, the large title that scrolls
/// away with the content, and the line under them. Once the large title is
/// gone, its text appears among the actions.
class GalleryHeader extends StatelessWidget {
  const GalleryHeader({
    required this.title,
    required this.collapsed,
    required this.actions,
    required this.search,
    this.leading,
    super.key,
  });

  final String title;

  /// How much of the large title has scrolled away.
  final double collapsed;

  /// The buttons at the right of the bar.
  final List<Widget> actions;

  /// The search field, always in sight.
  final Widget search;

  /// At the left of the bar.
  final Widget? leading;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final large = galleryLargeTitleHeight(context);
    final gone = collapsed >= large;
    final centred = theme.platform == TargetPlatform.iOS;
    return Material(
      color: theme.scaffoldBackgroundColor,
      child: SafeArea(
        bottom: false,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            SizedBox(
              height: _barHeight,
              child: NavigationToolbar(
                centerMiddle: centred,
                middleSpacing: AppSpacing.lg,
                leading: leading,
                middle: AnimatedSwitcher(
                  duration: MediaQuery.disableAnimationsOf(context)
                      ? Duration.zero
                      : const Duration(milliseconds: 150),
                  child: gone
                      ? Semantics(
                          header: true,
                          child: Text(
                            title,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: theme.textTheme.titleLarge,
                          ),
                        )
                      : const SizedBox.shrink(),
                ),
                trailing: Padding(
                  padding: const EdgeInsets.only(right: AppSpacing.sm),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    spacing: AppSpacing.xs,
                    children: actions,
                  ),
                ),
              ),
            ),
            SizedBox(
              height: max(0, large - collapsed),
              child: ClipRect(
                // Slides up under the bar.
                child: OverflowBox(
                  alignment: Alignment.bottomLeft,
                  minHeight: large,
                  maxHeight: large,
                  child: gone
                      ? null
                      : Padding(
                          padding: const EdgeInsets.symmetric(
                            horizontal: AppSpacing.lg,
                          ),
                          child: Align(
                            alignment: AlignmentDirectional.centerStart,
                            child: Semantics(
                              header: true,
                              child: Text(
                                title,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: theme.textTheme.displayMedium,
                              ),
                            ),
                          ),
                        ),
                ),
              ),
            ),
            search,
            const SizedBox(height: _bottomGap),
            Divider(height: 1, thickness: 1, color: theme.colorScheme.outline),
          ],
        ),
      ),
    );
  }
}
