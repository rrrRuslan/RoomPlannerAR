import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_controller.dart';
import 'package:room_planner_ar/features/onboarding/data/onboarding_mark.dart';
import 'package:room_planner_ar/features/onboarding/domain/onboarding_state.dart';

part 'onboarding_controller.g.dart';

/// The steps of the onboarding. Kept in memory only: after the process is gone
/// it starts from the intro again.
@riverpod
class Onboarding extends _$Onboarding {
  bool _finishing = false;

  @override
  OnboardingState build() {
    // The guide is read on a tap: it has to be there by then.
    ref.listen(guideProvider, (_, _) {});
    return const OnboardingState.intro();
  }

  /// "Continue" of the intro: to the video, if there is one.
  void leaveIntro() {
    if (state is! OnboardingIntro) return;
    final topic = introVideoTopic(ref.read(guideProvider));
    state = topic == null
        ? const OnboardingState.tips()
        : OnboardingState.video(topic);
  }

  /// "Skip" of the video.
  void skipVideo() {
    if (state case OnboardingVideo(:final topic)) {
      state = OnboardingState.tips(video: topic);
    }
  }

  /// Android "Back". `false` on the first step: there is nothing before it.
  bool back() {
    switch (state) {
      case OnboardingIntro():
        return false;
      case OnboardingVideo():
        state = const OnboardingState.intro();
      case OnboardingTips(:final video):
        state = video == null
            ? const OnboardingState.intro()
            : OnboardingState.video(video);
    }
    return true;
  }

  /// "Continue" of the tips: records the completion, once. A mark that cannot
  /// be saved does not hold the user. `true` to open the main screen.
  Future<bool> finish() async {
    if (_finishing || state is! OnboardingTips) return false;
    _finishing = true;
    await ref.read(onboardingMarkProvider).set(true);
    return true;
  }
}
