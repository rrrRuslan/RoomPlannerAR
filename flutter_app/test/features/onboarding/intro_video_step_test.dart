import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/onboarding/presentation/intro_video_step.dart';

import '../../support/intro_video.dart';

const intro = 'onboarding_introVideoDuringOnboarding';

void main() {
  testWidgets('${intro}_videoPlaysWithNetwork', (tester) async {
    final video = IntroVideo();
    await video.pump(tester);
    await video.play(tester);

    expect(video.videos.last.value.playing, isTrue);
    expect(find.text(IntroVideo.title), findsOneWidget);
    expect(find.text('Skip').hitTestable(), findsOneWidget);
    for (final label in ['Previous topic', 'Next topic', 'Back']) {
      expect(find.bySemanticsLabel(label), findsNothing, reason: label);
    }
    expect(find.textContaining(' of '), findsNothing);
  });

  testWidgets('${intro}_noFullScreenInOnboarding', (tester) async {
    final video = IntroVideo();
    await video.pump(tester);
    await video.play(tester);
    // A touch brings the controls back.
    await video.wait(tester, 2500);
    await tester.tapAt(const Offset(195, 200));
    await video.wait(tester, 200);

    expect(video.button('Pause'), findsOneWidget);
    expect(video.button('Full screen'), findsNothing);
    expect(find.text('Skip').hitTestable(), findsOneWidget);
  });

  testWidgets('${intro}_introVideoEnds', (tester) async {
    final video = IntroVideo();
    await video.pump(tester);
    await video.play(tester);
    FilledButton skip() =>
        tester.widget<FilledButton>(find.widgetWithText(FilledButton, 'Skip'));
    final secondary = skip().style!.backgroundColor!.resolve({});

    video.videos.last.end();
    await video.wait(tester, 5000);

    expect(video.button('Play again'), findsOneWidget);
    expect(video.button('Full screen'), findsNothing);
    expect(video.videos.made, hasLength(1));
    expect(video.skipped, 0);
    expect(skip().style!.backgroundColor!.resolve({}), isNot(secondary));
  });

  testWidgets('${intro}_introVideoOffline', (tester) async {
    final video = IntroVideo(online: false);
    await video.pump(tester);
    expect(find.text('No internet connection'), findsOneWidget);
    expect(find.text('Retry'), findsOneWidget);
    expect(find.text('Skip').hitTestable(), findsOneWidget);

    video.source.set(online: true);
    await video.wait(tester, 100);
    await video.play(tester);

    expect(video.videos.last.value.playing, isTrue);
    expect(find.text('Skip').hitTestable(), findsOneWidget);
  });

  testWidgets('${intro}_videoFailsToPlay', (tester) async {
    final video = IntroVideo();
    await video.pump(tester);
    await video.wait(tester, 15000);

    expect(find.text('Something went wrong'), findsOneWidget);
    expect(find.text('Retry'), findsOneWidget);
    await tester.tap(find.text('Skip'));
    expect(video.skipped, 1);
  });

  testWidgets('onboarding_introVideoDuringOnboarding_screenReaderOrder', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final video = IntroVideo();
    await video.pump(tester);
    await video.play(tester);
    await video.wait(tester, 200);

    final expected = [
      IntroVideo.title,
      'Video: ${IntroVideo.title}',
      'Pause',
      'Skip',
    ];
    final order = [
      for (final node in tester.semantics.simulatedAccessibilityTraversal())
        if (expected.contains(node.label)) node.label,
    ];
    expect(order, expected);
    semantics.dispose();
  });

  for (final (name, online) in [('offline', false), ('error', true)]) {
    testWidgets('onboarding_introVideoDuringOnboarding_screenReaderOrder_'
        '$name', (tester) async {
      final semantics = tester.ensureSemantics();
      final video = IntroVideo(online: online);
      await video.pump(tester);
      if (online) video.videos.last.fail();
      await video.wait(tester, 2500);

      final expected = [
        IntroVideo.title,
        if (online) 'Something went wrong' else 'No internet connection',
        if (online)
          'Please try again.'
        else
          'Internet connection is required to load this.',
        'Retry',
        'Skip',
      ];
      final order = [
        for (final node in tester.semantics.simulatedAccessibilityTraversal())
          if (expected.contains(node.label)) node.label,
      ];
      expect(order, expected);
      semantics.dispose();
    });
  }

  for (final (platform, scale) in [
    (TargetPlatform.android, 2.0),
    (TargetPlatform.iOS, 3.1),
  ]) {
    for (final online in [true, false]) {
      testWidgets('onboarding_oneTimeScreensSupportLargeText_introVideo_'
          '${platform.name}${online ? '' : 'Offline'}', (tester) async {
        final video = IntroVideo(online: online);
        await video.pump(
          tester,
          platform: platform,
          textScale: scale,
          width: 320,
          height: 568,
        );
        expect(find.text('Skip').hitTestable(), findsOneWidget);
        if (!online) {
          await tester.ensureVisible(find.text('Retry'));
          await video.wait(tester);
          expect(find.text('Retry').hitTestable(), findsOneWidget);
        }
        expect(find.byType(IntroVideoStep), findsOneWidget);
        expect(tester.takeException(), isNull);
      });
    }
  }
}
