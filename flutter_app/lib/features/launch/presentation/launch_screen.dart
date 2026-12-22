import 'package:flutter/scheduler.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/app_minimizer.dart';
import 'package:room_planner_ar/features/launch/domain/launch_stage.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_flow.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_failure_views.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loading_view.dart';
import 'package:room_planner_ar/features/launch/presentation/splash_screen.dart';
import 'package:room_planner_ar/features/launch/presentation/update_views.dart';

/// The launch route: renders the current [LaunchStage] and opens the next
/// route when the launch is over. Contains no decisions, they are in
/// [computeLaunchStage].
class LaunchScreen extends ConsumerStatefulWidget {
  const LaunchScreen({super.key});

  @override
  ConsumerState<LaunchScreen> createState() => _LaunchScreenState();
}

class _LaunchScreenState extends ConsumerState<LaunchScreen> {
  @override
  void initState() {
    super.initState();
    // Providers must not change while the tree is being built.
    SchedulerBinding.instance.addPostFrameCallback((_) {
      if (mounted) ref.read(launchFlowProvider.notifier).begin();
    });
  }

  @override
  Widget build(BuildContext context) {
    final stage = ref.watch(launchStageProvider);
    if (stage is LaunchForcedUpdate) {
      SchedulerBinding.instance.addPostFrameCallback((_) {
        if (mounted) ref.read(launchFlowProvider.notifier).forcedUpdateShown();
      });
    }
    if (stage is LaunchProceed) {
      SchedulerBinding.instance.addPostFrameCallback((_) {
        if (!mounted) return;
        final flow = ref.read(launchFlowProvider.notifier);
        if (ref.read(launchFlowProvider).proceeded) return;
        flow.handedOver();
        context.go(ref.read(launchNextRouteProvider));
      });
    }
    // System "Back" on loading, error and offline minimises the app: it must
    // not return to the splash, restart or cancel the attempt. On the splash
    // the system default applies.
    final minimizes =
        stage is LaunchLoading ||
        stage is LaunchError ||
        stage is LaunchOffline;
    return PopScope(
      canPop: !minimizes,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && minimizes) {
          ref.read(appMinimizerProvider).moveToBackground();
        }
      },
      child: Scaffold(
        backgroundColor: stage is LaunchSplash || stage is LaunchStarting
            ? splashBackground
            : null,
        body: switch (stage) {
          LaunchStarting() => const ColoredBox(
            color: splashBackground,
            child: SizedBox.expand(),
          ),
          LaunchSplash(:final firstLaunch) => SplashScreen(
            firstLaunch: firstLaunch,
            onFinished: ({required played}) => ref
                .read(launchFlowProvider.notifier)
                .splashFinished(played: played),
          ),
          LaunchLoading() => const LaunchLoadingView(),
          LaunchError() => const LaunchErrorView(),
          LaunchOffline() => const LaunchOfflineView(),
          // The splash frame stays until the next route is open: black, not
          // an empty frame of another colour.
          LaunchForcedUpdate() => const ForcedUpdateView(),
          LaunchSoftUpdate() => Stack(
            children: [
              ColoredBox(
                color: Theme.of(context).colorScheme.surface,
                child: const SizedBox.expand(),
              ),
              SoftUpdateDialog(
                onLater: () =>
                    ref.read(launchFlowProvider.notifier).postponeSoftUpdate(),
              ),
            ],
          ),
          LaunchProceed() => const ColoredBox(
            color: splashBackground,
            child: SizedBox.expand(),
          ),
        },
      ),
    );
  }
}
