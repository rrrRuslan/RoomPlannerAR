import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/video_device.dart';
import 'package:room_planner_ar/features/guide/data/plugin_guide_video.dart';
import 'package:room_planner_ar/features/guide/domain/guide.dart';
import 'package:room_planner_ar/features/onboarding/presentation/intro_video_step.dart';

import 'fake_connectivity.dart';
import 'fake_guide_video.dart';
import 'one_time_app.dart';

/// The intro video step over a fake video.
class IntroVideo {
  IntroVideo({bool online = true})
    : source = FakeConnectivitySource(online: online);

  static const title = 'Creating the First Session';

  final FakeConnectivitySource source;
  final videos = FakeVideos();
  final device = FakeVideoDevice();
  int skipped = 0;

  Future<void> pump(
    WidgetTester tester, {
    TargetPlatform platform = TargetPlatform.android,
    ThemeMode themeMode = ThemeMode.light,
    double textScale = 1,
    double width = 390,
    double height = 844,
  }) async {
    final args = (
      topics: [
        GuideTopic(
          id: '1',
          section: GuideSection.designs,
          title: title,
          videoUrl: Uri.parse('https://files.example/video1'),
        ),
      ],
      index: 0,
    );
    await pumpOneTime(
      tester,
      IntroVideoStep(args: args, onSkip: () => skipped++),
      overrides: [
        guideVideoFactoryProvider.overrideWithValue(videos.create),
        videoDeviceProvider.overrideWithValue(device),
      ],
      connectivity: source,
      platform: platform,
      themeMode: themeMode,
      textScale: textScale,
      width: width,
      height: height,
    );
  }

  Future<void> wait(WidgetTester tester, [int milliseconds = 400]) async {
    await tester.pump();
    await tester.pump(Duration(milliseconds: milliseconds));
    await tester.pump();
  }

  /// The first frame and the two seconds.
  Future<void> play(WidgetTester tester) async {
    videos.last.becomeReady();
    await wait(tester, 2000);
  }

  Finder button(String label) => find.byWidgetPredicate(
    (w) => w is Semantics && w.properties.label == label,
  );
}
