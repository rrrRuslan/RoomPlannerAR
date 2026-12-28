import 'dart:async';

import 'package:flutter/widgets.dart' show AppLifecycleState;
import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/app_lifecycle.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/platform/video_device.dart';
import 'package:room_planner_ar/features/guide/data/guide_video.dart';
import 'package:room_planner_ar/features/guide/data/plugin_guide_video.dart';
import 'package:room_planner_ar/features/guide/presentation/countdown.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_args.dart';
import 'package:room_planner_ar/features/launch/data/launch_providers.dart';
import 'package:room_planner_ar/features/launch/presentation/update_gate.dart';

part 'guide_playback.freezed.dart';
part 'guide_playback.g.dart';

/// The pause before a topic starts and before the next one after its end.
const videoStartDelay = Duration(seconds: 2);

/// How long the first frame and data in the middle are awaited.
const videoTimeout = Duration(seconds: 15);

/// How long the controls stay over a playing video.
const videoControlsTime = Duration(seconds: 2);

/// A playing video whose position stands this long is buffering. The events of
/// the plugin do not say it: AVPlayer reports buffering ahead of time, while it
/// still plays what is loaded, and not at all right after the start.
const videoStallDelay = Duration(seconds: 1);

/// How long a late "connection lost" is awaited after a failure.
const videoFailureWait = Duration(seconds: 1);

/// How long a stop nobody asked for must last to count as an interruption:
/// buffering and the end report themselves a moment later.
const videoInterruptionWait = Duration(milliseconds: 300);

enum VideoPhase {
  /// Before the playback: no frame yet, or the still first one.
  loading,
  playing,
  paused,
  ended,
  offline,
  error,
}

@freezed
abstract class GuidePlayerState with _$GuidePlayerState {
  const factory GuidePlayerState({
    /// The current topic.
    required int index,
    @Default(VideoPhase.loading) VideoPhase phase,

    /// There is a frame to show.
    @Default(false) bool hasFrame,
    @Default(false) bool buffering,
    @Default(false) bool controlsVisible,

    /// "Retry" was pressed with no connection.
    @Default(false) bool stillOffline,

    /// The topic to move to now that the video ended.
    int? advanceTo,

    /// Changes with every new video, for the views.
    @Default(0) int video,
  }) = _GuidePlayerState;
}

/// Playback of the current topic of the player (`user-guide.md`, 4). Only its
/// video exists; leaving a topic disposes it.
@riverpod
class GuidePlayer extends _$GuidePlayer {
  late GuideVideoFactory _factory;
  late Countdown _startLimit;
  late Countdown _stallLimit;

  GuideVideo? _video;

  /// Where the video is to go on from.
  Duration _position = Duration.zero;

  /// The last position the video reported.
  Duration _seen = Duration.zero;

  /// Seeks not finished yet: until then the video reports other positions.
  int _seeks = 0;

  bool _fullScreen = false;
  bool _ios = false;

  /// The video is to play: by itself or because the user asked.
  bool _wantsPlay = true;

  /// The pause of 2 seconds is over, or the user did not wait for it.
  bool _startAllowed = false;

  bool _online = true;
  bool _foreground = true;
  bool _blocked = false;
  bool _wasSuspended = false;

  /// The video was there while the app was away.
  bool _leftSinceLoad = false;

  /// The connection returned while the app was away.
  bool _restorePending = false;

  /// The controls are being used and do not hide.
  bool _held = false;
  bool _screenOn = false;

  Timer? _autoplay;
  Timer? _advance;
  Timer? _hide;
  Timer? _watchdog;
  Timer? _interruption;
  Timer? _failure;

  bool get _suspended => !_foreground || _blocked;

  /// The video of the current topic, if there is one.
  GuideVideo? get video => _video;

  @override
  GuidePlayerState build(GuidePlayerArgs args) {
    _factory = ref.read(guideVideoFactoryProvider);
    final device = ref.read(videoDeviceProvider);
    _ios = ref.read(appPlatformProvider) == AppPlatform.ios;
    final now = ref.read(monotonicClockProvider);
    _startLimit = Countdown(videoTimeout, now, _giveUp);
    _stallLimit = Countdown(videoTimeout, now, _giveUp);
    _online = ref.read(isOnlineProvider).value ?? true;
    _foreground = ref.read(appLifecycleProvider) == AppLifecycleState.resumed;
    _blocked = ref.read(sessionUpdateRequiredProvider);
    ref
      ..listen(isOnlineProvider, (_, next) => _connection(next.value ?? true))
      ..listen(appLifecycleProvider, (_, next) {
        _foreground = next == AppLifecycleState.resumed;
        _suspension();
      })
      ..listen(sessionUpdateRequiredProvider, (_, next) {
        _blocked = next;
        _suspension();
      });
    final noisy = device.becomingNoisy.listen((_) {
      if (state.phase == VideoPhase.playing ||
          state.phase == VideoPhase.loading) {
        pause();
      }
    });
    // The screen stays on only while a video plays.
    listenSelf((_, next) {
      final on = next.phase == VideoPhase.playing;
      if (on == _screenOn) return;
      _screenOn = on;
      device.keepScreenOn(on);
    });
    ref.onDispose(() {
      unawaited(noisy.cancel());
      _cancelAll();
      _drop();
      if (_screenOn) device.keepScreenOn(false);
    });
    _wasSuspended = _suspended;
    if (_suspended) {
      _startLimit.suspend();
      _stallLimit.suspend();
    }
    Future.microtask(() {
      if (ref.mounted) _begin();
    });
    return GuidePlayerState(index: args.index);
  }

  /// The page of [index] came to rest.
  void setCurrent(int index) {
    if (index == state.index) return;
    _cancelAll();
    _drop();
    _position = Duration.zero;
    _restorePending = false;
    _held = false;
    state = GuidePlayerState(index: index, video: state.video + 1);
    _begin();
  }

  void _begin() {
    _wantsPlay = !_suspended;
    _startAllowed = false;
    if (!_online) return _offline();
    if (_wantsPlay) {
      _autoplay = Timer(videoStartDelay, () {
        _autoplay = null;
        _startAllowed = true;
        _start();
      });
    }
    _open();
  }

  void _open() {
    _cancelLimits();
    _drop();
    _leftSinceLoad = _suspended;
    _seen = Duration.zero;
    final video = _factory(args.topics[state.index].videoUrl);
    _video = video;
    video.status.addListener(_read);
    state = state.copyWith(
      video: state.video + 1,
      phase: _wantsPlay ? VideoPhase.loading : VideoPhase.paused,
      hasFrame: false,
      buffering: false,
      controlsVisible: !_wantsPlay,
      stillOffline: false,
      advanceTo: null,
    );
    _startLimit.start();
    unawaited(video.load());
  }

  /// Plays if everything it waits for is there.
  void _start() {
    final video = _video;
    if (video == null || !state.hasFrame) return;
    if (!_wantsPlay || !_startAllowed || _suspended) return;
    if (_seeks > 0) return _awaitSeek();
    _stallLimit.cancel();
    state = state.copyWith(
      phase: VideoPhase.playing,
      buffering: false,
      controlsVisible: true,
    );
    _watch();
    unawaited(video.play());
    _scheduleHide();
  }

  void _read() {
    final video = _video;
    if (video == null) return;
    final status = video.status.value;
    if (status.failed) return _fail();
    if (!status.ready) return;
    if (!state.hasFrame) {
      _startLimit.cancel();
      state = state.copyWith(hasFrame: true);
      if (_position > Duration.zero) unawaited(_seekTo(video, _position));
      _start();
      return;
    }
    final moved = status.position != _seen;
    _seen = status.position;
    if (_seeks == 0) _position = status.position;
    if (state.phase == VideoPhase.ended) return;
    final atEnd =
        status.position >= status.duration - const Duration(seconds: 1);
    if (status.completed && atEnd && state.phase == VideoPhase.playing) {
      return _end();
    }
    if (moved && state.phase == VideoPhase.playing) _progressed();
    _watchInterruption(status);
  }

  /// Goes to [target] and, when the video was waiting for it, plays from there.
  Future<void> _seekTo(GuideVideo video, Duration target) async {
    _position = target;
    _seeks++;
    try {
      await video.seekTo(target);
    } on Object catch (_) {
      // Without the video its seeks are forgotten, the place is kept.
      if (ref.mounted && _video == video) _fail();
      return;
    }
    if (!ref.mounted || _video != video) return;
    _seeks--;
    if (_seeks == 0 && state.phase == VideoPhase.loading) _start();
  }

  /// The video is to play once its seek is over. AVPlayer waits for data to
  /// seek, maybe for ever: the wait has the limit of a stall.
  void _awaitSeek() {
    // A seek of a playing video is watched by its position.
    if (state.phase == VideoPhase.playing) return;
    state = state.copyWith(phase: VideoPhase.loading);
    _stallLimit.start();
    _watch();
  }

  void _watch() {
    _watchdog?.cancel();
    _watchdog = Timer(videoStallDelay, _stalled);
  }

  /// The position moved: the video plays, whatever was thought before.
  void _progressed() {
    if (state.buffering) {
      _stallLimit.cancel();
      state = state.copyWith(buffering: false);
    }
    _watch();
  }

  void _stalled() {
    _watchdog = null;
    final playing = state.phase == VideoPhase.playing;
    if (!playing && (state.phase != VideoPhase.loading || _seeks == 0)) return;
    // What was loaded is played out.
    if (!_online) return _offline();
    state = state.copyWith(buffering: true);
    // A wait for a seek has its limit from the start.
    if (playing) _stallLimit.start();
  }

  void _unwatch() {
    _watchdog?.cancel();
    _watchdog = null;
    _stallLimit.cancel();
  }

  /// A call, another sound: the player stopped on its own. It is paused for
  /// good, so that the platform does not resume it.
  void _watchInterruption(VideoStatus status) {
    bool stopped(VideoStatus s) =>
        state.phase == VideoPhase.playing &&
        !s.playing &&
        // Android says "not playing" while it buffers. AVPlayer keeps playing
        // then, and its "buffering" may stand while it was stopped from outside.
        (_ios || !s.buffering) &&
        !s.completed &&
        s.position < s.duration - const Duration(milliseconds: 500);
    if (!stopped(status)) {
      _interruption?.cancel();
      _interruption = null;
      return;
    }
    _interruption ??= Timer(videoInterruptionWait, () {
      _interruption = null;
      final now = _video?.status.value;
      if (now != null && stopped(now)) pause();
    });
  }

  void _end() {
    _wantsPlay = false;
    _held = false;
    _unwatch();
    _interruption?.cancel();
    _interruption = null;
    _hide?.cancel();
    state = state.copyWith(
      phase: VideoPhase.ended,
      buffering: false,
      controlsVisible: true,
    );
    final next = state.index + 1;
    if (next >= args.topics.length || _suspended) return;
    _advance = Timer(videoStartDelay, () {
      // Never under the full screen.
      if (!_fullScreen) state = state.copyWith(advanceTo: next);
    });
  }

  /// The full screen opened or closed over the player.
  void setFullScreen(bool open) {
    _fullScreen = open;
    _held = false;
    if (open) {
      _advance?.cancel();
      if (state.advanceTo != null) state = state.copyWith(advanceTo: null);
    }
  }

  /// "Back": nothing goes on while the player is closing.
  void leave() {
    _advance?.cancel();
    _autoplay?.cancel();
    if (state.advanceTo != null) state = state.copyWith(advanceTo: null);
    pause();
  }

  /// "Play" and "Play again".
  void play() {
    if (state.phase case VideoPhase.offline || VideoPhase.error) return;
    final video = _video;
    _autoplay?.cancel();
    _advance?.cancel();
    _wantsPlay = true;
    _startAllowed = true;
    if (video == null) return _open();
    final status = video.status.value;
    // A pause in the last second goes on from there; only a video that told it
    // ended starts over from that far.
    // Until a seek is over the video reports where it was.
    final position = _seeks > 0 ? _position : status.position;
    final atEnd =
        state.hasFrame &&
        (position >= status.duration ||
            _seeks == 0 &&
                status.completed &&
                position >= status.duration - const Duration(seconds: 1));
    if (state.phase == VideoPhase.ended || atEnd) {
      // Played only once it is at the start: at the end it would end again.
      state = state.copyWith(phase: VideoPhase.loading, advanceTo: null);
      unawaited(_seekTo(video, Duration.zero));
      _start();
    } else if (state.hasFrame) {
      _start();
    } else {
      state = state.copyWith(phase: VideoPhase.loading);
    }
  }

  void pause() {
    if (state.phase
        case VideoPhase.offline || VideoPhase.error || VideoPhase.ended) {
      return;
    }
    _wantsPlay = false;
    _autoplay?.cancel();
    _interruption?.cancel();
    _interruption = null;
    _hide?.cancel();
    _unwatch();
    state = state.copyWith(
      phase: VideoPhase.paused,
      buffering: false,
      controlsVisible: true,
    );
    unawaited(_video?.pause());
  }

  void toggle() =>
      state.phase == VideoPhase.playing || state.phase == VideoPhase.loading
      ? pause()
      : play();

  /// From the seek bar of the full screen.
  void seek(Duration position) {
    final video = _video;
    if (video == null || !state.hasFrame) return;
    if (state.phase == VideoPhase.ended) {
      _advance?.cancel();
      state = state.copyWith(phase: VideoPhase.paused, advanceTo: null);
    }
    unawaited(_seekTo(video, position));
  }

  void retry() {
    if (!_online) {
      state = state.copyWith(stillOffline: true);
      return;
    }
    _wantsPlay = true;
    _startAllowed = true;
    _open();
  }

  /// A tap on the video.
  void toggleControls() {
    if (state.controlsVisible && state.phase == VideoPhase.playing) {
      _hide?.cancel();
      state = state.copyWith(controlsVisible: false);
    } else {
      showControls();
    }
  }

  void showControls() {
    state = state.copyWith(controlsVisible: true);
    _scheduleHide();
  }

  /// While the seek bar is being dragged the controls stay.
  void holdControls(bool held) {
    _held = held;
    if (held) {
      _hide?.cancel();
    } else {
      _scheduleHide();
    }
  }

  void _scheduleHide() {
    _hide?.cancel();
    if (state.phase != VideoPhase.playing || _held) return;
    _hide = Timer(videoControlsTime, () {
      state = state.copyWith(controlsVisible: false);
    });
  }

  void _fail() {
    // After the end nothing is lost: the advance goes on, "Play again" loads
    // from the start.
    if (state.phase == VideoPhase.ended) {
      _position = Duration.zero;
      _drop();
      state = state.copyWith(hasFrame: false, video: state.video + 1);
      return;
    }
    // A failure of a video nobody is waiting for, which was loaded or away:
    // it stays paused, and "Play" asks again. Nothing is requested by itself.
    if (_suspended || !_wantsPlay && (state.hasFrame || _leftSinceLoad)) {
      _wantsPlay = false;
      _close(VideoPhase.paused);
      return;
    }
    if (!_online) return _offline();
    _close(VideoPhase.loading);
    _failure = Timer(videoFailureWait, () {
      _failure = null;
      _online ? _close(VideoPhase.error) : _offline();
    });
  }

  void _giveUp() => _online ? _close(VideoPhase.error) : _offline();

  void _offline() => _close(VideoPhase.offline);

  /// Without a video: a failure, or a wait for the connection.
  void _close(VideoPhase phase) {
    _held = false;
    _cancelAll();
    _drop();
    state = state.copyWith(
      phase: phase,
      hasFrame: false,
      buffering: false,
      controlsVisible: phase == VideoPhase.paused,
      advanceTo: null,
      video: state.video + 1,
    );
  }

  void _connection(bool online) {
    if (online == _online) return;
    _online = online;
    if (online) {
      state = state.copyWith(stillOffline: false);
      if (state.phase != VideoPhase.offline) return;
      if (_suspended) {
        _restorePending = true;
      } else {
        _restore();
      }
      return;
    }
    _restorePending = false;
    if (_failure != null || _video != null && !state.hasFrame) {
      _offline();
    } else if (state.buffering) {
      _offline();
    }
  }

  /// One start without the user, without the pause of 2 seconds.
  void _restore() {
    _restorePending = false;
    _wantsPlay = true;
    _startAllowed = true;
    _open();
  }

  /// The app went to the background or came back, or the screen that demands
  /// an update appeared over everything.
  void _suspension() {
    if (_suspended == _wasSuspended) return;
    _wasSuspended = _suspended;
    if (!_suspended) {
      _startLimit.resume();
      _stallLimit.resume();
      if (_restorePending && _online) _restore();
      return;
    }
    if (_autoplay != null) _wantsPlay = false;
    _autoplay?.cancel();
    _autoplay = null;
    _advance?.cancel();
    _hide?.cancel();
    _interruption?.cancel();
    _interruption = null;
    _startLimit.suspend();
    _stallLimit.suspend();
    if (_video != null) _leftSinceLoad = true;
    if (state.phase case VideoPhase.playing || VideoPhase.loading) {
      pause();
    }
  }

  void _cancelLimits() {
    _startLimit.cancel();
    _unwatch();
    _interruption?.cancel();
    _interruption = null;
    _failure?.cancel();
    _failure = null;
  }

  void _cancelAll() {
    _cancelLimits();
    _autoplay?.cancel();
    _autoplay = null;
    _advance?.cancel();
    _hide?.cancel();
  }

  void _drop() {
    final video = _video;
    _seeks = 0;
    if (video == null) return;
    _video = null;
    video.status.removeListener(_read);
    video.dispose();
  }
}
