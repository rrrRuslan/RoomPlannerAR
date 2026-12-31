import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/app_minimizer.dart';
import 'package:room_planner_ar/core/ui/entry_guard.dart';
import 'package:room_planner_ar/features/guide/domain/guide.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_playback.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_args.dart';
import 'package:room_planner_ar/features/onboarding/domain/onboarding_state.dart';
import 'package:room_planner_ar/features/onboarding/presentation/intro_step.dart';
import 'package:room_planner_ar/features/onboarding/presentation/intro_video_step.dart';
import 'package:room_planner_ar/features/onboarding/presentation/onboarding_controller.dart';
import 'package:room_planner_ar/features/onboarding/presentation/tips_step.dart';

/// Between the steps (`onboarding-and-consent.md`, 7).
const onboardingFade = Duration(milliseconds: 200);

/// Intro, intro video and tips on one route: there is no route behind a step,
/// so iOS has nothing to swipe back to.
class OnboardingScreen extends ConsumerStatefulWidget {
  const OnboardingScreen({required this.onDone, super.key});

  final VoidCallback onDone;

  @override
  ConsumerState<OnboardingScreen> createState() => _OnboardingScreenState();
}

class _OnboardingScreenState extends ConsumerState<OnboardingScreen> {
  /// The player of the video step, one for each time it is opened.
  GuidePlayerArgs? _video;

  GuidePlayerArgs _args(GuideTopic topic) =>
      _video ??= (topics: [topic], index: 0);

  /// Silent at once, not when the step has faded out.
  void _leaveVideo() {
    final video = _video;
    if (video == null) return;
    ref.read(guidePlayerProvider(video).notifier).leave();
    _video = null;
  }

  void _back() {
    _leaveVideo();
    if (!ref.read(onboardingProvider.notifier).back()) {
      unawaited(ref.read(appMinimizerProvider).moveToBackground());
    }
  }

  void _skip() {
    _leaveVideo();
    ref.read(onboardingProvider.notifier).skipVideo();
  }

  Future<void> _finish() async {
    final done = await ref.read(onboardingProvider.notifier).finish();
    if (done && mounted) widget.onDone();
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(onboardingProvider);
    final controller = ref.read(onboardingProvider.notifier);
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _back();
      },
      child: AnimatedSwitcher(
        duration: MediaQuery.disableAnimationsOf(context)
            ? Duration.zero
            : onboardingFade,
        // The step that leaves is not touched and not read.
        transitionBuilder: (child, animation) => AnimatedBuilder(
          animation: animation,
          builder: (context, child) {
            final leaving = animation.status == AnimationStatus.reverse;
            return IgnorePointer(
              ignoring: leaving,
              child: ExcludeSemantics(excluding: leaving, child: child),
            );
          },
          child: FadeTransition(
            opacity: animation,
            // The title takes the focus before it is visible.
            alwaysIncludeSemantics: true,
            child: child,
          ),
        ),
        child: KeyedSubtree(
          key: ValueKey(state.runtimeType),
          child: EntryGuard(
            child: switch (state) {
              OnboardingIntro() => IntroStep(onContinue: controller.leaveIntro),
              OnboardingVideo(:final topic) => IntroVideoStep(
                args: _args(topic),
                onSkip: _skip,
              ),
              OnboardingTips() => TipsStep(
                onContinue: () => unawaited(_finish()),
              ),
            },
          ),
        ),
      ),
    );
  }
}
