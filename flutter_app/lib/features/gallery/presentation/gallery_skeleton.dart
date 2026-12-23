import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_card.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Loading state of a tab (`gallery.md`, 3.1): the shapes of a group title and
/// of three cards, pulsing unless the system asks for less motion.
class GallerySkeleton extends StatefulWidget {
  const GallerySkeleton({super.key});

  @override
  State<GallerySkeleton> createState() => _GallerySkeletonState();
}

class _GallerySkeletonState extends State<GallerySkeleton>
    with SingleTickerProviderStateMixin {
  // 1 -> 0.5 -> 1 in 1200 ms.
  late final _pulse = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 600),
  );
  late final _opacity = Tween<double>(begin: 1, end: 0.5).animate(_pulse);

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (MediaQuery.disableAnimationsOf(context)) {
      _pulse
        ..stop()
        ..value = 0;
    } else if (!_pulse.isAnimating) {
      _pulse.repeat(reverse: true);
    }
  }

  @override
  void dispose() {
    _pulse.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final color = Theme.of(context).colorScheme.surfaceContainer;
    Widget shape(double height, double radius, {double? width}) => Container(
      height: height,
      width: width,
      margin: const EdgeInsets.only(top: AppSpacing.lg),
      decoration: BoxDecoration(
        color: color,
        borderRadius: BorderRadius.circular(radius),
      ),
    );
    return Semantics(
      container: true,
      label: AppLocalizations.of(context).galleryLoading,
      child: FadeTransition(
        opacity: _opacity,
        child: ListView(
          physics: const NeverScrollableScrollPhysics(),
          padding: EdgeInsets.only(
            top: MediaQuery.paddingOf(context).top,
            left: AppSpacing.lg,
            right: AppSpacing.lg,
          ),
          children: [
            Align(
              alignment: AlignmentDirectional.centerStart,
              child: shape(24, AppSpacing.xs, width: 141),
            ),
            for (var i = 0; i < 3; i++)
              shape(kGalleryCardMinHeight, AppRadius.lg),
          ],
        ),
      ),
    );
  }
}
