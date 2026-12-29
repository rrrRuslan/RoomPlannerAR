import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../../support/intro_video.dart';
import '../../support/icon_font.dart';

typedef _Step = Future<void> Function(WidgetTester, IntroVideo);

Future<void> matches(String name) => expectLater(
  find.byType(MaterialApp),
  matchesGoldenFile('goldens/$name.png'),
);

Future<void> playing(WidgetTester tester, IntroVideo video) async {
  await video.play(tester);
  await video.wait(tester, 300);
}

void main() {
  setUpAll(loadIconFont);

  final states = <String, (bool, _Step)>{
    'loading': (true, (tester, video) async {}),
    'firstFrame': (
      true,
      (tester, video) async {
        video.videos.last.becomeReady();
        await video.wait(tester, 100);
      },
    ),
    'playing': (true, playing),
    'paused': (
      true,
      (tester, video) async {
        await playing(tester, video);
        await tester.tap(video.button('Pause'));
        await video.wait(tester, 300);
      },
    ),
    'buffering': (
      true,
      (tester, video) async {
        await video.play(tester);
        await video.wait(tester, 2500);
        video.videos.last.stalled = true;
        await video.wait(tester, 1100);
      },
    ),
    'ended': (
      true,
      (tester, video) async {
        await video.play(tester);
        video.videos.last.end();
        await video.wait(tester, 300);
      },
    ),
    'offline': (false, (tester, video) async {}),
    'error': (
      true,
      (tester, video) async {
        video.videos.last.fail();
        await video.wait(tester, 1100);
      },
    ),
  };
  for (final (suffix, mode) in [
    ('', ThemeMode.light),
    ('_dark', ThemeMode.dark),
  ]) {
    for (final MapEntry(key: name, value: (online, step)) in states.entries) {
      testWidgets('onboarding_golden_introVideo_$name$suffix', (tester) async {
        final video = IntroVideo(online: online);
        await video.pump(tester, themeMode: mode);
        await step(tester, video);
        await matches('introVideo_$name$suffix');
      });
    }
  }

  for (final (name, platform, scale) in [
    ('android', TargetPlatform.android, 2.0),
    ('ios', TargetPlatform.iOS, 3.1),
  ]) {
    for (final (state, online) in [('playing', true), ('offline', false)]) {
      testWidgets('onboarding_golden_introVideoLargestFont_${state}_$name', (
        tester,
      ) async {
        final video = IntroVideo(online: online);
        await video.pump(
          tester,
          platform: platform,
          textScale: scale,
          width: 320,
          height: 568,
        );
        if (online) await playing(tester, video);
        await matches('introVideo_largestFont_${state}_$name');
      });
    }
  }
}
