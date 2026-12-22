import 'package:flutter_test/flutter_test.dart';

import '../../support/launch_app.dart';
import '../../support/launch_fixtures.dart';

const _lost = 'Internet connection lost';
const _restored = 'Internet connection restored';
const _animation = Duration(milliseconds: 5983); // 359 frames at 60 fps

/// The three scenarios of "Connection banners wait for the launch splash"
/// (add-connectivity 3.2), on the real splash of the launch route.
void main() {
  testWidgets(
    'connectivity_connectionBannersWaitForTheLaunchSplash_realSplashOfflineLongerThanTwoSeconds',
    (tester) async {
      phoneSurface(tester);
      final app = LaunchApp(
        online: false,
        composition: await loadSplashComposition(tester),
        prefs: MemoryLaunchPrefs(firstLaunchDone: false), // cannot be skipped
      );
      await app.pump(tester);
      await tester.pump(const Duration(seconds: 4));
      expect(find.text(_lost), findsNothing, reason: 'splash is still on');
      await tester.pump(_animation);
      await tester.pump(const Duration(milliseconds: 500));
      // The splash is over; the connection has been gone for more than 2 s.
      expect(find.text(_lost), findsOneWidget);
    },
  );

  testWidgets(
    'connectivity_connectionBannersWaitForTheLaunchSplash_realSplashEndsBeforeTwoSecondsOffline',
    (tester) async {
      phoneSurface(tester);
      final app = LaunchApp(
        composition: await loadSplashComposition(tester),
        prefs: MemoryLaunchPrefs(firstLaunchDone: true),
      );
      await app.pump(tester);
      await tester.pump(const Duration(milliseconds: 300));
      app.source.set(online: false);
      await tester.pump(const Duration(milliseconds: 1000));
      // The user skips the splash 1 s after the loss.
      await tester.tapAt(const Offset(195, 400));
      await tester.pump(const Duration(milliseconds: 500));
      expect(find.text(_lost), findsNothing, reason: 'only 1.5 s without it');
      await tester.pump(const Duration(milliseconds: 700));
      expect(find.text(_lost), findsOneWidget);
    },
  );

  testWidgets(
    'connectivity_connectionBannersWaitForTheLaunchSplash_realSplashConnectionReturnsDuringTheSplash',
    (tester) async {
      phoneSurface(tester);
      final app = LaunchApp(
        online: false,
        composition: await loadSplashComposition(tester),
        prefs: MemoryLaunchPrefs(firstLaunchDone: false),
      );
      await app.pump(tester);
      await tester.pump(const Duration(seconds: 3));
      app.source.set(online: true);
      await tester.pump(const Duration(seconds: 1));
      await tester.pump(_animation);
      await tester.pumpAndSettle(const Duration(milliseconds: 100));
      // No "lost" and no "restored": the user saw neither.
      expect(find.text(_lost), findsNothing);
      expect(find.text(_restored), findsNothing);
      await tester.pump(const Duration(seconds: 5));
      expect(find.text(_lost), findsNothing);
      expect(find.text(_restored), findsNothing);
    },
  );
}
