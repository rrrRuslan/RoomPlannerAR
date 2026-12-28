import 'package:freezed_annotation/freezed_annotation.dart';

part 'guide.freezed.dart';

/// Menu sections in the order they are shown.
enum GuideSection { designs, scans }

@freezed
abstract class GuideTopic with _$GuideTopic {
  const factory GuideTopic({
    required String id,
    required GuideSection section,
    required String title,
    required Uri videoUrl,
    Uri? iconUrl,
  }) = _GuideTopic;
}

/// The guide menu: one of its states (`user-guide`, "Guide menu states").
@freezed
sealed class GuideState with _$GuideState {
  const factory GuideState.loading() = GuideLoading;
  const factory GuideState.offline() = GuideOffline;
  const factory GuideState.error() = GuideError;

  /// A valid guide with nothing for this device.
  const factory GuideState.empty() = GuideEmpty;

  /// Never empty; sorted by section, then in the order of the backend.
  const factory GuideState.content(List<GuideTopic> topics) = GuideContent;
}
