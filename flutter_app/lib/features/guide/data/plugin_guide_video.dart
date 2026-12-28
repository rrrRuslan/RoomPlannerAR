import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/guide/data/guide_video.dart';
import 'package:video_player/video_player.dart';

part 'plugin_guide_video.g.dart';

/// How much of what was played stays loaded (Android): the videos of the
/// guide are about a minute, so seeking back needs no connection.
const guideBackBuffer = Duration(minutes: 2);

/// [GuideVideo] over `video_player`. The address is checked before it comes
/// here (`assetUrl`: HTTPS and the host of the API, ADR-002): the native
/// player makes the requests itself.
class PluginGuideVideo implements GuideVideo {
  PluginGuideVideo(Uri url)
    : _controller = VideoPlayerController.networkUrl(
        url,
        videoPlayerOptions: VideoPlayerOptions(
          // Without it the plugin resumes by itself after the background,
          // where the guide must stay paused.
          allowBackgroundPlayback: true,
          backBufferDurationMs: guideBackBuffer.inMilliseconds,
        ),
      ) {
    _controller.addListener(_read);
  }

  final VideoPlayerController _controller;
  final _status = ValueNotifier(const VideoStatus());

  /// Apart from [_status]: the picture is not rebuilt as the position moves.
  final _aspectRatio = ValueNotifier<double>(1);
  bool _disposed = false;

  @override
  ValueListenable<VideoStatus> get status => _status;

  void _read() {
    if (_disposed) return;
    final value = _controller.value;
    if (!value.hasError) _aspectRatio.value = value.aspectRatio;
    _status.value = value.hasError
        ? const VideoStatus(failed: true)
        : VideoStatus(
            ready: value.isInitialized,
            playing: value.isPlaying,
            buffering: value.isBuffering,
            completed: value.isCompleted,
            position: value.position,
            duration: value.duration,
            aspectRatio: value.aspectRatio,
          );
  }

  @override
  Future<void> load() => _guard(_controller.initialize);

  @override
  Future<void> play() => _guard(_controller.play);

  @override
  Future<void> pause() => _guard(_controller.pause);

  @override
  Future<void> seekTo(Duration position) =>
      _guard(() => _controller.seekTo(position));

  Future<void> _guard(Future<void> Function() call) async {
    if (_disposed) return;
    try {
      await call();
    } on Object catch (error) {
      if (kDebugMode) debugPrint('guide video: ${error.runtimeType}');
      if (!_disposed) _status.value = const VideoStatus(failed: true);
    }
  }

  @override
  Widget view() => ValueListenableBuilder(
    valueListenable: _aspectRatio,
    child: VideoPlayer(_controller),
    builder: (context, aspectRatio, player) => Center(
      child: AspectRatio(aspectRatio: aspectRatio, child: player),
    ),
  );

  @override
  void dispose() {
    if (_disposed) return;
    _disposed = true;
    _controller.removeListener(_read);
    unawaited(_controller.dispose());
  }
}

@Riverpod(keepAlive: true)
GuideVideoFactory guideVideoFactory(Ref ref) => PluginGuideVideo.new;
