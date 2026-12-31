import 'dart:ui' show Tristate;

import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/onboarding/presentation/intro_step.dart';
import 'package:room_planner_ar/features/onboarding/presentation/intro_video_step.dart';
import 'package:room_planner_ar/features/onboarding/presentation/tips_step.dart';

import '../../support/fake_flag.dart';
import '../../support/guide_screens.dart';
import '../../support/onboarding_app.dart';

const intro = 'onboarding_firstLaunchIntroScreen';
const video = 'onboarding_introVideoDuringOnboarding';
const tips = 'onboarding_usageTipsConfirmationCompletesOnboarding';
const mark = 'onboarding_onboardingCompletionIsRecordedOnlyOnFinish';

const introTitle = 'Design your room in AR';
const tipsTitle = 'Tips for best results';
const videoTitle = 'Creating the First Session';

Future<void> toVideo(WidgetTester tester, OnboardingApp app) =>
    app.tap(tester, 'Continue');

Future<void> toTips(WidgetTester tester, OnboardingApp app) async {
  await toVideo(tester, app);
  await app.tap(tester, 'Skip');
}

void main() {
  for (final still in [false, true]) {
    final motion = still ? '_reducedMotion' : '';
    Future<OnboardingApp> start(WidgetTester tester) async {
      if (still) {
        tester.platformDispatcher.accessibilityFeaturesTestValue =
            const FakeAccessibilityFeatures(disableAnimations: true);
        addTearDown(
          tester.platformDispatcher.clearAccessibilityFeaturesTestValue,
        );
      }
      final app = OnboardingApp();
      await app.pump(tester);
      await app.wait(tester);
      return app;
    }

    /// The second tap of a double tap, on the step that has just come.
    Future<void> doubleTap(WidgetTester tester, String label) async {
      final at = tester.getCenter(find.text(label));
      await tester.tapAt(at);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 100));
      await tester.tapAt(at);
      await tester.pumpAndSettle(const Duration(milliseconds: 50));
    }

    testWidgets('${intro}_doubleTapDoesNotSkipTheVideo$motion', (tester) async {
      final app = await start(tester);

      await doubleTap(tester, 'Continue');

      expect(find.byType(IntroVideoStep), findsOneWidget);
      expect(app.done, 0);
    });

    testWidgets('${video}_doubleTapOnSkipDoesNotCompleteOnboarding$motion', (
      tester,
    ) async {
      final app = await start(tester);
      await toVideo(tester, app);

      await doubleTap(tester, 'Skip');

      expect(find.byType(TipsStep), findsOneWidget);
      expect(app.done, 0);
      expect(await app.mark.isSet(), isFalse);
    });
  }

  testWidgets('${intro}_aNewStepIsNotBlockedForAScreenReader', (tester) async {
    final semantics = tester.ensureSemantics();
    final app = OnboardingApp();
    await app.pump(tester);
    await app.wait(tester);
    await tester.tap(find.text('Continue'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 50));

    final skip = tester.getSemantics(find.text('Skip'));
    expect(skip.getSemanticsData().hasAction(SemanticsAction.tap), isTrue);
    expect(skip.getSemanticsData().flagsCollection.isEnabled, Tristate.isTrue);
    await tester.pumpAndSettle();
    semantics.dispose();
  });

  testWidgets('${intro}_introIsTheFirstOnboardingStep', (tester) async {
    final app = OnboardingApp();
    await app.pump(tester);

    expect(find.text(introTitle), findsOneWidget);
    expect(find.byType(Image), findsOneWidget);
    expect(
      find.text('Place furniture in your room and see how it fits.'),
      findsOneWidget,
    );
    expect(find.text('Continue'), findsOneWidget);
    expect(find.byType(Dialog), findsNothing);
    expect(app.videos.made, isEmpty);
  });

  testWidgets('${intro}_introLeadsToTheIntroVideo', (tester) async {
    final app = OnboardingApp();
    await app.pump(tester);
    await toVideo(tester, app);

    expect(find.byType(IntroVideoStep), findsOneWidget);
    expect(find.text(videoTitle), findsOneWidget);
    expect(app.videos.made.single.url.path, '/video1');
  });

  for (final (name, topics) in [
    ('noGuide', null),
    ('noDesignsTopic', [topicJson(1, 'scans', 'A scan topic')]),
    (
      'noUsableVideo',
      [
        {...topicJson(1, 'designs', 'Broken'), 'videoUrl': 'http://x/v'},
      ],
    ),
  ]) {
    testWidgets('${intro}_guideContentIsUnavailable_$name', (tester) async {
      final app = OnboardingApp(guide: topics != null, topics: topics);
      await app.pump(tester);
      await app.tap(tester, 'Continue');

      expect(find.text(tipsTitle), findsOneWidget);
      expect(app.videos.made, isEmpty);
    });
  }

  testWidgets('${intro}_introOnFirstLaunchWithoutNetwork', (tester) async {
    final app = OnboardingApp(guide: false, online: false);
    await app.pump(tester);
    // Past the 2 s after which the banner shows.
    await app.wait(tester, 2500);

    expect(find.text(introTitle), findsOneWidget);
    expect(find.text('Continue').hitTestable(), findsOneWidget);
  });

  testWidgets('${intro}_androidBackOnTheIntro', (tester) async {
    final app = OnboardingApp();
    await app.pump(tester);
    await tester.binding.handlePopRoute();
    await app.wait(tester);

    expect(app.minimized(), 1);
    expect(find.byType(IntroStep), findsOneWidget);
    expect(app.done, 0);
    expect(app.mark.writes, 0);
  });

  testWidgets('${video}_sameIntroVideoWithoutLidar', (tester) async {
    final app = OnboardingApp(scans: false);
    await app.pump(tester);
    await toVideo(tester, app);

    expect(app.videos.made.single.url.path, '/video1');
  });

  testWidgets('${video}_skipContinuesOnboarding', (tester) async {
    final app = OnboardingApp();
    await app.pump(tester);
    await toVideo(tester, app);
    app.videos.last.becomeReady();
    await app.wait(tester, 2000);
    final player = app.videos.last;

    await tester.tap(find.text('Skip'));
    await tester.pump();
    // Silent before the step has faded out.
    expect(player.value.playing, isFalse);
    await app.wait(tester);

    expect(find.byType(TipsStep), findsOneWidget);
    expect(player.disposed, isTrue);
  });

  testWidgets('${video}_androidBackOnTheIntroVideo', (tester) async {
    final app = OnboardingApp();
    await app.pump(tester);
    await toVideo(tester, app);
    app.videos.last.becomeReady();
    await app.wait(tester, 2000);
    final player = app.videos.last;

    await tester.binding.handlePopRoute();
    await tester.pump();
    expect(player.value.playing, isFalse);
    await app.wait(tester);

    expect(find.byType(IntroStep), findsOneWidget);
    expect(app.minimized(), 0);
    expect(app.done, 0);
  });

  testWidgets('${video}_noBackStepOnIos', (tester) async {
    final app = OnboardingApp();
    await app.pump(tester, platform: TargetPlatform.iOS);
    for (final (step, label) in [
      (IntroStep, 'Continue'),
      (IntroVideoStep, 'Skip'),
      (TipsStep, null),
    ]) {
      await tester.dragFrom(const Offset(1, 400), const Offset(350, 0));
      await app.wait(tester);
      expect(find.byType(step), findsOneWidget);
      if (label != null) await app.tap(tester, label);
    }
  });

  testWidgets('${tips}_continueCompletesOnboarding', (tester) async {
    final app = OnboardingApp();
    await app.pump(tester);
    await toTips(tester, app);
    expect(app.mark.value, isFalse);

    await tester.tap(find.text('Continue'));
    await tester.tap(find.text('Continue'));
    await app.wait(tester);

    expect(app.mark.value, isTrue);
    expect(app.mark.writes, 1);
    expect(app.done, 1);
  });

  testWidgets('${tips}_sameTipsOnEveryDevice', (tester) async {
    final app = OnboardingApp(scans: false);
    await app.pump(tester, platform: TargetPlatform.iOS);
    await toTips(tester, app);

    expect(find.text('Use the app in a well-lit room.'), findsOneWidget);
    expect(find.textContaining('LiDAR'), findsNothing);
    expect(find.textContaining('accura'), findsNothing);
    expect(find.byType(Checkbox), findsNothing);
    expect(
      tester.widget<FilledButton>(find.byType(FilledButton)).onPressed,
      isNotNull,
    );
  });

  testWidgets('${tips}_tipsConfirmationOffline', (tester) async {
    final app = OnboardingApp(online: false);
    await app.pump(tester);
    await toTips(tester, app);
    await app.tap(tester, 'Continue');

    expect(app.done, 1);
    expect(app.mark.value, isTrue);
  });

  testWidgets('${tips}_androidBackOnTheTipsScreen', (tester) async {
    final app = OnboardingApp();
    await app.pump(tester);
    await toTips(tester, app);
    await tester.binding.handlePopRoute();
    await app.wait(tester);

    expect(find.byType(IntroVideoStep), findsOneWidget);
    // A new player: the video starts over.
    expect(app.videos.made, hasLength(2));
    expect(app.mark.writes, 0);
  });

  testWidgets('${tips}_androidBackOnTheTipsScreenWithoutAVideo', (
    tester,
  ) async {
    final app = OnboardingApp(guide: false);
    await app.pump(tester);
    await app.tap(tester, 'Continue');
    await tester.binding.handlePopRoute();
    await app.wait(tester);

    expect(find.byType(IntroStep), findsOneWidget);
  });

  testWidgets('${mark}_completionMarkCannotBeSaved', (tester) async {
    final app = OnboardingApp(mark: MemoryFlag(failWrites: true));
    await app.pump(tester);
    await toTips(tester, app);
    await app.tap(tester, 'Continue');

    expect(app.done, 1);
    expect(app.mark.value, isFalse);
    expect(tester.takeException(), isNull);
  });

  testWidgets('${mark}_backgroundKeepsTheCurrentStep', (tester) async {
    final app = OnboardingApp();
    await app.pump(tester);
    await toVideo(tester, app);
    app.videos.last.becomeReady();
    await app.wait(tester, 2000);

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
    await app.wait(tester, 3000);

    expect(find.byType(IntroVideoStep), findsOneWidget);
    expect(app.videos.made, hasLength(1));
    expect(app.videos.last.value.playing, isFalse);
  });

  testWidgets('${mark}_interruptedAfterTheIntroVideo', (tester) async {
    final app = OnboardingApp();
    await app.pump(tester);
    await toTips(tester, app);
    expect(app.mark.writes, 0);

    // A new process: nothing of the step is kept.
    await tester.pumpWidget(const SizedBox());
    final next = OnboardingApp(mark: app.mark);
    await next.pump(tester);

    expect(find.byType(IntroStep), findsOneWidget);
  });

  for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
    testWidgets(
      '${intro}_screenReaderStartsOnTheTitleOfEveryStep_${platform.name}',
      (tester) async {
        final semantics = tester.ensureSemantics();
        final focused = <int>[];
        tester.binding.defaultBinaryMessenger
            .setMockDecodedMessageHandler<Object?>(
              SystemChannels.accessibility,
              (message) async {
                if (message case {'type': 'focus', 'nodeId': final int node}) {
                  focused.add(node);
                }
                return null;
              },
            );
        addTearDown(
          () => tester.binding.defaultBinaryMessenger
              .setMockDecodedMessageHandler<Object?>(
                SystemChannels.accessibility,
                null,
              ),
        );
        final app = OnboardingApp();
        await app.pump(tester, platform: platform);
        await app.wait(tester);

        for (final (title, label) in [
          (introTitle, 'Continue'),
          (videoTitle, 'Skip'),
          (tipsTitle, null),
        ]) {
          final node = tester.getSemantics(find.text(title));
          expect(focused.last, node.id, reason: title);
          expect(node, isSemantics(isHeader: true, namesRoute: true));
          if (label != null) await app.tap(tester, label);
        }
        semantics.dispose();
      },
    );
  }

  for (final (platform, scale) in [
    (TargetPlatform.android, 2.0),
    (TargetPlatform.iOS, 3.1),
  ]) {
    testWidgets(
      'onboarding_oneTimeScreensSupportLargeText_introAndTips_${platform.name}',
      (tester) async {
        final app = OnboardingApp(guide: false);
        await app.pump(
          tester,
          platform: platform,
          textScale: scale,
          width: 320,
          height: 568,
        );
        for (final step in [IntroStep, TipsStep]) {
          expect(find.byType(step), findsOneWidget);
          await tester.ensureVisible(find.text('Continue'));
          await app.wait(tester);
          expect(find.text('Continue').hitTestable(), findsOneWidget);
          expect(tester.takeException(), isNull);
          await app.tap(tester, 'Continue');
        }
      },
    );
  }
}
