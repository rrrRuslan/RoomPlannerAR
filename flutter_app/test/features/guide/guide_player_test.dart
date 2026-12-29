import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_full_screen.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_screen.dart';

import '../../support/guide_screens.dart';

const playback = 'userGuide_guideVideoPlayback';
const advance = 'userGuide_guideVideoAdvancesToTheNextTopic';
const fullScreen = 'userGuide_guideFullScreenVideo';
const failures = 'userGuide_guideVideoLoadFailures';
const navigation = 'userGuide_guidePlayerNavigation';
const accessible = 'userGuide_guideScreensAreAccessible';

const titles = [
  'Creating the First Session',
  'Save, Manage & Export PDF',
  'Model Categories Menu Operations',
];

GuideScreens screensOf({
  bool online = true,
  TargetPlatform platform = TargetPlatform.android,
  int topics = 3,
  ThemeMode themeMode = ThemeMode.light,
}) => GuideScreens(
  themeMode: themeMode,
  platform: platform,
  online: online,
  snapshot: guideSnapshot([
    for (var i = 0; i < topics; i++) topicJson(i + 1, 'designs', titles[i]),
  ]),
);

Future<void> wait(WidgetTester tester, [int milliseconds = 400]) async {
  await tester.pump();
  await tester.pump(Duration(milliseconds: milliseconds));
  await tester.pump();
}

Future<void> open(
  WidgetTester tester,
  GuideScreens screens, {
  int topic = 0,
  double textScale = 1,
  double width = 390,
  double height = 844,
}) async {
  await screens.pump(
    tester,
    textScale: textScale,
    width: width,
    height: height,
  );
  await tester.ensureVisible(find.text(titles[topic]));
  await tester.tap(find.text(titles[topic]), warnIfMissed: false);
  await wait(tester);
  await wait(tester);
}

/// The first frame and the two seconds.
Future<void> play(WidgetTester tester, GuideScreens screens) async {
  screens.videos.last.becomeReady();
  await wait(tester, 2000);
}

/// A tap on the video above its centre button.
Future<void> tapVideo(WidgetTester tester, {double dy = 150}) async {
  await tester.tapAt(Offset(195, dy));
  await wait(tester, 200);
}

/// Ends the current video and waits for the next page.
Future<void> endVideo(WidgetTester tester, GuideScreens screens) async {
  screens.videos.last.end();
  await wait(tester, 200);
}

bool shown(String label) =>
    find.bySemanticsLabel(label).hitTestable().evaluate().isNotEmpty;

Finder button(String label) => find.byWidgetPredicate(
  (w) => w is Semantics && w.properties.label == label,
);

Future<void> press(WidgetTester tester, String label) async {
  await tester.tap(button(label).last);
  await wait(tester);
}

VoidCallback? actionOf(WidgetTester tester, String label) =>
    tester.widget<Semantics>(button(label).last).properties.onTap;

/// Ids of the nodes a screen reader was moved to.
List<int> focusEvents(WidgetTester tester) {
  final focused = <int>[];
  final messenger = tester.binding.defaultBinaryMessenger;
  messenger.setMockDecodedMessageHandler<Object?>(
    SystemChannels.accessibility,
    (message) async {
      if (message case {'type': 'focus', 'nodeId': final int node}) {
        focused.add(node);
      }
      return null;
    },
  );
  addTearDown(
    () => messenger.setMockDecodedMessageHandler<Object?>(
      SystemChannels.accessibility,
      null,
    ),
  );
  return focused;
}

List<String> spoken(WidgetTester tester) {
  final said = <String>[];
  final messenger = tester.binding.defaultBinaryMessenger;
  messenger.setMockDecodedMessageHandler<Object?>(
    SystemChannels.accessibility,
    (message) async {
      if (message case {
        'type': 'announce',
        'data': final Map<Object?, Object?> data,
      }) {
        said.add(data['message']! as String);
      }
      return null;
    },
  );
  addTearDown(
    () => messenger.setMockDecodedMessageHandler<Object?>(
      SystemChannels.accessibility,
      null,
    ),
  );
  return said;
}

void main() {
  testWidgets('${navigation}_openATopic', (tester) async {
    await open(tester, screensOf(), topic: 1);

    expect(find.text('Designs'), findsOneWidget);
    expect(find.text(titles[1]), findsOneWidget);
    expect(find.text('2 of 3'), findsOneWidget);
    expect(actionOf(tester, 'Previous topic'), isNotNull);
    expect(actionOf(tester, 'Next topic'), isNotNull);
  });

  testWidgets('${navigation}_firstAndLastTopic', (tester) async {
    await open(tester, screensOf());
    expect(actionOf(tester, 'Previous topic'), isNull);

    await press(tester, 'Next topic');
    await press(tester, 'Next topic');

    expect(find.text('3 of 3'), findsOneWidget);
    expect(actionOf(tester, 'Next topic'), isNull);
    expect(actionOf(tester, 'Previous topic'), isNotNull);
  });

  testWidgets('${navigation}_swipeToTheNextTopic', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    final said = spoken(tester);

    await tester.fling(find.byType(PageView), const Offset(-300, 0), 800);
    await tester
        .pumpAndSettle(
          const Duration(milliseconds: 100),
          EnginePhase.sendSemanticsUpdate,
          const Duration(seconds: 1),
        )
        .catchError((Object _) => 0);

    expect(find.text('2 of 3'), findsOneWidget);
    expect(screens.videos.made, hasLength(2));
    expect(screens.videos.made.first.disposed, isTrue);
    expect(said, ['${titles[1]}, 2 of 3']);
  });

  testWidgets('${navigation}_aCancelledSwipeChangesNothing', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);

    await tester.drag(find.byType(PageView), const Offset(-60, 0));
    await wait(tester, 500);
    await wait(tester, 500);

    expect(find.text('1 of 3'), findsOneWidget);
    expect(screens.videos.made, hasLength(1));
    expect(screens.videos.last.value.playing, isTrue);
  });

  testWidgets('${navigation}_backToTheMenu', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);

    await tester.binding.handlePopRoute();
    await tester.pump();
    // Silent before the closing animation is over.
    expect(screens.videos.last.calls.last, 'pause');
    await wait(tester);
    await wait(tester);

    expect(find.byType(GuidePlayerScreen), findsNothing);
    expect(screens.videos.last.disposed, isTrue);
  });

  testWidgets('${navigation}_navigationOffline', (tester) async {
    final screens = screensOf(online: false);
    await open(tester, screens);
    expect(find.text('No internet connection'), findsOneWidget);
    expect(find.text(titles[0]), findsOneWidget);

    await press(tester, 'Next topic');

    expect(find.text('2 of 3'), findsOneWidget);
    expect(find.text('No internet connection'), findsOneWidget);
    expect(screens.videos.made, isEmpty);
  });

  testWidgets('${playback}_autoplayOfTheCurrentTopic', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    expect(find.byType(CircularProgressIndicator), findsOneWidget);

    screens.videos.last.becomeReady();
    await wait(tester, 100);
    // The still first frame, no buttons yet.
    expect(find.byType(CircularProgressIndicator), findsNothing);
    expect(shown('Pause'), isFalse);
    expect(screens.videos.last.calls, isNot(contains('play')));

    await wait(tester, 2000);
    expect(screens.videos.last.calls, contains('play'));
    await wait(tester, 2000);
    await wait(tester, 200);
    expect(button('Pause').hitTestable(), findsNothing);
  });

  testWidgets('${playback}_pauseAndResume', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);
    await wait(tester, 2500);

    await tapVideo(tester);
    await press(tester, 'Pause');
    expect(screens.videos.last.value.playing, isFalse);
    await wait(tester, 5000);
    // Paused: the controls stay.
    await press(tester, 'Play');
    expect(screens.videos.last.value.playing, isTrue);
  });

  testWidgets('${playback}_appGoesToBackground', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);
    await wait(tester, 2500);

    for (final state in [
      AppLifecycleState.inactive,
      AppLifecycleState.hidden,
      AppLifecycleState.paused,
      AppLifecycleState.hidden,
      AppLifecycleState.inactive,
      AppLifecycleState.resumed,
    ]) {
      tester.binding.handleAppLifecycleStateChanged(state);
      await tester.pump();
    }
    await wait(tester, 3000);

    expect(screens.videos.last.value.playing, isFalse);
    expect(button('Play').hitTestable(), findsOneWidget);
  });

  for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
    testWidgets(
      '${accessible}_controlsStayWithAScreenReader_${platform.name}',
      (tester) async {
        tester.platformDispatcher.accessibilityFeaturesTestValue =
            const FakeAccessibilityFeatures(accessibleNavigation: true);
        addTearDown(
          tester.platformDispatcher.clearAccessibilityFeaturesTestValue,
        );
        final screens = screensOf(platform: platform);
        await open(tester, screens);
        screens.videos.last.becomeReady();
        await wait(tester, 100);
        // Without a tap on the video.
        expect(button('Play').hitTestable(), findsOneWidget);
        await wait(tester, 2000);
        await wait(tester, 5000);

        expect(button('Pause').hitTestable(), findsOneWidget);
        expect(button('Full screen').hitTestable(), findsOneWidget);
      },
    );
  }

  testWidgets('${accessible}_controlsStayWithAKeyboard', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);

    await tester.sendKeyEvent(LogicalKeyboardKey.tab);
    await wait(tester, 5000);

    expect(button('Pause').hitTestable(), findsOneWidget);
    // A touch: the keyboard is no longer in use.
    await tester.tap(find.text(titles[0]));
    await wait(tester, 200);
    expect(button('Pause').hitTestable(), findsNothing);
  });

  testWidgets('${playback}_volumeButtonsDoNotPinTheControls', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);

    await tester.sendKeyEvent(LogicalKeyboardKey.audioVolumeUp);
    await tester.sendKeyEvent(LogicalKeyboardKey.audioVolumeDown);
    await wait(tester, 2500);
    await wait(tester, 200);

    expect(button('Pause').hitTestable(), findsNothing);
  });

  testWidgets('${fullScreen}_notOfferedAfterTheEndOfATopicWithANextOne', (
    tester,
  ) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);
    await endVideo(tester, screens);

    expect(button('Play again').hitTestable(), findsOneWidget);
    expect(button('Full screen'), findsNothing);
  });

  testWidgets('${advance}_backCancelsItWhileThePlayerCloses', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);
    await endVideo(tester, screens);
    await tester.pump(const Duration(milliseconds: 1700));
    final pages = tester.widget<PageView>(find.byType(PageView)).controller!;

    await tester.binding.handlePopRoute();
    await tester.pump();
    // The two seconds are over while the player is still closing.
    await tester.pump(const Duration(milliseconds: 150));
    await tester.pump(const Duration(milliseconds: 100));

    expect(pages.page, 0);
    await wait(tester);
    await wait(tester);
  });

  testWidgets('${accessible}_screenReaderOrder', (tester) async {
    final semantics = tester.ensureSemantics();
    final screens = screensOf();
    await open(tester, screens, topic: 1);
    await play(tester, screens);
    await wait(tester, 200);

    final expected = [
      titles[1],
      '2 of 3',
      'Video: ${titles[1]}',
      'Pause',
      'Full screen',
      'Previous topic',
      'Next topic',
    ];
    final order = [
      for (final node in tester.semantics.simulatedAccessibilityTraversal())
        if (expected.contains(node.label)) node.label,
    ];
    expect(order, expected);
    semantics.dispose();
  });

  testWidgets('${navigation}_screenReaderOrderOfAVideoThatFailed', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final screens = screensOf();
    await open(tester, screens, topic: 1);
    screens.videos.last.fail();
    await wait(tester, 1000);

    final expected = [
      titles[1],
      '2 of 3',
      'Something went wrong',
      'Please try again.',
      'Retry',
      'Previous topic',
      'Next topic',
    ];
    final order = [
      for (final node in tester.semantics.simulatedAccessibilityTraversal())
        if (expected.contains(node.label)) node.label,
    ];
    expect(order, expected);
    semantics.dispose();
  });

  testWidgets('${advance}_autoAdvance', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);

    await endVideo(tester, screens);
    expect(button('Play again').hitTestable(), findsOneWidget);
    await wait(tester, 2000);
    await wait(tester, 400);

    expect(find.text('2 of 3'), findsOneWidget);
    await play(tester, screens);
    expect(screens.videos.last.value.playing, isTrue);
  });

  testWidgets('${advance}_aTouchWhileThePageTurnsDoesNotStopIt', (
    tester,
  ) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);
    await endVideo(tester, screens);
    await tester.pump(const Duration(milliseconds: 1800));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 50));
    // The page has hardly moved: the finger takes it back.
    final finger = await tester.startGesture(const Offset(195, 300));
    await tester.pump(const Duration(seconds: 1));
    await finger.up();
    for (var i = 0; i < 4; i++) {
      await wait(tester, 400);
    }

    expect(find.text('2 of 3'), findsOneWidget);
    expect(screens.videos.made, hasLength(2));
  });

  testWidgets('${advance}_reducedMotionChangesWithoutSliding', (tester) async {
    tester.platformDispatcher.accessibilityFeaturesTestValue =
        const FakeAccessibilityFeatures(disableAnimations: true);
    addTearDown(tester.platformDispatcher.clearAccessibilityFeaturesTestValue);
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);
    await endVideo(tester, screens);

    await wait(tester, 2000);
    await wait(tester, 200);

    expect(find.text('2 of 3'), findsOneWidget);
    expect(screens.videos.made, hasLength(2));
  });

  for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
    testWidgets('${fullScreen}_enterAndExit_${platform.name}', (tester) async {
      final screens = screensOf(platform: platform);
      await open(tester, screens);
      await play(tester, screens);

      await press(tester, 'Full screen');
      expect(find.byType(GuideFullScreen), findsOneWidget);
      final video = screens.videos.last;
      await tester.tap(find.byType(Slider));
      await wait(tester);
      final at = video.value.position;
      expect(at, greaterThan(const Duration(seconds: 10)));
      await press(tester, 'Close');

      expect(find.byType(GuideFullScreen), findsNothing);
      expect(video.value.playing, isTrue);
      expect(video.value.position, greaterThanOrEqualTo(at));
      expect(screens.videos.made, hasLength(1));
    });
  }

  testWidgets('${fullScreen}_pausedStaysPaused', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);
    await press(tester, 'Full screen');

    await press(tester, 'Pause');
    await press(tester, 'Close');

    expect(screens.videos.last.value.playing, isFalse);
    expect(button('Play').hitTestable(), findsOneWidget);
  });

  testWidgets('${fullScreen}_androidBackInFullScreen', (tester) async {
    final screens = screensOf();
    await open(tester, screens, topic: 1);
    await play(tester, screens);
    await press(tester, 'Full screen');

    await tester.binding.handlePopRoute();
    await wait(tester);
    await wait(tester);

    expect(find.byType(GuideFullScreen), findsNothing);
    expect(find.text('2 of 3'), findsOneWidget);
    expect(screens.videos.last.value.playing, isTrue);
  });

  testWidgets('${fullScreen}_iosSwipeDownCloses', (tester) async {
    final screens = screensOf(platform: TargetPlatform.iOS);
    await open(tester, screens);
    await play(tester, screens);
    await press(tester, 'Full screen');

    // A short slow pull goes back.
    await tester.timedDrag(
      find.byType(GuideFullScreen),
      const Offset(0, 100),
      const Duration(seconds: 1),
    );
    await wait(tester);
    expect(find.byType(GuideFullScreen), findsOneWidget);
    await tester.timedDrag(
      find.byType(GuideFullScreen),
      const Offset(0, 500),
      const Duration(seconds: 1),
    );
    await wait(tester);
    await wait(tester);

    expect(find.byType(GuideFullScreen), findsNothing);
  });

  testWidgets('${fullScreen}_videoEndsInFullScreen', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);
    await press(tester, 'Full screen');

    await endVideo(tester, screens);
    await wait(tester);

    expect(find.byType(GuideFullScreen), findsNothing);
    // The window shows the last frame.
    expect(find.byType(AspectRatio), findsOneWidget);
    expect(screens.videos.last.disposed, isFalse);
    await wait(tester, 2000);
    await wait(tester, 400);
    expect(find.text('2 of 3'), findsOneWidget);
  });

  testWidgets('${fullScreen}_playOnTheEndedLastTopicAndTheSecondEnd', (
    tester,
  ) async {
    final screens = screensOf(topics: 1);
    await open(tester, screens);
    await play(tester, screens);
    await endVideo(tester, screens);

    await press(tester, 'Full screen');
    expect(find.byType(GuideFullScreen), findsOneWidget);
    await press(tester, 'Play again');
    expect(screens.videos.last.value.playing, isTrue);
    expect(screens.device.screenOn, isTrue);
    expect(find.byType(GuideFullScreen), findsOneWidget);

    await endVideo(tester, screens);
    await wait(tester);
    expect(find.byType(GuideFullScreen), findsNothing);
    expect(screens.device.screenOn, isFalse);
  });

  testWidgets('${fullScreen}_connectionLostInFullScreen', (tester) async {
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);
    await press(tester, 'Full screen');

    screens.source.set(online: false);
    await wait(tester);
    screens.videos.last.stalled = true;
    await wait(tester, 1000);
    await wait(tester);

    expect(find.byType(GuideFullScreen), findsNothing);
    expect(find.text('No internet connection'), findsWidgets);
    expect(find.text('Retry'), findsOneWidget);
  });

  testWidgets('${failures}_openAVideoOffline', (tester) async {
    final semantics = tester.ensureSemantics();
    final screens = screensOf(online: false);
    await open(tester, screens);

    expect(find.text('No internet connection'), findsOneWidget);
    expect(find.byType(CircularProgressIndicator), findsNothing);
    expect(button('Play'), findsNothing);
    await tester.tap(find.text('Retry'));
    await wait(tester);
    expect(find.textContaining('Still no internet connection'), findsOneWidget);
    semantics.dispose();
  });

  testWidgets('${failures}_serverErrorThenRetry', (tester) async {
    final screens = screensOf(platform: TargetPlatform.iOS);
    await open(tester, screens);
    final said = spoken(tester);
    screens.videos.last.fail();
    await wait(tester, 1000);
    expect(find.text('Something went wrong'), findsOneWidget);
    expect(said, ['Something went wrong']);

    await tester.tap(find.text('Retry'));
    await wait(tester);
    await play(tester, screens);

    expect(screens.videos.made, hasLength(2));
    expect(screens.videos.last.value.playing, isTrue);
  });

  testWidgets('${accessible}_iosVoiceOverInThePlayer', (tester) async {
    await playerLabels(tester, TargetPlatform.iOS);
  });

  testWidgets('${accessible}_androidTalkBackInThePlayer', (tester) async {
    await playerLabels(tester, TargetPlatform.android);
  });

  testWidgets('${accessible}_focusReturnsToFullScreen', (tester) async {
    tester.platformDispatcher.accessibilityFeaturesTestValue =
        const FakeAccessibilityFeatures(accessibleNavigation: true);
    addTearDown(tester.platformDispatcher.clearAccessibilityFeaturesTestValue);
    final semantics = tester.ensureSemantics();
    final focused = focusEvents(tester);
    final screens = screensOf();
    await open(tester, screens);
    await play(tester, screens);
    await press(tester, 'Full screen');

    await press(tester, 'Close');
    await wait(tester);

    expect(
      focused.last,
      tester.getSemantics(find.bySemanticsLabel('Full screen')).id,
    );
    semantics.dispose();
  });

  testWidgets('${accessible}_focusReturnsToTheCurrentTopic', (tester) async {
    final semantics = tester.ensureSemantics();
    final focused = focusEvents(tester);
    await open(tester, screensOf());
    await press(tester, 'Next topic');

    await tester.binding.handlePopRoute();
    await wait(tester);
    await wait(tester);

    expect(focused.last, tester.getSemantics(find.text(titles[1])).id);
    semantics.dispose();
  });

  for (final (platform, scale) in [
    (TargetPlatform.android, 2.0),
    (TargetPlatform.iOS, 3.1),
  ]) {
    for (final online in [true, false]) {
      testWidgets('${accessible}_largestFontInThePlayer_${platform.name}'
          '${online ? '' : 'Offline'}', (tester) async {
        final screens = screensOf(platform: platform, online: online);
        await open(
          tester,
          screens,
          topic: 2,
          textScale: scale,
          width: 360,
          height: 640,
        );

        final title = tester.renderObject<RenderParagraph>(
          find.descendant(
            of: find.text(titles[2]),
            matching: find.byType(RichText),
          ),
        );
        expect(title.didExceedMaxLines, isFalse);
        expect(button('Previous topic').hitTestable(), findsOneWidget);
        expect(button('Next topic').hitTestable(), findsOneWidget);
        final back = platform == TargetPlatform.iOS
            ? find.text('Back')
            : find.byTooltip('Back');
        expect(back.hitTestable(), findsOneWidget);
        if (!online) {
          await tester.ensureVisible(find.text('Retry'));
          await wait(tester);
          expect(find.text('Retry').hitTestable(), findsOneWidget);
        }
        expect(tester.takeException(), isNull);
      });
    }
  }
}

/// Title, position and every action of the player have their words.
Future<void> playerLabels(WidgetTester tester, TargetPlatform platform) async {
  final semantics = tester.ensureSemantics();
  final screens = screensOf(platform: platform);
  await open(tester, screens, topic: 1);
  screens.videos.last.becomeReady();
  await wait(tester, 100);
  expect(find.bySemanticsLabel('Video: ${titles[1]}'), findsOneWidget);
  await wait(tester, 2000);
  await wait(tester, 200);

  expect(find.bySemanticsLabel(titles[1]), findsOneWidget);
  expect(find.bySemanticsLabel('2 of 3'), findsOneWidget);
  expect(
    tester.getSemantics(find.bySemanticsLabel('Video: ${titles[1]}')).value,
    'Playing',
  );
  for (final label in [
    'Pause',
    'Full screen',
    'Previous topic',
    'Next topic',
  ]) {
    expect(find.bySemanticsLabel(label), findsOneWidget, reason: label);
    expect(
      tester.getSemantics(find.bySemanticsLabel(label)),
      isSemantics(label: label, isButton: true, hasTapAction: true),
      reason: label,
    );
  }
  await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
  semantics.dispose();
}
