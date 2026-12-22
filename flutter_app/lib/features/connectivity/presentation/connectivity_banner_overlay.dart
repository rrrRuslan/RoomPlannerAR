import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_controller.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_view.dart';

/// Places the connection banner above every route (use from
/// `MaterialApp.builder`). Nothing here changes the layout under the banner.
class ConnectivityBannerOverlay extends ConsumerStatefulWidget {
  const ConnectivityBannerOverlay({required this.child, super.key});

  final Widget child;

  @override
  ConsumerState<ConnectivityBannerOverlay> createState() =>
      _ConnectivityBannerOverlayState();
}

class _ConnectivityBannerOverlayState
    extends ConsumerState<ConnectivityBannerOverlay> {
  static const _animation = Duration(milliseconds: 200);

  final _bannerKey = GlobalKey();
  BannerKind _previous = BannerKind.none;
  BannerKind _shown = BannerKind.none;

  @override
  void initState() {
    super.initState();
    // Side effects (state bookkeeping, VoiceOver announcement) live in the
    // listeners, not in build.
    ref
      ..listenManual(bannerSuppressionProvider, (_, _) => _sync())
      ..listenManual(connectivityBannerProvider, (_, _) => _sync());
    // A banner may already be visible when the overlay is created again.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _sync();
    });
  }

  void _sync() {
    final kind = ref.read(bannerSuppressionProvider)
        ? BannerKind.none
        : ref.read(connectivityBannerProvider);
    if (kind == _shown) return;
    setState(() {
      _previous = _shown;
      _shown = kind;
    });
    if (kind != BannerKind.none && announcesExplicitly(defaultTargetPlatform)) {
      // Only the new text is announced; the disappearance is silent.
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) announceBanner(context, kind);
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final kind = _shown;
    final inset = ref.watch(currentBannerInsetProvider);
    final platform = defaultTargetPlatform;

    final padding = MediaQuery.paddingOf(context);
    final reduceMotion = MediaQuery.disableAnimationsOf(context);
    // Slide only when the banner appears or disappears, not on Lost <-> Restored.
    final slide =
        !reduceMotion &&
        (_previous == BannerKind.none || _shown == BannerKind.none);

    Widget banner = kind == BannerKind.none
        ? const SizedBox.shrink(key: ValueKey(BannerKind.none))
        : KeyedSubtree(
            key: ValueKey(kind),
            child: ConnectivityBannerView(
              kind: kind,
              liveRegion: !announcesExplicitly(platform),
            ),
          );
    if (inset.darkBanner && kind != BannerKind.none) {
      banner = KeyedSubtree(
        key: ValueKey(kind),
        child: Theme(data: AppTheme.dark(), child: banner),
      );
    }

    // After layout: tell the screens under the banner where it ends.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final box = _bannerKey.currentContext?.findRenderObject();
      final height = kind == BannerKind.none || box is! RenderBox
          ? 0.0
          : box.size.height;
      ref
          .read(bannerBottomProvider.notifier)
          .publish(
            height == 0
                ? 0
                : padding.top + inset.extent + AppSpacing.sm + height,
          );
    });

    return Stack(
      children: [
        widget.child,
        Positioned(
          top: padding.top + inset.extent + AppSpacing.sm,
          left: padding.left + AppSpacing.lg,
          right: padding.right + AppSpacing.lg,
          child: AnimatedSwitcher(
            key: _bannerKey,
            duration: _animation,
            switchInCurve: Curves.easeOut,
            switchOutCurve: Curves.easeOut,
            transitionBuilder: (child, animation) => FadeTransition(
              opacity: animation,
              child: slide
                  ? AnimatedBuilder(
                      animation: animation,
                      builder: (context, child) => Transform.translate(
                        offset: Offset(
                          0,
                          -AppSpacing.lg * (1 - animation.value),
                        ),
                        child: child,
                      ),
                      child: child,
                    )
                  : child,
            ),
            layoutBuilder: (current, previous) => Stack(
              alignment: Alignment.topCenter,
              children: [...previous, ?current],
            ),
            child: banner,
          ),
        ),
      ],
    );
  }
}
