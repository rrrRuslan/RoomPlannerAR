import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../../support/guide_screens.dart';
import 'guide_player_test.dart';

Future<void> matches(String name) => expectLater(
  find.byType(MaterialApp),
  matchesGoldenFile('goldens/$name.png'),
);

typedef _Step = Future<void> Function(WidgetTester, GuideScreens);

Future<void> frame(WidgetTester tester, GuideScreens screens) async {
  screens.videos.last.becomeReady();
  await wait(tester, 100);
}

Future<void> playingWithControls(
  WidgetTester tester,
  GuideScreens screens,
) async {
  await play(tester, screens);
  await wait(tester, 300);
}

Future<void> paused(WidgetTester tester, GuideScreens screens) async {
  await playingWithControls(tester, screens);
  await press(tester, 'Pause');
  await wait(tester, 300);
}

Future<void> fullScreen(WidgetTester tester) async {
  await press(tester, 'Full screen');
  await wait(tester, 400);
}

/// Without it the icons are squares, and "play" looks like "pause".
Future<void> loadIcons() async {
  final file = File(
    '${Platform.environment['FLUTTER_ROOT']}/bin/cache/artifacts/'
    'material_fonts/MaterialIcons-Regular.otf',
  );
  final icons = FontLoader(Icons.play_arrow.fontFamily!)
    ..addFont(file.readAsBytes().then(ByteData.sublistView));
  await icons.load();
}

void main() {
  setUpAll(loadIcons);

  final states = <String, (bool, int, _Step)>{
    'player_start': (true, 0, frame),
    'player_playing': (true, 0, playingWithControls),
    'player_paused': (true, 1, paused),
    'player_buffering': (
      true,
      0,
      (tester, screens) async {
        await play(tester, screens);
        await wait(tester, 2500);
        screens.videos.last.stalled = true;
        await wait(tester, 1100);
      },
    ),
    'player_lastEnded': (
      true,
      2,
      (tester, screens) async {
        await play(tester, screens);
        await endVideo(tester, screens);
        await wait(tester, 300);
      },
    ),
    'player_offline': (false, 0, (tester, screens) async {}),
    'player_error': (
      true,
      0,
      (tester, screens) async {
        screens.videos.last.fail();
        await wait(tester, 1100);
      },
    ),
    'fullScreen_playing': (
      true,
      0,
      (tester, screens) async {
        await playingWithControls(tester, screens);
        await fullScreen(tester);
      },
    ),
    'fullScreen_paused': (
      true,
      0,
      (tester, screens) async {
        await paused(tester, screens);
        await fullScreen(tester);
      },
    ),
  };
  for (final (suffix, mode) in [
    ('', ThemeMode.light),
    ('_dark', ThemeMode.dark),
  ]) {
    for (final MapEntry(key: name, value: (online, topic, step))
        in states.entries) {
      // Black in both themes.
      if (mode == ThemeMode.dark && name.startsWith('fullScreen')) continue;
      testWidgets('userGuide_golden_$name$suffix', (tester) async {
        final screens = screensOf(online: online, themeMode: mode);
        await open(tester, screens, topic: topic);
        await step(tester, screens);
        await matches('$name$suffix');
      });
    }
  }

  testWidgets('userGuide_golden_player_wideVideo', (tester) async {
    final screens = screensOf()..videoAspectRatio = 16 / 9;
    await open(tester, screens);
    await playingWithControls(tester, screens);
    await matches('player_wideVideo');
  });

  testWidgets('userGuide_golden_player_playingIos', (tester) async {
    final screens = screensOf(platform: TargetPlatform.iOS);
    await open(tester, screens);
    await playingWithControls(tester, screens);
    await matches('player_playing_ios');
  });

  for (final (name, platform, scale) in [
    ('android', TargetPlatform.android, 2.0),
    ('ios', TargetPlatform.iOS, 3.1),
  ]) {
    for (final (state, online) in [('player', true), ('offline', false)]) {
      testWidgets('userGuide_golden_largestFont_${state}_$name', (
        tester,
      ) async {
        final screens = screensOf(platform: platform, online: online);
        await open(tester, screens, topic: 2, textScale: scale, width: 360);
        if (online) await paused(tester, screens);
        await matches('player_largestFont_${state}_$name');
      });
    }
    testWidgets('userGuide_golden_largestFont_fullScreen_$name', (
      tester,
    ) async {
      final screens = screensOf(platform: platform);
      await open(tester, screens, textScale: scale, width: 360);
      await paused(tester, screens);
      await fullScreen(tester);
      await matches('player_largestFont_fullScreen_$name');
    });
  }
}
