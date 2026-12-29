import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/app/app.dart';
import 'package:room_planner_ar/core/platform/app_minimizer.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/video_device.dart';
import 'package:room_planner_ar/core/storage/local_flag.dart';
import 'package:room_planner_ar/features/consent/presentation/consent_screen.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/features/guide/data/plugin_guide_video.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/onboarding/presentation/intro_step.dart';
import 'package:room_planner_ar/features/onboarding/presentation/intro_video_step.dart';
import 'package:room_planner_ar/features/onboarding/presentation/onboarding_screen.dart';
import 'package:room_planner_ar/features/onboarding/presentation/tips_step.dart';

import '../../support/fake_connectivity.dart';
import '../../support/fake_consent.dart';
import '../../support/fake_flag.dart';
import '../../support/fake_guide_video.dart';
import '../../support/guide_screens.dart' show topicJson;
import '../../support/launch_app.dart';
import '../../support/launch_fixtures.dart';

const routing = 'appLaunch_launchRouting';
const shown = 'appLaunch_onboardingIsShownUntilCompleted';

/// The real application over fakes.
class _App {
  _App({
    MemoryConsentStore? consent,
    LocalFlag? onboarding,
    MemoryLaunchCache? cache,
    Map<String, dynamic>? clientConfig,
    bool online = true,
  }) : consent = consent ?? MemoryConsentStore(),
       onboarding = onboarding ?? MemoryFlag(),
       cache = cache ?? MemoryLaunchCache(),
       remote = clientConfig == null
           ? FakeLaunchRemote()
           : remoteWith(clientConfig),
       source = FakeConnectivitySource(online: online);

  final MemoryConsentStore consent;
  final LocalFlag onboarding;
  final MemoryLaunchCache cache;
  final FakeLaunchRemote remote;
  final FakeConnectivitySource source;
  final minimizer = FakeMinimizer();
  final videos = FakeVideos();

  Future<void> start(WidgetTester tester) async {
    phoneSurface(tester);
    await tester.pumpWidget(
      ProviderScope(
        // A new one each time: a new process.
        key: UniqueKey(),
        overrides: [
          ...hermeticLaunchOverrides(
            consent: consent,
            onboarding: onboarding,
            cache: cache,
            remote: remote,
          ),
          connectivitySourceProvider.overrideWithValue(source),
          appMinimizerProvider.overrideWithValue(minimizer),
          guideVideoFactoryProvider.overrideWithValue(videos.create),
          videoDeviceProvider.overrideWithValue(FakeVideoDevice()),
        ],
        child: const RoomPlannerApp(),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));
    await tester.tapAt(const Offset(195, 400));
    await wait(tester);
  }

  /// Not `pumpAndSettle`: a video never settles.
  Future<void> wait(WidgetTester tester) async {
    for (var i = 0; i < 8; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
  }

  Future<void> tap(WidgetTester tester, String label) async {
    await tester.tap(find.text(label));
    await wait(tester);
  }

  /// From the intro to the main screen.
  Future<void> complete(WidgetTester tester) async {
    await tap(tester, 'Continue');
    if (find.byType(IntroVideoStep).evaluate().isNotEmpty) {
      await tap(tester, 'Skip');
    }
    await tap(tester, 'Continue');
  }
}

Map<String, dynamic> _config(String? min) =>
    clientConfigJson(flutterAndroidMin: min);

void main() {
  testWidgets('${routing}_firstLaunchRoutesToOnboarding', (tester) async {
    final app = _App();
    await app.start(tester);
    expect(find.byType(ConsentScreen), findsOneWidget);
    expect(find.byType(OnboardingScreen), findsNothing);

    await app.tap(tester, 'Allow');

    expect(find.byType(ConsentScreen), findsNothing);
    expect(find.byType(IntroStep), findsOneWidget);
  });

  testWidgets('${routing}_repeatLaunchRoutesToMain', (tester) async {
    final app = _App(
      consent: MemoryConsentStore.answered(),
      onboarding: MemoryFlag(value: true),
    );
    await app.start(tester);

    expect(find.byType(GalleryScreen), findsOneWidget);
    expect(find.byType(ConsentScreen), findsNothing);
  });

  testWidgets('${routing}_consentIsAskedAlthoughOnboardingIsCompleted', (
    tester,
  ) async {
    final app = _App(onboarding: MemoryFlag(value: true));
    await app.start(tester);
    expect(find.byType(ConsentScreen), findsOneWidget);

    await app.tap(tester, "Don't allow");

    expect(find.byType(GalleryScreen), findsOneWidget);
    expect(find.byType(OnboardingScreen), findsNothing);
  });

  testWidgets('${routing}_interruptedOnboardingDoesNotAskForConsentAgain', (
    tester,
  ) async {
    final app = _App(consent: MemoryConsentStore.answered(granted: true));
    await app.start(tester);

    expect(find.byType(ConsentScreen), findsNothing);
    expect(find.byType(IntroStep), findsOneWidget);
  });

  testWidgets(
    'analytics_consentBeforeDataCollection_appClosedBeforeAnswering',
    (tester) async {
      final app = _App();
      await app.start(tester);
      await tester.pumpWidget(const SizedBox());
      await app.start(tester);

      expect(find.byType(ConsentScreen), findsOneWidget);
      expect(app.consent.written, isEmpty);
    },
  );

  testWidgets(
    'analytics_consentBeforeDataCollection_askedAgainAfterAFailedSave',
    (tester) async {
      final app = _App(consent: MemoryConsentStore()..failWrites = true);
      await app.start(tester);
      await app.tap(tester, 'Allow');
      await app.tap(tester, 'Continue');
      // "Launch routing" goes on.
      expect(find.byType(IntroStep), findsOneWidget);

      await app.start(tester);
      expect(find.byType(ConsentScreen), findsOneWidget);
    },
  );

  testWidgets('${routing}_forcedUpdatePrecedesOnboarding', (tester) async {
    final app = _App(clientConfig: _config('9.0.0'));
    await app.start(tester);

    expect(find.text('Update required'), findsOneWidget);
    expect(find.byType(ConsentScreen), findsNothing);
    expect(find.byType(OnboardingScreen), findsNothing);
  });

  testWidgets('${routing}_firstLaunchWithoutCatalogContinuesToOnboarding', (
    tester,
  ) async {
    final app = _App(online: false);
    await app.start(tester);
    expect(find.text('No internet connection'), findsWidgets);

    await app.tap(tester, 'Continue');
    expect(find.byType(ConsentScreen), findsOneWidget);
    await app.tap(tester, 'Allow');
    expect(find.byType(IntroStep), findsOneWidget);
    await app.complete(tester);

    expect(find.byType(GalleryScreen), findsOneWidget);
  });

  testWidgets('${routing}_forcedUpdateAppliesWhenCatalogIsUnavailable', (
    tester,
  ) async {
    final app = _App(
      online: false,
      cache: MemoryLaunchCache({
        LaunchPart.clientConfig: storedPart(jsonBytes(_config('9.0.0'))),
      }),
    );
    await app.start(tester);
    await app.tap(tester, 'Continue');

    expect(find.text('Update required'), findsOneWidget);
    expect(find.byType(ConsentScreen), findsNothing);
    expect(find.byType(OnboardingScreen), findsNothing);
  });

  testWidgets('${routing}_versionCheckIsUnavailable', (tester) async {
    // No configuration at all, neither fresh nor cached.
    final app = _App(online: false, consent: MemoryConsentStore.answered());
    await app.start(tester);
    await app.tap(tester, 'Continue');

    expect(find.text('Update required'), findsNothing);
    expect(find.byType(IntroStep), findsOneWidget);
  });

  testWidgets('${routing}_backFromMainDoesNotReturnToLaunchScreens', (
    tester,
  ) async {
    final app = _App();
    await app.start(tester);
    await app.tap(tester, 'Allow');
    await app.complete(tester);
    expect(find.byType(GalleryScreen), findsOneWidget);

    await tester.binding.handlePopRoute();
    await app.wait(tester);

    expect(find.byType(GalleryScreen), findsOneWidget);
    expect(find.byType(OnboardingScreen), findsNothing);
    expect(find.byType(ConsentScreen), findsNothing);
  });

  testWidgets('${shown}_onboardingInterrupted', (tester) async {
    final app = _App();
    await app.start(tester);
    await app.tap(tester, 'Allow');
    await app.tap(tester, 'Continue');

    await tester.pumpWidget(const SizedBox());
    await app.start(tester);

    expect(find.byType(IntroStep), findsOneWidget);
  });

  testWidgets('${shown}_onboardingCompleted', (tester) async {
    final app = _App();
    await app.start(tester);
    await app.tap(tester, 'Allow');
    await app.complete(tester);

    await tester.pumpWidget(const SizedBox());
    await app.start(tester);

    expect(find.byType(GalleryScreen), findsOneWidget);
  });

  testWidgets('${shown}_completionMarkCannotBeRead', (tester) async {
    final app = _App(
      consent: MemoryConsentStore.answered(),
      onboarding: FileFlag(
        () async => throw const FileSystemException('unreadable'),
        'onboarding-completed',
      ),
    );
    await app.start(tester);

    expect(find.byType(IntroStep), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('${routing}_screenReaderStartsOnTheTitleOfARoute', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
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
    int title(String text) => tester.getSemantics(find.text(text)).id;
    final app = _App();
    await app.start(tester);
    expect(focused.last, title('Share usage data?'));

    await app.tap(tester, 'Allow');

    expect(focused.last, title('Design your room in AR'));
    semantics.dispose();
  });

  group('the second tap of a double tap does nothing', () {
    Future<void> doubleTap(WidgetTester tester, String label) async {
      final at = tester.getCenter(find.text(label).last);
      await tester.tapAt(at);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 100));
      await tester.tapAt(at);
      for (var i = 0; i < 8; i++) {
        await tester.pump(const Duration(milliseconds: 100));
      }
    }

    testWidgets('${routing}_doubleTapOnTheAnswerDoesNotPassTheIntro', (
      tester,
    ) async {
      final app = _App();
      await app.start(tester);

      await doubleTap(tester, "Don't allow");

      expect(find.byType(IntroStep), findsOneWidget);
      expect(app.consent.written, hasLength(1));
    });

    testWidgets('${routing}_doubleTapOnLaunchContinueAnswersNothing', (
      tester,
    ) async {
      final app = _App(online: false);
      await app.start(tester);
      // Where the refusal will be.
      final probe = _App();
      await probe.start(tester);
      final deny = tester.getCenter(find.text("Don't allow"));
      await tester.pumpWidget(const SizedBox());
      await app.start(tester);

      await tester.tap(find.text('Continue'));
      for (
        var i = 0;
        i < 12 && find.byType(ConsentScreen).evaluate().isEmpty;
        i++
      ) {
        await tester.pump(const Duration(milliseconds: 20));
      }
      await tester.pump(const Duration(milliseconds: 40));
      expect(find.byType(ConsentScreen), findsOneWidget);
      await tester.tapAt(deny);
      await app.wait(tester);

      expect(find.byType(ConsentScreen), findsOneWidget);
      expect(app.consent.written, isEmpty);
    });
  });

  group('a forced update from the refresh covers the step', () {
    _App cached() => _App(
      online: false,
      cache: warmCache(_config(null)),
      clientConfig: _config('9.0.0'),
    );

    testWidgets('${routing}_forcedUpdateCoversTheConsentRequest', (
      tester,
    ) async {
      final app = cached();
      await app.start(tester);
      expect(find.byType(ConsentScreen), findsOneWidget);

      app.source.set(online: true);
      await app.wait(tester);
      expect(find.text('Update required'), findsOneWidget);
      expect(find.text('Allow').hitTestable(), findsNothing);

      await tester.binding.handlePopRoute();
      await app.wait(tester);
      expect(app.minimizer.calls, 0);
      expect(app.consent.written, isEmpty);
    });

    testWidgets('${routing}_forcedUpdateCoversTheIntroVideo', (tester) async {
      final app = cached();
      final guide = jsonBytes({
        'topics': [topicJson(1, 'designs', 'Creating the First Session')],
      });
      app.cache.records[LaunchPart.guide] = storedPart(guide);
      app.remote.bodies[LaunchPart.guide] = guide;
      await app.start(tester);
      await app.tap(tester, 'Allow');
      await app.tap(tester, 'Continue');
      expect(find.byType(IntroVideoStep), findsOneWidget);
      // Offline: the video waits for the connection.
      expect(app.videos.made, isEmpty);

      app.source.set(online: true);
      await app.wait(tester);
      for (final video in app.videos.made) {
        video.becomeReady();
      }
      await tester.pump(const Duration(seconds: 3));

      expect(find.text('Update required'), findsOneWidget);
      expect(find.text('Skip').hitTestable(), findsNothing);
      expect(app.videos.made.where((v) => v.value.playing), isEmpty);
      expect(find.byType(TipsStep), findsNothing);
    });
  });
}
