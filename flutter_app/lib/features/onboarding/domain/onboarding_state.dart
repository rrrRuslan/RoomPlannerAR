import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:room_planner_ar/features/guide/domain/guide.dart';

part 'onboarding_state.freezed.dart';

/// The step of the onboarding (`onboarding-and-consent.md`, 1).
@freezed
sealed class OnboardingState with _$OnboardingState {
  const factory OnboardingState.intro() = OnboardingIntro;

  /// [topic] stays as it was when the video was opened.
  const factory OnboardingState.video(GuideTopic topic) = OnboardingVideo;

  /// [video] is the topic of the step before, when there was one.
  const factory OnboardingState.tips({GuideTopic? video}) = OnboardingTips;
}

/// The first Designs topic the guide menu shows, if it shows any.
GuideTopic? introVideoTopic(GuideState guide) {
  if (guide is! GuideContent) return null;
  for (final topic in guide.topics) {
    if (topic.section == GuideSection.designs) return topic;
  }
  return null;
}
