import 'dart:async';

import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/video_device.dart';
import 'package:room_planner_ar/features/guide/data/plugin_guide_video.dart';
import 'package:video_player_platform_interface/video_player_platform_interface.dart';

/// The native side of `video_player`, played by the test.
class _Platform extends VideoPlayerPlatform {
  final created = <VideoCreationOptions>[];
  final calls = <String>[];
  final mix = <bool>[];
  var events = StreamController<VideoEvent>(sync: true);
  Duration position = Duration.zero;

  int views = 0;

  @override
  Widget buildViewWithOptions(VideoViewOptions options) {
    views++;
    return const SizedBox.expand();
  }

  @override
  Future<void> init() async {}

  @override
  Future<int?> createWithOptions(VideoCreationOptions options) async {
    created.add(options);
    return created.length;
  }

  @override
  Stream<VideoEvent> videoEventsFor(int playerId) => events.stream;

  @override
  Future<void> setLooping(int playerId, bool looping) async {}

  @override
  Future<void> setVolume(int playerId, double volume) async {}

  @override
  Future<void> setPlaybackSpeed(int playerId, double speed) async {}

  @override
  Future<void> setMixWithOthers(bool mixWithOthers) async =>
      mix.add(mixWithOthers);

  @override
  Future<void> setPreventsDisplaySleepDuringVideoPlayback(
    int playerId,
    bool preventsDisplaySleepDuringVideoPlayback,
  ) async {}

  @override
  Future<void> play(int playerId) async => calls.add('play');

  @override
  Future<void> pause(int playerId) async => calls.add('pause');

  @override
  Future<void> seekTo(int playerId, Duration to) async {
    calls.add('seek ${to.inSeconds}');
    position = to;
  }

  @override
  Future<Duration> getPosition(int playerId) async => position;

  @override
  Future<void> dispose(int playerId) async => calls.add('dispose');

  void send(VideoEventType type, {bool? isPlaying}) =>
      events.add(VideoEvent(eventType: type, isPlaying: isPlaying));

  void initialized() => events.add(
    VideoEvent(
      eventType: VideoEventType.initialized,
      duration: const Duration(seconds: 40),
      size: const Size(384, 848),
    ),
  );
}

const playback = 'userGuide_guideVideoPlayback';
const failures = 'userGuide_guideVideoLoadFailures';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  late _Platform platform;
  final url = Uri.parse('https://api.example/api/v1/assets/1');

  setUp(() => VideoPlayerPlatform.instance = platform = _Platform());

  Future<PluginGuideVideo> ready() async {
    final video = PluginGuideVideo(url);
    addTearDown(video.dispose);
    unawaited(video.load());
    await pumpEventQueue();
    platform.initialized();
    await pumpEventQueue();
    return video;
  }

  test('${playback}_streamsTheCheckedAddress', () async {
    final video = await ready();

    final options = platform.created.single;
    expect(options.dataSource.uri, '$url');
    expect(options.dataSource.sourceType, DataSourceType.network);
    expect(options.videoPlayerOptions!.allowBackgroundPlayback, isTrue);
    expect(
      options.videoPlayerOptions!.backBufferDurationMs,
      guideBackBuffer.inMilliseconds,
    );
    // Its own sound focus: other audio stops.
    expect(platform.mix, [false]);
    expect(video.status.value.ready, isTrue);
    expect(video.status.value.aspectRatio, 384 / 848);
  });

  test('${playback}_thePluginDoesNotResumeAfterTheBackground', () async {
    final video = await ready();
    await video.play();
    await video.pause();
    platform.calls.clear();

    final binding = TestWidgetsFlutterBinding.instance;
    for (final state in [
      AppLifecycleState.inactive,
      AppLifecycleState.hidden,
      AppLifecycleState.paused,
      AppLifecycleState.hidden,
      AppLifecycleState.inactive,
      AppLifecycleState.resumed,
    ]) {
      binding.handleAppLifecycleStateChanged(state);
    }
    await pumpEventQueue();

    expect(platform.calls, isNot(contains('play')));
  });

  test('${playback}_buffering', () async {
    final video = await ready();
    platform.send(VideoEventType.bufferingStart);
    expect(video.status.value.buffering, isTrue);
    platform.send(VideoEventType.bufferingEnd);
    expect(video.status.value.buffering, isFalse);
  });

  test(
    'userGuide_guideVideoAdvancesToTheNextTopic_everyEndIsReported',
    () async {
      final video = await ready();
      for (var round = 0; round < 2; round++) {
        await video.seekTo(Duration.zero);
        await video.play();
        platform.send(VideoEventType.isPlayingStateUpdate, isPlaying: true);
        expect(video.status.value.completed, isFalse, reason: '$round');
        platform.send(VideoEventType.completed);
        await pumpEventQueue();
        // The plugin goes to the last frame.
        expect(video.status.value.completed, isTrue);
        expect(video.status.value.position, const Duration(seconds: 40));
        expect(video.status.value.playing, isFalse);
      }
    },
  );

  test('${failures}_anErrorIsFinalAndNotRequestedAgain', () async {
    final video = PluginGuideVideo(url);
    addTearDown(video.dispose);
    unawaited(video.load());
    await pumpEventQueue();

    platform.events.addError(
      PlatformException(code: 'VideoError', message: 'Source error'),
    );
    await pumpEventQueue();

    expect(video.status.value.failed, isTrue);
    expect(platform.created, hasLength(1));
  });

  testWidgets('${playback}_thePictureIsNotRebuiltAsThePositionMoves', (
    tester,
  ) async {
    final video = PluginGuideVideo(url);
    unawaited(video.load());
    await tester.pump();
    platform.initialized();
    await tester.pump();
    await tester.pumpWidget(
      Directionality(textDirection: TextDirection.ltr, child: video.view()),
    );
    var changes = 0;
    video.status.addListener(() => changes++);
    final built = platform.views;

    for (var second = 1; second <= 3; second++) {
      await video.seekTo(Duration(seconds: second));
      await tester.pump();
    }
    expect(changes, 3);
    expect(platform.views, built);
    // More is loaded: nothing of it is in the status, so no change.
    platform.events.add(
      VideoEvent(
        eventType: VideoEventType.bufferingUpdate,
        buffered: [DurationRange(Duration.zero, const Duration(seconds: 9))],
      ),
    );
    await tester.pump();
    expect(changes, 3);

    await tester.pumpWidget(const SizedBox());
    video.dispose();
    await tester.pump();
  });

  test(
    'userGuide_guideVideoPlayback_oneHeadphonesStreamForAllPlayers',
    () async {
      const channel = EventChannel('com.roomplannerar.flutter/becoming_noisy');
      MockStreamHandlerEventSink? sink;
      final messenger =
          TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
      messenger.setMockStreamHandler(
        channel,
        MockStreamHandler.inline(onListen: (_, events) => sink = events),
      );
      addTearDown(() => messenger.setMockStreamHandler(channel, null));
      final device = AndroidVideoDevice();
      var first = 0;
      var second = 0;

      final one = device.becomingNoisy.listen((_) => first++);
      final two = device.becomingNoisy.listen((_) => second++);
      addTearDown(one.cancel);
      addTearDown(two.cancel);
      await pumpEventQueue();
      sink!.success(null);
      await pumpEventQueue();

      expect((first, second), (1, 1));
    },
  );

  test('${playback}_disposeReleasesThePlayer', () async {
    final video = await ready();
    video.dispose();
    await pumpEventQueue();
    await video.play();

    expect(platform.calls, contains('dispose'));
    expect(platform.calls, isNot(contains('play')));
  });
}
