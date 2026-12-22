import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_controller.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_view.dart';

import '../../support/banner_app.dart';
import '../../support/fake_connectivity.dart';

const _lost = 'Internet connection lost';
const _restored = 'Internet connection restored';

Future<FakeConnectivitySource> _start(
  WidgetTester tester, {
  bool online = true,
  Widget? home,
}) async {
  final source = FakeConnectivitySource(online: online);
  await tester.pumpWidget(BannerHarness(source: source, home: home));
  await tester.pump();
  return source;
}

Future<void> _elapse(WidgetTester tester, Duration d) async {
  await tester.pump(d);
  await tester.pump(const Duration(milliseconds: 250)); // animation
}

ProviderContainer _container(WidgetTester tester) =>
    ProviderScope.containerOf(tester.element(find.byType(MaterialApp)));

void main() {
  testWidgets(
    'connectivity_connectionLostBanner_launchWithConnectionShowsNone',
    (tester) async {
      await _start(tester);
      await _elapse(tester, const Duration(seconds: 5));
      expect(find.text(_lost), findsNothing);
      expect(find.text(_restored), findsNothing);
    },
  );

  testWidgets(
    'connectivity_connectionLostBanner_launchWithoutConnectionShowsAfterTwoSeconds',
    (tester) async {
      await _start(tester, online: false);
      await tester.pump(const Duration(milliseconds: 1900));
      expect(find.text(_lost), findsNothing);
      await _elapse(tester, const Duration(milliseconds: 200));
      expect(find.text(_lost), findsOneWidget);
    },
  );

  testWidgets(
    'connectivity_connectionLostBanner_shortOutageDoesNotShowBanner',
    (tester) async {
      final source = await _start(tester);
      source.set(online: false);
      await tester.pump(const Duration(milliseconds: 1500));
      source.set(online: true);
      await _elapse(tester, const Duration(seconds: 5));
      expect(find.text(_lost), findsNothing);
      expect(find.text(_restored), findsNothing);
    },
  );

  testWidgets(
    'connectivity_connectionLostBanner_remainsUntilRestoredAndIsNotDismissed',
    (tester) async {
      final source = await _start(tester);
      source.set(online: false);
      await _elapse(tester, const Duration(seconds: 2));
      expect(find.text(_lost), findsOneWidget);
      await _elapse(tester, const Duration(minutes: 5));
      expect(find.text(_lost), findsOneWidget);
      // Not interactive: a tap on the banner reaches the screen below it.
      await tester.tap(find.text(_lost), warnIfMissed: false);
      expect(find.text(_lost), findsOneWidget);
    },
  );

  testWidgets('connectivity_connectionLostBanner_persistsAcrossNavigation', (
    tester,
  ) async {
    final source = await _start(tester);
    source.set(online: false);
    await _elapse(tester, const Duration(seconds: 2));
    await tester.tap(find.byKey(const Key('open')));
    await tester.pumpAndSettle();
    expect(find.text('Second'), findsOneWidget);
    expect(find.text(_lost), findsOneWidget);
  });

  testWidgets('connectivity_connectionLostBanner_repeatedLossDoesNotStack', (
    tester,
  ) async {
    final source = await _start(tester);
    for (var i = 0; i < 3; i++) {
      source.set(online: false);
      await tester.pump();
      source.setSilently(online: false);
    }
    await _elapse(tester, const Duration(seconds: 3));
    expect(find.text(_lost), findsOneWidget);
  });

  testWidgets(
    'connectivity_connectionLostBanner_doesNotBlockControlsUnderOrBesideIt',
    (tester) async {
      final source = await _start(tester);
      source.set(online: false);
      await _elapse(tester, const Duration(seconds: 2));
      final banner = tester.getRect(find.byType(ConnectivityBannerView));
      final appBar = tester.getRect(find.byType(AppBar));
      // Banner top = app bar bottom + 8; the app bar's buttons stay reachable.
      expect(banner.top, appBar.bottom + 8);
      final before = tester.getCenter(find.byKey(const Key('appBarButton')));
      expect(banner.contains(before), isFalse);
      // The screen under the banner still takes taps.
      await tester.tap(find.byKey(const Key('open')));
      await tester.pumpAndSettle();
      expect(find.text('Second'), findsOneWidget);
    },
  );

  testWidgets(
    'connectivity_connectionLostBanner_fullScreenScreenWithoutBarUsesSafeAreaTopPlusEight',
    (tester) async {
      tester.view.padding = const FakeViewPadding(top: 59 * 3); // dpr 3
      tester.view.devicePixelRatio = 3;
      addTearDown(tester.view.reset);
      final source = await _start(
        tester,
        online: false,
        home: const Scaffold(body: SizedBox.expand()),
      );
      expect(source, isNotNull);
      await _elapse(tester, const Duration(seconds: 2));
      expect(tester.getTopLeft(find.byType(ConnectivityBannerView)).dy, 59 + 8);
    },
  );

  testWidgets(
    'connectivity_connectionRestoredBanner_replacesLostAndHidesAfterThreeSeconds',
    (tester) async {
      final source = await _start(tester);
      source.set(online: false);
      await _elapse(tester, const Duration(seconds: 2));
      source.set(online: true);
      await _elapse(tester, Duration.zero);
      expect(find.text(_lost), findsNothing);
      expect(find.text(_restored), findsOneWidget);
      await _elapse(tester, const Duration(milliseconds: 2500));
      expect(find.text(_restored), findsOneWidget);
      await _elapse(tester, const Duration(milliseconds: 600));
      expect(find.text(_restored), findsNothing);
    },
  );

  testWidgets(
    'connectivity_connectionRestoredBanner_noRestoredWithoutPreviousLost',
    (tester) async {
      final source = await _start(tester);
      source.set(online: true); // system says "available" again
      await _elapse(tester, const Duration(seconds: 5));
      expect(find.text(_restored), findsNothing);
    },
  );

  testWidgets(
    'connectivity_connectionRestoredBanner_lostAgainHidesRestoredAndShowsLostAfterTwoSeconds',
    (tester) async {
      final source = await _start(tester);
      source.set(online: false);
      await _elapse(tester, const Duration(seconds: 2));
      source.set(online: true);
      await _elapse(tester, const Duration(seconds: 1));
      expect(find.text(_restored), findsOneWidget);
      source.set(online: false);
      await _elapse(tester, Duration.zero);
      expect(find.text(_restored), findsNothing);
      expect(find.text(_lost), findsNothing);
      await _elapse(tester, const Duration(seconds: 2));
      expect(find.text(_lost), findsOneWidget);
      await _elapse(tester, const Duration(seconds: 30));
      expect(find.text(_lost), findsOneWidget);
    },
  );

  testWidgets(
    'connectivity_connectionRestoredBanner_restoredInBackgroundShowsOnReturn',
    (tester) async {
      final source = await _start(tester);
      source.set(online: false);
      await _elapse(tester, const Duration(seconds: 2));
      goToBackground(tester);
      await tester.pump();
      source.set(online: true);
      // Longer than the 3 s display time: it must not be consumed unseen.
      await _elapse(tester, const Duration(seconds: 10));
      goToForeground(tester);
      await _elapse(tester, Duration.zero);
      expect(find.text(_lost), findsNothing);
      expect(find.text(_restored), findsOneWidget);
      await _elapse(tester, const Duration(seconds: 4));
      expect(find.text(_restored), findsNothing);
    },
  );

  testWidgets(
    'connectivity_connectionStateIsTrackedAcrossTheApp_stateChangedInBackgroundShowsLostBannerOnReturn',
    (tester) async {
      final source = await _start(tester);
      goToBackground(tester);
      await tester.pump();
      source.setSilently(online: false);
      goToForeground(tester);
      await _elapse(tester, const Duration(seconds: 2));
      expect(find.text(_lost), findsOneWidget);
    },
  );

  testWidgets(
    'connectivity_connectionBannersWaitForTheLaunchSplash_offlineSplashLongerThanTwoSeconds',
    (tester) async {
      final source = FakeConnectivitySource(online: false);
      await tester.pumpWidget(BannerHarness(source: source));
      _container(tester).read(bannerSuppressionProvider.notifier).suppress();
      await tester.pump();
      await _elapse(tester, const Duration(seconds: 10)); // "splash"
      expect(find.text(_lost), findsNothing);
      _container(tester).read(bannerSuppressionProvider.notifier).release();
      await _elapse(tester, Duration.zero);
      expect(find.text(_lost), findsOneWidget);
    },
  );

  testWidgets(
    'connectivity_connectionBannersWaitForTheLaunchSplash_splashEndsBeforeTwoSecondsOffline',
    (tester) async {
      final source = FakeConnectivitySource();
      await tester.pumpWidget(BannerHarness(source: source));
      final notifier = _container(
        tester,
      ).read(bannerSuppressionProvider.notifier)..suppress();
      await tester.pump();
      source.set(online: false);
      await tester.pump(const Duration(milliseconds: 1000));
      notifier.release(); // splash skipped 1 s after the loss
      await tester.pump(const Duration(milliseconds: 500));
      expect(find.text(_lost), findsNothing);
      await _elapse(tester, const Duration(milliseconds: 600));
      expect(find.text(_lost), findsOneWidget);
    },
  );

  testWidgets(
    'connectivity_connectionBannersWaitForTheLaunchSplash_connectionReturnsDuringTheSplash',
    (tester) async {
      final source = FakeConnectivitySource(online: false);
      await tester.pumpWidget(BannerHarness(source: source));
      final notifier = _container(
        tester,
      ).read(bannerSuppressionProvider.notifier)..suppress();
      await tester.pump();
      await _elapse(tester, const Duration(seconds: 5));
      source.set(online: true);
      await _elapse(tester, const Duration(seconds: 1));
      notifier.release();
      await _elapse(tester, const Duration(seconds: 5));
      expect(find.text(_lost), findsNothing);
      expect(find.text(_restored), findsNothing);
    },
  );

  group('accessibility', () {
    testWidgets(
      'connectivity_connectionBannersAreAccessible_androidTalkBackLiveRegionWithoutFocus',
      (tester) async {
        debugDefaultTargetPlatformOverride = TargetPlatform.android;
        final handle = tester.ensureSemantics();
        final announcements = _captureAnnouncements(tester);
        try {
          final source = await _start(tester);
          source.set(online: false);
          await _elapse(tester, const Duration(seconds: 2));
          final node = tester.getSemantics(
            find.bySemanticsLabel(
              RegExp('Internet connection (lost|restored)'),
            ),
          );
          expect(node, isSemantics(label: _lost, isLiveRegion: true));
          // Nothing moves the accessibility focus to the banner...
          expect(node, isNot(isSemantics(isFocused: true)));
          // ...and no separate (focus-stealing or duplicate) announcement is
          // posted: TalkBack reads the live region.
          expect(announcements, isEmpty);
          source.set(online: true);
          await _elapse(tester, Duration.zero);
          expect(
            tester.getSemantics(
              find.bySemanticsLabel(
                RegExp('Internet connection (lost|restored)'),
              ),
            ),
            isSemantics(label: _restored, isLiveRegion: true),
          );
          expect(announcements, isEmpty);
        } finally {
          handle.dispose();
          debugDefaultTargetPlatformOverride = null;
        }
      },
    );

    testWidgets(
      'connectivity_connectionBannersAreAccessible_iosVoiceOverAnnouncesWithoutFocus',
      (tester) async {
        debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
        final handle = tester.ensureSemantics();
        final announcements = _captureAnnouncements(tester);
        try {
          final source = await _start(tester);
          source.set(online: false);
          await _elapse(tester, const Duration(seconds: 2));
          expect(announcements, [_lost]);
          final node = tester.getSemantics(
            find.bySemanticsLabel(
              RegExp('Internet connection (lost|restored)'),
            ),
          );
          expect(node, isNot(isSemantics(isFocused: true)));
          source.set(online: true);
          await _elapse(tester, Duration.zero);
          // Only the new text is announced; hiding is silent.
          expect(announcements, [_lost, _restored]);
          await _elapse(tester, const Duration(seconds: 5));
          expect(announcements, [_lost, _restored]);
        } finally {
          handle.dispose();
          debugDefaultTargetPlatformOverride = null;
        }
      },
    );

    testWidgets(
      'connectivity_connectionBannersAreAccessible_focusStaysOnTheFocusedControl',
      (tester) async {
        final handle = tester.ensureSemantics();
        try {
          final source = await _start(tester);
          final focus = Focus.of(tester.element(find.text('Open')))
            ..requestFocus();
          await tester.pump();
          expect(focus.hasPrimaryFocus, isTrue);
          source.set(online: false);
          await _elapse(tester, const Duration(seconds: 2));
          expect(find.text(_lost), findsOneWidget);
          // The banner did not take the focus, and the screen reader focus.
          expect(focus.hasPrimaryFocus, isTrue);
          expect(
            tester.getSemantics(find.text('Open')),
            isSemantics(isFocused: true),
          );
        } finally {
          handle.dispose();
        }
      },
    );
  });
}

/// Collects messages posted to the platform accessibility channel.
List<String> _captureAnnouncements(WidgetTester tester) {
  final messages = <String>[];
  tester.binding.defaultBinaryMessenger.setMockDecodedMessageHandler<dynamic>(
    SystemChannels.accessibility,
    (message) async {
      final map = message as Map<Object?, Object?>;
      if (map['type'] == 'announce') {
        messages.add(
          (map['data']! as Map<Object?, Object?>)['message']! as String,
        );
      }
    },
  );
  addTearDown(
    () => tester.binding.defaultBinaryMessenger
        .setMockDecodedMessageHandler<dynamic>(
          SystemChannels.accessibility,
          null,
        ),
  );
  return messages;
}
