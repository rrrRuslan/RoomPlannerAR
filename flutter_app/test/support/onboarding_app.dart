import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/platform/video_device.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/guide/data/plugin_guide_video.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';
import 'package:room_planner_ar/features/onboarding/data/onboarding_mark.dart';
import 'package:room_planner_ar/features/onboarding/presentation/onboarding_screen.dart';

import 'fake_connectivity.dart';
import 'fake_flag.dart';
import 'fake_guide_video.dart';
import 'guide_screens.dart';
import 'one_time_app.dart';

/// The onboarding over a guide with the given topics.
class OnboardingApp {
  OnboardingApp({
    List<Map<String, dynamic>>? topics,
    bool guide = true,
    bool online = true,
    MemoryFlag? mark,
    this.scans = true,
  }) : mark = mark ?? MemoryFlag(),
       source = FakeConnectivitySource(online: online),
       loader = FakeLoader(
         guideSnapshot(guide ? topics ?? someTopics() : null),
       );

  final MemoryFlag mark;
  final FakeConnectivitySource source;
  final FakeLoader loader;
  final bool scans;
  final videos = FakeVideos();
  final device = FakeVideoDevice();
  int done = 0;
  late int Function() minimized;

  Future<void> pump(
    WidgetTester tester, {
    TargetPlatform platform = TargetPlatform.android,
    ThemeMode themeMode = ThemeMode.light,
    double textScale = 1,
    double width = 390,
    double height = 844,
    List<Override> overrides = const [],
  }) async {
    final minimizer = await pumpOneTime(
      tester,
      OnboardingScreen(onDone: () => done++),
      overrides: [
        launchLoaderProvider.overrideWith(() => loader),
        onboardingMarkProvider.overrideWithValue(mark),
        guideVideoFactoryProvider.overrideWithValue(videos.create),
        videoDeviceProvider.overrideWithValue(device),
        scansAvailableProvider.overrideWith((ref) async => scans),
        assetOriginProvider.overrideWithValue(null),
        ...overrides,
      ],
      connectivity: source,
      platform: platform,
      themeMode: themeMode,
      textScale: textScale,
      width: width,
      height: height,
    );
    minimized = () => minimizer.calls;
    // A step that has just come takes no touches yet.
    await wait(tester);
  }

  /// Past the fade between two steps.
  Future<void> wait(WidgetTester tester, [int milliseconds = 400]) async {
    await tester.pump();
    await tester.pump(Duration(milliseconds: milliseconds));
    await tester.pump();
  }

  Future<void> tap(WidgetTester tester, String label) async {
    await tester.ensureVisible(find.text(label));
    await tester.tap(find.text(label));
    await wait(tester);
  }
}
