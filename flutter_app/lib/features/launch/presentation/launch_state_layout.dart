import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';

/// Full-screen frame of the LaunchState screens (error, offline, forced
/// update): background `surface`, content starts at the larger of the safe
/// area top and the bottom of the connection banner + 8, so the banner never
/// covers the icon or the title, also with the largest font. The change of the
/// offset takes 200 ms, with no animation under "reduce motion"
/// (`docs/design/screens/launch.md`, "Розкладка LaunchState").
class LaunchStateLayout extends ConsumerWidget {
  const LaunchStateLayout({required this.child, super.key});

  final Widget child;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final bannerBottom = ref.watch(bannerBottomProvider);
    final safe = MediaQuery.paddingOf(context);
    final belowBanner = bannerBottom + AppSpacing.sm;
    final top = bannerBottom > 0 && belowBanner > safe.top
        ? belowBanner
        : safe.top;
    final reduceMotion = MediaQuery.disableAnimationsOf(context);
    return ColoredBox(
      color: Theme.of(context).colorScheme.surface,
      child: AnimatedPadding(
        duration: reduceMotion
            ? Duration.zero
            : const Duration(milliseconds: 200),
        curve: Curves.easeOut,
        padding: EdgeInsets.only(top: top),
        child: SafeArea(top: false, child: child),
      ),
    );
  }
}
