import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:room_planner_ar/core/platform/video_device.dart';
import 'package:room_planner_ar/features/guide/data/guide_video.dart';

const videoLength = Duration(seconds: 40);

/// A video whose platform the test plays.
class FakeGuideVideo implements GuideVideo {
  FakeGuideVideo(this.url, {this.aspectRatio = 384 / 848});

  final Uri url;
  final double aspectRatio;
  final calls = <String>[];
  bool disposed = false;

  final _status = ValueNotifier(const VideoStatus());

  @override
  ValueListenable<VideoStatus> get status => _status;

  VideoStatus get value => _status.value;

  void emit({
    bool? ready,
    bool? playing,
    bool? buffering,
    bool? completed,
    bool? failed,
    Duration? position,
  }) {
    final was = _status.value;
    _status.value = VideoStatus(
      ready: ready ?? was.ready,
      playing: playing ?? was.playing,
      buffering: buffering ?? was.buffering,
      completed: completed ?? was.completed,
      failed: failed ?? was.failed,
      position: position ?? was.position,
      duration: (ready ?? was.ready) ? videoLength : Duration.zero,
      aspectRatio: aspectRatio,
    );
  }

  /// The first frame arrived.
  void becomeReady() => emit(ready: true);

  void end() => emit(playing: false, completed: true, position: videoLength);

  void fail() => emit(failed: true);

  @override
  Future<void> load() async => calls.add('load');

  @override
  Future<void> play() async {
    calls.add('play');
    emit(playing: true, completed: false);
  }

  @override
  Future<void> pause() async {
    calls.add('pause');
    emit(playing: false);
  }

  @override
  Future<void> seekTo(Duration position) async {
    calls.add('seek ${position.inSeconds}');
    emit(position: position);
  }

  @override
  Widget view() => Center(
    child: AspectRatio(
      aspectRatio: aspectRatio,
      child: const ColoredBox(color: Color(0xFF3A6EA5)),
    ),
  );

  @override
  void dispose() => disposed = true;
}

/// Every video made, in order.
class FakeVideos {
  FakeVideos({this.aspectRatio = 384 / 848});

  final double aspectRatio;
  final made = <FakeGuideVideo>[];

  FakeGuideVideo create(Uri url) {
    final video = FakeGuideVideo(url, aspectRatio: aspectRatio);
    made.add(video);
    return video;
  }

  FakeGuideVideo get last => made.last;
}

class FakeVideoDevice implements VideoDevice {
  final _noisy = StreamController<void>.broadcast(sync: true);
  final screen = <bool>[];

  bool get screenOn => screen.isNotEmpty && screen.last;

  void unplug() => _noisy.add(null);

  @override
  Stream<void> get becomingNoisy => _noisy.stream;

  @override
  void keepScreenOn(bool on) => screen.add(on);
}
