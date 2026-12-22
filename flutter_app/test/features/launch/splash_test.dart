import 'dart:async';

import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lottie/lottie.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/launch/presentation/splash_screen.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_controller.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';

import '../../support/fake_connectivity.dart';
import '../../support/launch_app.dart';
import '../../support/launch_fixtures.dart';

const _animation = Duration(milliseconds: 5983); // 359 frames at 60 fps

void _reduceMotion(WidgetTester tester) {
  tester.platformDispatcher.accessibilityFeaturesTestValue =
      const FakeAccessibilityFeatures(disableAnimations: true);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
}

Finder get _main => find.text('MAIN SCREEN');

Future<void> _tapScreen(WidgetTester tester) async {
  await tester.tapAt(const Offset(195, 400));
  await tester.pump();
}

Finder get _lastFramePicture => find.byWidgetPredicate(
  (w) =>
      w is Image &&
      w.image is AssetImage &&
      (w.image as AssetImage).assetName == splashLastFrameAsset,
);

void main() {
  testWidgets(
    'appLaunch_brandedSplashOnColdStart_firstLaunchPlaysTheFullAnimationAndIgnoresTaps',
    (tester) async {
      phoneSurface(tester);
      final app = LaunchApp(composition: await loadSplashComposition(tester));
      await app.pump(tester);
      await tester.pump(const Duration(milliseconds: 100));
      expect(find.byType(Lottie), findsOneWidget);
      await tester.pump(const Duration(seconds: 1));
      await _tapScreen(tester);
      await tester.pump(const Duration(seconds: 2));
      await _tapScreen(tester);
      expect(find.byType(Lottie), findsOneWidget);
      expect(_main, findsNothing);
      // After the animation the launch continues.
      await tester.pump(const Duration(seconds: 3));
      await tester.pump(const Duration(seconds: 1));
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
      expect(app.prefs.firstLaunchDone, isTrue);
    },
  );

  testWidgets(
    'appLaunch_brandedSplashOnColdStart_interruptedFirstSplashStaysUnskippable',
    (tester) async {
      phoneSurface(tester);
      final composition = await loadSplashComposition(tester);
      final app = LaunchApp(composition: composition);
      await app.pump(tester);
      await tester.pump(const Duration(seconds: 2));
      // The app is closed mid-animation: the mark is not set.
      await tester.pumpWidget(const SizedBox());
      expect(app.prefs.firstLaunchDone, isFalse);
      // Next launch is a first launch again: taps do nothing.
      final next = LaunchApp(composition: composition, prefs: app.prefs);
      await next.pump(tester);
      await tester.pump(const Duration(seconds: 1));
      await _tapScreen(tester);
      expect(find.byType(Lottie), findsOneWidget);
      await tester.pump(_animation);
      await tester.pumpAndSettle();
      expect(next.prefs.firstLaunchDone, isTrue);
    },
  );

  testWidgets(
    'appLaunch_brandedSplashOnColdStart_repeatLaunchCanBeSkippedByTap',
    (tester) async {
      phoneSurface(tester);
      final app = LaunchApp(
        composition: await loadSplashComposition(tester),
        prefs: MemoryLaunchPrefs(firstLaunchDone: true),
      );
      await app.pump(tester);
      await tester.pump(const Duration(seconds: 1));
      expect(find.byType(Lottie), findsOneWidget);
      await _tapScreen(tester);
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
    },
  );

  testWidgets('appLaunch_brandedSplashOnColdStart_reduceMotionOnFirstLaunch', (
    tester,
  ) async {
    phoneSurface(tester);
    _reduceMotion(tester);
    final app = LaunchApp(composition: await loadSplashComposition(tester));
    await app.pump(tester);
    await tester.pump(const Duration(seconds: 1));
    // Static last frame: no running animation, taps do nothing.
    expect(find.byType(Lottie), findsNothing);
    expect(_lastFramePicture, findsOneWidget);
    await _tapScreen(tester);
    await tester.pump(const Duration(milliseconds: 1200));
    expect(_main, findsNothing);
    expect(app.prefs.firstLaunchDone, isFalse);
    // 2.5 s count as the full play of the first launch.
    await tester.pump(const Duration(milliseconds: 400));
    await tester.pumpAndSettle();
    expect(_main, findsOneWidget);
    expect(app.prefs.firstLaunchDone, isTrue);
  });

  testWidgets(
    'appLaunch_brandedSplashOnColdStart_reduceMotionOnFirstLaunchClosedEarlyStaysFirst',
    (tester) async {
      phoneSurface(tester);
      _reduceMotion(tester);
      final app = LaunchApp(composition: await loadSplashComposition(tester));
      await app.pump(tester);
      await tester.pump(const Duration(seconds: 1));
      await tester.pumpWidget(const SizedBox());
      expect(app.prefs.firstLaunchDone, isFalse);
    },
  );

  testWidgets('appLaunch_brandedSplashOnColdStart_reduceMotionOnRepeatLaunch', (
    tester,
  ) async {
    phoneSurface(tester);
    _reduceMotion(tester);
    final composition = await loadSplashComposition(tester);
    // A tap goes on at once.
    final tapped = LaunchApp(
      composition: composition,
      prefs: MemoryLaunchPrefs(firstLaunchDone: true),
    );
    await tapped.pump(tester);
    await tester.pump(const Duration(milliseconds: 500));
    await _tapScreen(tester);
    await tester.pumpAndSettle();
    expect(_main, findsOneWidget);
    // Without a tap: after 2.5 s.
    await tester.pumpWidget(const SizedBox());
    final waited = LaunchApp(
      composition: composition,
      prefs: MemoryLaunchPrefs(firstLaunchDone: true),
    );
    await waited.pump(tester);
    await tester.pump(const Duration(milliseconds: 2400));
    expect(_main, findsNothing);
    await tester.pump(const Duration(milliseconds: 200));
    await tester.pumpAndSettle();
    expect(_main, findsOneWidget);
  });

  testWidgets(
    'appLaunch_brandedSplashOnColdStart_animationCannotBePlayedOnFirstLaunch',
    (tester) async {
      phoneSurface(tester);
      final app = LaunchApp(); // no composition: the file cannot be played
      await app.pump(tester);
      await tester.pump(const Duration(milliseconds: 100));
      expect(find.byType(Lottie), findsNothing);
      expect(_lastFramePicture, findsOneWidget);
      // No error text for the user.
      expect(find.text('Something went wrong'), findsNothing);
      await _tapScreen(tester); // first launch: ignored
      expect(_main, findsNothing);
      await tester.pump(const Duration(milliseconds: 1500));
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
      // The static 1.5 s screen counts as a full play of the first launch.
      expect(app.prefs.firstLaunchDone, isTrue);
    },
  );

  testWidgets('appLaunch_brandedSplashOnColdStart_splashWorksOffline', (
    tester,
  ) async {
    phoneSurface(tester);
    final app = LaunchApp(
      online: false,
      composition: await loadSplashComposition(tester),
    );
    await app.pump(tester);
    await tester.pump(const Duration(seconds: 1));
    expect(find.byType(Lottie), findsOneWidget);
    expect(app.remote.requests, isEmpty);
  });

  testWidgets(
    'appLaunch_brandedSplashOnColdStart_firstLaunchSplashHasNoActionForScreenReader',
    (tester) async {
      phoneSurface(tester);
      final handle = tester.ensureSemantics();
      final app = LaunchApp(composition: await loadSplashComposition(tester));
      await app.pump(tester);
      await tester.pump(const Duration(milliseconds: 200));
      final node = tester.getSemantics(find.bySemanticsLabel('RoomPlannerAR'));
      expect(node.getSemanticsData().hasAction(SemanticsAction.tap), isFalse);
      handle.dispose();
    },
  );

  testWidgets(
    'appLaunch_brandedSplashOnColdStart_repeatLaunchSplashHasSkipActionForScreenReader',
    (tester) async {
      phoneSurface(tester);
      final handle = tester.ensureSemantics();
      final app = LaunchApp(
        composition: await loadSplashComposition(tester),
        prefs: MemoryLaunchPrefs(firstLaunchDone: true),
      );
      await app.pump(tester);
      await tester.pump(const Duration(milliseconds: 200));
      final node = tester.getSemantics(find.bySemanticsLabel('RoomPlannerAR'));
      final data = node.getSemanticsData();
      expect(data.hasAction(SemanticsAction.tap), isTrue);
      expect(
        tester
            .widget<Semantics>(find.bySemanticsLabel('RoomPlannerAR'))
            .properties
            .hintOverrides
            ?.onTapHint,
        'Skip',
      );
      tester.semantics.tap(find.semantics.byLabel('RoomPlannerAR'));
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
      handle.dispose();
    },
  );

  testWidgets(
    'connectivity_connectionBanner_noBannerDuringSplashThenReleased',
    (tester) async {
      phoneSurface(tester);
      final app = LaunchApp(
        online: false,
        composition: await loadSplashComposition(tester),
        prefs: MemoryLaunchPrefs(firstLaunchDone: true),
      );
      await app.pump(tester);
      await tester.pump(const Duration(seconds: 3)); // more than 2 s offline
      expect(
        app.container!.read(bannerSuppressionProvider),
        isTrue,
        reason: 'suppressed while the splash is on',
      );
      expect(app.container!.read(connectivityBannerProvider), BannerKind.none);
      await _tapScreen(tester);
      await tester.pump();
      expect(app.container!.read(bannerSuppressionProvider), isFalse);
    },
  );

  testWidgets(
    'appLaunch_launchDataIsLoadedOncePerColdStart_dataLoadsInParallelWithSplashOncePerOperation',
    (tester) async {
      phoneSurface(tester);
      final app = LaunchApp(composition: await loadSplashComposition(tester));
      await app.pump(tester);
      await tester.pump(const Duration(milliseconds: 300));
      // Splash still plays, all five operations have been called already.
      expect(find.byType(Lottie), findsOneWidget);
      expect(app.remote.requests, hasLength(5));
      await tester.pump(_animation);
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget);
      for (final part in LaunchPart.values) {
        expect(app.remote.count(part), 1);
      }
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_slowNetworkShowsTheLoadingStateWithoutActions',
    (tester) async {
      phoneSurface(tester);
      final gate = Completer<RemoteResult>();
      final app = LaunchApp(
        composition: await loadSplashComposition(tester),
        prefs: MemoryLaunchPrefs(firstLaunchDone: true),
        remote: FakeLaunchRemote()..responder = (part, etag) => gate.future,
      );
      await app.pump(tester);
      await tester.pump(const Duration(milliseconds: 300));
      await _tapScreen(tester); // skip the splash
      await tester.pump();
      expect(find.byType(CircularProgressIndicator), findsOneWidget);
      expect(find.byType(FilledButton), findsNothing);
      expect(find.byType(TextButton), findsNothing);
      // Data arrives: the launch goes on at once.
      gate.complete(
        const RemoteStatus(500),
      ); // (all five fail; see error state tests)
      await tester.pumpAndSettle();
      expect(find.byType(CircularProgressIndicator), findsNothing);
    },
  );

  testWidgets(
    'appLaunch_androidBackOnLaunchScreens_backWhileLaunchDataIsLoading',
    (tester) async {
      phoneSurface(tester);
      final gate = Completer<RemoteResult>();
      final app = LaunchApp(
        composition: await loadSplashComposition(tester),
        prefs: MemoryLaunchPrefs(firstLaunchDone: true),
        remote: FakeLaunchRemote()..responder = (part, etag) => gate.future,
      );
      await app.pump(tester);
      await tester.pump(const Duration(milliseconds: 300));
      await _tapScreen(tester);
      await tester.pump();
      expect(find.byType(CircularProgressIndicator), findsOneWidget);
      await tester.binding.handlePopRoute();
      await tester.pump();
      // The app is minimised, the same attempt goes on, nothing is re-sent.
      expect(app.minimizer.calls, 1);
      expect(find.byType(CircularProgressIndicator), findsOneWidget);
      expect(app.remote.requests, hasLength(5));
      gate.complete(const RemoteStatus(500));
      await tester.pumpAndSettle();
    },
  );

  testWidgets(
    'appLaunch_brandedSplashOnColdStart_animationCannotBePlayedOnRepeatLaunchTapSkips',
    (tester) async {
      phoneSurface(tester);
      final app = LaunchApp(prefs: MemoryLaunchPrefs(firstLaunchDone: true));
      await app.pump(tester);
      await tester.pump(const Duration(milliseconds: 200));
      expect(_lastFramePicture, findsOneWidget);
      await _tapScreen(tester);
      await tester.pumpAndSettle();
      expect(_main, findsOneWidget, reason: 'skipped well before 1.5 s');
    },
  );

  testWidgets(
    'appLaunch_launchLoadingState_backgroundingWhileLoadingDoesNotRestartTheLaunch',
    (tester) async {
      phoneSurface(tester);
      final gate = Completer<RemoteResult>();
      final app = LaunchApp(
        prefs: MemoryLaunchPrefs(firstLaunchDone: true),
        remote: FakeLaunchRemote()..responder = (part, etag) => gate.future,
      );
      await app.pump(tester);
      await tester.pump(const Duration(milliseconds: 200));
      await _tapScreen(tester); // skip the splash
      await tester.pump();
      expect(find.byType(CircularProgressIndicator), findsOneWidget);
      goToBackground(tester);
      await tester.pump(const Duration(seconds: 2));
      goToForeground(tester);
      await tester.pump(const Duration(milliseconds: 100));
      // Still the loading screen: no splash again, the same single attempt.
      expect(find.byType(CircularProgressIndicator), findsOneWidget);
      expect(_lastFramePicture, findsNothing);
      expect(app.remote.requests, hasLength(5));
      gate.complete(const RemoteStatus(500));
      await tester.pumpAndSettle();
      expect(app.remote.requests, hasLength(5));
    },
  );
}
