import 'dart:ui' show AppLifecycleState;

import 'package:fake_async/fake_async.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/app_lifecycle.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/video_device.dart';
import 'package:room_planner_ar/features/guide/data/plugin_guide_video.dart';
import 'package:room_planner_ar/features/guide/domain/guide.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_playback.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_args.dart';
import 'package:room_planner_ar/features/launch/data/launch_providers.dart';
import 'package:room_planner_ar/features/launch/presentation/update_gate.dart';

import '../../support/fake_connectivity.dart';
import '../../support/fake_guide_video.dart';

const playback = 'userGuide_guideVideoPlayback';
const advance = 'userGuide_guideVideoAdvancesToTheNextTopic';
const fullScreen = 'userGuide_guideFullScreenVideo';
const failures = 'userGuide_guideVideoLoadFailures';
const navigation = 'userGuide_guidePlayerNavigation';

class _Lifecycle extends AppLifecycle {
  @override
  AppLifecycleState build() => AppLifecycleState.resumed;

  void set(AppLifecycleState next) => state = next;
}

/// Set by the test to what the update gate would say.
final _blocked = NotifierProvider<_Blocked, bool>(_Blocked.new);

class _Blocked extends Notifier<bool> {
  @override
  bool build() => false;

  void set(bool next) => state = next;
}

const _seconds2 = Duration(seconds: 2);

GuidePlayerArgs args({int index = 0, int topics = 3}) => (
  topics: [
    for (var i = 0; i < topics; i++)
      GuideTopic(
        id: '$i',
        section: GuideSection.designs,
        title: 'Topic $i',
        videoUrl: Uri.parse('https://files.example/video$i'),
      ),
  ],
  index: index,
);

/// The player on virtual time, without a network or a platform.
class Player {
  Player(this.async, {bool online = true, int index = 0, int topics = 3})
    : source = FakeConnectivitySource(online: online),
      arguments = args(index: index, topics: topics) {
    container = ProviderContainer(
      overrides: [
        connectivitySourceProvider.overrideWithValue(source),
        appLifecycleProvider.overrideWith(() => lifecycle),
        sessionUpdateRequiredProvider.overrideWith(
          (ref) => ref.watch(_blocked),
        ),
        guideVideoFactoryProvider.overrideWithValue(videos.create),
        videoDeviceProvider.overrideWithValue(device),
        monotonicClockProvider.overrideWithValue(() => async.elapsed),
      ],
    );
    container.listen(isOnlineProvider, (_, _) {});
    async.flushMicrotasks();
    container.listen(guidePlayerProvider(arguments), (_, _) {});
    async.flushMicrotasks();
  }

  final FakeAsync async;
  final FakeConnectivitySource source;
  final GuidePlayerArgs arguments;
  final videos = FakeVideos();
  final device = FakeVideoDevice();
  final lifecycle = _Lifecycle();
  late final ProviderContainer container;

  GuidePlayerState get state => container.read(guidePlayerProvider(arguments));
  VideoPhase get phase => state.phase;
  GuidePlayer get player =>
      container.read(guidePlayerProvider(arguments).notifier);
  FakeGuideVideo get video => videos.last;

  void wait([Duration time = Duration.zero]) {
    async
      ..elapse(time)
      ..flushMicrotasks();
  }

  void online(bool online) {
    source.set(online: online);
    wait();
  }

  void background() {
    lifecycle.set(AppLifecycleState.paused);
    wait();
  }

  void foreground() {
    lifecycle.set(AppLifecycleState.resumed);
    wait();
  }

  void blocked(bool value) {
    container.read(_blocked.notifier).set(value);
    wait();
  }

  /// The first frame and the pause of two seconds.
  void playing() {
    video.becomeReady();
    wait(_seconds2);
    expect(phase, VideoPhase.playing);
  }

  void at(int seconds) {
    video.emit(position: Duration(seconds: seconds));
    wait();
  }

  void end() {
    video.end();
    wait();
  }

  void close() => container.dispose();
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  void run(
    String name,
    void Function(Player p) body, {
    bool online = true,
    int index = 0,
    int topics = 3,
  }) => test(name, () {
    fakeAsync((async) {
      final p = Player(async, online: online, index: index, topics: topics);
      body(p);
      p.close();
    });
  });

  group('playback', () {
    run('${playback}_autoplayOfTheCurrentTopic', (p) {
      p.video.becomeReady();
      p.wait(const Duration(milliseconds: 1999));
      expect(p.phase, VideoPhase.loading);
      expect(p.state.hasFrame, isTrue);
      expect(p.state.controlsVisible, isFalse);

      p.wait(const Duration(milliseconds: 1));
      expect(p.phase, VideoPhase.playing);
      expect(p.state.controlsVisible, isTrue);
      p.wait(_seconds2);
      expect(p.state.controlsVisible, isFalse);
      expect(p.video.url, Uri.parse('https://files.example/video0'));
    });

    run('${playback}_theFrameArrivesAfterTheTwoSeconds', (p) {
      p.wait(const Duration(seconds: 5));
      expect(p.phase, VideoPhase.loading);
      p.video.becomeReady();
      p.wait();
      expect(p.phase, VideoPhase.playing);
    });

    run('${playback}_playDuringTheTwoSecondsStartsAtOnce', (p) {
      p.video.becomeReady();
      p.player.toggleControls();
      p.player.play();
      expect(p.phase, VideoPhase.playing);
    });

    run('${playback}_pauseAndResume', (p) {
      p.playing();
      p.at(12);
      p.player.pause();
      p.wait(const Duration(seconds: 30));
      expect(p.phase, VideoPhase.paused);
      expect(p.state.controlsVisible, isTrue);

      p.player.play();
      expect(p.phase, VideoPhase.playing);
      expect(p.video.value.position, const Duration(seconds: 12));
      expect(p.videos.made, hasLength(1));
    });

    run('${playback}_switchingTopicsResetsThePreviousVideo', (p) {
      p.playing();
      p.at(12);
      final first = p.video;

      p.player.setCurrent(1);
      p.wait();
      expect(first.disposed, isTrue);
      expect(p.video.url, Uri.parse('https://files.example/video1'));
      p.video.becomeReady();
      p.wait(_seconds2);
      expect(p.phase, VideoPhase.playing);

      p.player.setCurrent(0);
      p.wait();
      expect(p.video.value.position, Duration.zero);
      expect(p.video, isNot(same(first)));
    });

    run('${playback}_appGoesToBackground', (p) {
      p.playing();
      p.at(12);
      p.background();
      expect(p.video.calls.last, 'pause');
      p.wait(const Duration(minutes: 1));
      p.foreground();

      expect(p.phase, VideoPhase.paused);
      expect(p.state.controlsVisible, isTrue);
      expect(p.video.value.position, const Duration(seconds: 12));
      expect(p.videos.made, hasLength(1));
    });

    run('${playback}_backgroundBeforeTheStartCancelsIt', (p) {
      p.video.becomeReady();
      p.background();
      p.foreground();
      p.wait(const Duration(seconds: 30));
      expect(p.phase, VideoPhase.paused);
      expect(p.video.calls, isNot(contains('play')));
    });

    run('${playback}_noPlaybackUnderTheUpdateScreen', (p) {
      p.playing();
      p.blocked(true);
      expect(p.phase, VideoPhase.paused);
      expect(p.video.value.playing, isFalse);
      p.blocked(false);
      p.wait(const Duration(seconds: 30));
      expect(p.phase, VideoPhase.paused);
    });

    run('${playback}_anInterruptionPausesForGood', (p) {
      p.playing();
      // A call: the platform stops the player and may resume it later.
      p.video.emit(playing: false);
      p.wait(videoInterruptionWait);

      expect(p.phase, VideoPhase.paused);
      expect(p.video.calls.last, 'pause');
    });

    run('${playback}_aMomentWithoutPlayingIsNoInterruption', (p) {
      p.playing();
      p.video.emit(playing: false);
      p.video.emit(buffering: true);
      p.wait(videoInterruptionWait);
      p.video.emit(playing: true, buffering: false);
      p.wait(videoInterruptionWait);
      expect(p.phase, VideoPhase.playing);
    });

    run('${playback}_unpluggedHeadphonesPause', (p) {
      p.playing();
      p.device.unplug();
      expect(p.phase, VideoPhase.paused);
      expect(p.video.calls.last, 'pause');
    });

    run('${playback}_theScreenStaysOnOnlyWhilePlaying', (p) {
      expect(p.device.screenOn, isFalse);
      p.playing();
      expect(p.device.screenOn, isTrue);
      p.player.pause();
      p.wait();
      expect(p.device.screenOn, isFalse);
      p.player.play();
      p.wait();
      p.end();
      expect(p.device.screenOn, isFalse);
    });

    run('${playback}_leavingThePlayerStopsTheVideo', (p) {
      p.playing();
      final video = p.video;
      p.close();
      p.wait();
      expect(video.disposed, isTrue);
      expect(p.device.screenOn, isFalse);
    });

    run('${playback}_slowNetwork', (p) {
      p.playing();
      p.video.emit(buffering: true);
      p.wait(const Duration(seconds: 14));
      expect(p.state.buffering, isTrue);
      p.video.emit(buffering: false);
      p.wait(const Duration(seconds: 30));
      expect(p.phase, VideoPhase.playing);
      expect(p.state.buffering, isFalse);
    });

    run('${playback}_controlsStayWhileTheSeekBarIsHeld', (p) {
      p.playing();
      p.player.holdControls(true);
      p.wait(const Duration(seconds: 10));
      expect(p.state.controlsVisible, isTrue);
      p.player.holdControls(false);
      p.wait(_seconds2);
      expect(p.state.controlsVisible, isFalse);
    });
  });

  group('advance', () {
    run('${advance}_autoAdvance', (p) {
      p.playing();
      p.end();
      expect(p.phase, VideoPhase.ended);
      expect(p.state.controlsVisible, isTrue);
      p.wait(const Duration(milliseconds: 1999));
      expect(p.state.advanceTo, isNull);
      p.wait(const Duration(milliseconds: 1));
      expect(p.state.advanceTo, 1);

      p.player.setCurrent(1);
      p.wait();
      p.video.becomeReady();
      p.wait(_seconds2);
      expect(p.phase, VideoPhase.playing);
      expect(p.state.advanceTo, isNull);
    });

    run('${advance}_lastTopicEnds', (p) {
      p.playing();
      p.end();
      p.wait(const Duration(seconds: 30));
      expect(p.phase, VideoPhase.ended);
      expect(p.state.advanceTo, isNull);

      p.player.play();
      p.wait();
      expect(p.phase, VideoPhase.playing);
      expect(p.video.calls, containsAllInOrder(['seek 0', 'play']));
    }, index: 2);

    run('${advance}_userSwitchesDuringTheDelay', (p) {
      p.playing();
      p.end();
      p.wait(const Duration(seconds: 1));
      p.player.setCurrent(2);
      p.wait(const Duration(seconds: 5));
      expect(p.state.advanceTo, isNull);
      expect(p.state.index, 2);
    });

    run('${advance}_aFailureAfterTheEndDoesNotStopIt', (p) {
      p.playing();
      p.end();
      p.video.fail();
      expect(p.phase, VideoPhase.ended);
      p.wait(_seconds2);
      expect(p.state.advanceTo, 1);

      p.player.play();
      p.video.becomeReady();
      p.wait();
      expect(p.video.value.position, Duration.zero);
      expect(p.phase, VideoPhase.playing);
    });

    run('${advance}_playAgainCancelsIt', (p) {
      p.playing();
      p.end();
      p.player.play();
      p.wait(const Duration(seconds: 5));
      expect(p.state.advanceTo, isNull);
      expect(p.phase, VideoPhase.playing);
    });

    // Full screen is the same player: these are its two ends in a row.
    run('${fullScreen}_playAfterTheLastEndAndASecondEnd', (p) {
      p.playing();
      p.end();
      p.player.play();
      p.wait();
      expect(p.phase, VideoPhase.playing);
      expect(p.device.screenOn, isTrue);

      // The limit for data still works.
      p.video.emit(buffering: true);
      p.wait(videoTimeout);
      expect(p.phase, VideoPhase.error);
    }, index: 2);

    run('${fullScreen}_theSecondEndEndsToo', (p) {
      p.playing();
      p.end();
      p.player.play();
      p.wait();
      p.at(20);
      p.end();
      expect(p.phase, VideoPhase.ended);
      expect(p.device.screenOn, isFalse);
    }, index: 2);

    run('${fullScreen}_playAtTheEndAfterASeekStartsAgain', (p) {
      p.playing();
      p.player.pause();
      p.player.seek(videoLength);
      p.wait();
      expect(p.phase, VideoPhase.paused);
      p.player.play();
      p.wait();
      expect(p.phase, VideoPhase.playing);
      expect(p.video.value.position, Duration.zero);
    });
  });

  group('failures', () {
    run('${failures}_openAVideoOffline', (p) {
      expect(p.phase, VideoPhase.offline);
      expect(p.videos.made, isEmpty);
      p.player.setCurrent(1);
      p.wait();
      expect(p.phase, VideoPhase.offline);
      expect(p.videos.made, isEmpty);
    }, online: false);

    run('${failures}_serverErrorOrMissingVideo', (p) {
      p.video.fail();
      expect(p.phase, VideoPhase.loading);
      p.wait(videoFailureWait);
      expect(p.phase, VideoPhase.error);

      p.player.setCurrent(1);
      p.wait();
      expect(p.phase, VideoPhase.loading);
    });

    // `getAsset`: 404, 429 and 503 of a video are not repeated by the app.
    run('${failures}_aRefusedVideoIsNotRequestedAgainByItself', (p) {
      p.video.fail();
      p.wait(videoFailureWait);
      p.wait(const Duration(minutes: 5));
      p.online(false);
      p.online(true);
      p.background();
      p.foreground();
      expect(p.phase, VideoPhase.error);
      expect(p.videos.made, hasLength(1));
    });

    run('${failures}_aFailureWhoseCauseIsALateLostConnection', (p) {
      p.video.fail();
      p.online(false);
      p.wait(videoFailureWait);
      expect(p.phase, VideoPhase.offline);
    });

    run('${failures}_startTimeout', (p) {
      p.wait(const Duration(milliseconds: 14999));
      expect(p.phase, VideoPhase.loading);
      p.wait(const Duration(milliseconds: 1));
      expect(p.phase, VideoPhase.error);
      expect(p.video.disposed, isTrue);
    });

    run('${failures}_theStartLimitCountsOnlyInTheForeground', (p) {
      p.wait(const Duration(seconds: 10));
      p.background();
      p.wait(const Duration(minutes: 3));
      p.foreground();
      p.wait(const Duration(seconds: 4));
      expect(p.phase, VideoPhase.paused);
      p.wait(const Duration(seconds: 1));
      expect(p.phase, VideoPhase.error);
    });

    run('${failures}_noDataInTheMiddleFor15Seconds', (p) {
      p.playing();
      p.video.emit(buffering: true);
      p.wait(const Duration(seconds: 10));
      // Still moving: the limit starts over.
      p.at(5);
      p.wait(const Duration(seconds: 14));
      expect(p.phase, VideoPhase.playing);
      p.wait(const Duration(seconds: 1));
      expect(p.phase, VideoPhase.error);
    });

    run('${failures}_connectionLostDuringPlayback', (p) {
      p.playing();
      p.at(10);
      p.online(false);
      p.wait(const Duration(seconds: 5));
      // What is loaded plays on.
      expect(p.phase, VideoPhase.playing);
      p.at(15);
      p.video.emit(buffering: true);
      p.wait(videoOfflineGrace);
      expect(p.phase, VideoPhase.offline);

      p.online(true);
      p.video.becomeReady();
      p.wait();
      expect(p.phase, VideoPhase.playing);
      expect(p.video.calls, containsAllInOrder(['seek 15', 'play']));
      expect(p.videos.made, hasLength(2));
    });

    run('${failures}_aSeekWithoutAConnectionWithinWhatIsLoaded', (p) {
      p.playing();
      p.online(false);
      p.player.seek(const Duration(seconds: 3));
      p.video.emit(buffering: true);
      p.wait(const Duration(milliseconds: 300));
      p.video.emit(buffering: false);
      p.wait(const Duration(seconds: 30));
      expect(p.phase, VideoPhase.playing);
    });

    run('${failures}_connectionLostBeforeTheFirstFrame', (p) {
      p.online(false);
      expect(p.phase, VideoPhase.offline);
    });

    run('${failures}_retrySucceeds', (p) {
      p.wait(videoTimeout);
      p.player.retry();
      expect(p.phase, VideoPhase.loading);
      p.video.becomeReady();
      p.wait();
      expect(p.phase, VideoPhase.playing);
    });

    run('${failures}_retryOfflineShowsAHint', (p) {
      p.player.retry();
      expect(p.phase, VideoPhase.offline);
      expect(p.state.stillOffline, isTrue);
      expect(p.videos.made, isEmpty);
    }, online: false);

    run('${failures}_connectionRestoredStartsTheVideoOnce', (p) {
      p.online(true);
      expect(p.videos.made, hasLength(1));
      p.video.becomeReady();
      p.wait();
      expect(p.phase, VideoPhase.playing);
      p.online(false);
      p.online(true);
      expect(p.videos.made, hasLength(1));
    }, online: false);

    run('${failures}_connectionRestoredButTheAttemptFails', (p) {
      p.online(true);
      p.video.fail();
      p.wait(videoFailureWait);
      expect(p.phase, VideoPhase.error);
      expect(p.videos.made, hasLength(1));
    }, online: false);

    run('${failures}_connectionRestoredInTheBackground', (p) {
      p.background();
      p.online(true);
      expect(p.videos.made, isEmpty);
      p.foreground();
      expect(p.videos.made, hasLength(1));
    }, online: false);

    run('${failures}_aFailureInTheBackgroundLeavesItPaused', (p) {
      p.playing();
      p.at(12);
      p.background();
      p.video.fail();
      p.wait(const Duration(minutes: 1));
      p.foreground();
      expect(p.phase, VideoPhase.paused);
      expect(p.videos.made, hasLength(1));

      p.player.play();
      p.video.becomeReady();
      p.wait();
      expect(p.phase, VideoPhase.playing);
      expect(p.video.calls, containsAllInOrder(['seek 12', 'play']));
    });

    run('${failures}_aFailureReportedAfterTheReturnLeavesItPausedToo', (p) {
      p.background();
      p.foreground();
      p.video.fail();
      p.wait(videoFailureWait);
      expect(p.phase, VideoPhase.paused);
    });

    run('${failures}_aRefusalAfterPlayIsAnError', (p) {
      p.playing();
      p.background();
      p.video.fail();
      p.foreground();
      p.player.play();
      p.video.fail();
      p.wait(videoFailureWait);
      expect(p.phase, VideoPhase.error);
    });

    run('${navigation}_navigationOffline', (p) {
      p.player.setCurrent(2);
      p.wait();
      expect(p.state.index, 2);
      expect(p.phase, VideoPhase.offline);
    }, online: false);
  });
}
