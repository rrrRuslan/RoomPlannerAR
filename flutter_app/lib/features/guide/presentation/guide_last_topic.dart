import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'guide_last_topic.g.dart';

/// The topic the player was on last: the menu gives a screen reader back to it.
@Riverpod(keepAlive: true)
class GuideLastTopic extends _$GuideLastTopic {
  @override
  String? build() => null;

  void set(String id) => state = id;
}
