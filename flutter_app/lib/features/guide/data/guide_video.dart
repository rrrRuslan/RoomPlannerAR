import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';

/// What the player of one video tells about itself.
@immutable
class VideoStatus {
  const VideoStatus({
    this.ready = false,
    this.playing = false,
    this.buffering = false,
    this.completed = false,
    this.failed = false,
    this.position = Duration.zero,
    this.duration = Duration.zero,
    this.aspectRatio = 1,
  });

  /// The first frame can be shown.
  final bool ready;
  final bool playing;
  final bool buffering;
  final bool completed;

  /// Final: this video does not work any more.
  final bool failed;
  final Duration position;
  final Duration duration;
  final double aspectRatio;

  @override
  bool operator ==(Object other) =>
      other is VideoStatus &&
      other.ready == ready &&
      other.playing == playing &&
      other.buffering == buffering &&
      other.completed == completed &&
      other.failed == failed &&
      other.position == position &&
      other.duration == duration &&
      other.aspectRatio == aspectRatio;

  @override
  int get hashCode => Object.hash(
    ready,
    playing,
    buffering,
    completed,
    failed,
    position,
    duration,
    aspectRatio,
  );
}

/// One video streamed from the network. A failed one is not used again: the
/// owner disposes it and, when it wants to try again, makes another.
abstract interface class GuideVideo {
  ValueListenable<VideoStatus> get status;

  /// Never throws: a failure is in [status].
  Future<void> load();
  Future<void> play();
  Future<void> pause();
  Future<void> seekTo(Duration position);

  /// The picture, fitted into the space it is given.
  Widget view();
  void dispose();
}

typedef GuideVideoFactory = GuideVideo Function(Uri url);
