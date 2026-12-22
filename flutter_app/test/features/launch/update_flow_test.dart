import 'dart:async';

import 'package:flutter/rendering.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/launch/domain/later_record.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/app_version.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';

import '../../support/launch_app.dart';
import '../../support/launch_fixtures.dart';

Finder get _main => find.text('MAIN SCREEN');
Finder get _forced => find.text('Update required');
Finder get _soft => find.text('Update available');
Finder get _update => find.text('Update');
Finder get _later => find.text('Later');
const _iosStandard = 'https://apps.apple.com/app/id1234567890';

LaunchApp _app({
  Map<String, dynamic>? config,
  Map<String, dynamic>? cached,
  bool online = true,
  String installed = '2.0.5',
  AppPlatform platform = AppPlatform.ios,
  String appStoreId = '1234567890',
  MemoryLaunchPrefs? prefs,
}) {
  final app = LaunchApp(
    online: online,
    installedVersion: installed,
    platform: platform,
    appStoreId: appStoreId,
    prefs: prefs ?? MemoryLaunchPrefs(firstLaunchDone: true),
    cache: cached == null ? null : warmCache(cached),
    remote: config == null ? null : remoteWith(config),
  );
  return app;
}

Map<String, dynamic> _ios({
  String? min,
  String? recommended,
  String? storeUrl,
}) => clientConfigJson(
  flutterIosMin: min,
  flutterIosRecommended: recommended,
  iosStoreUrl: storeUrl,
);

void main() {
  group('forced update', () {
    testWidgets('appLaunch_forcedUpdateBlocksTheApp_versionBelowMinimum', (
      tester,
    ) async {
      final app = _app(config: _ios(min: '2.1.0'));
      await startRepeatLaunch(tester, app);
      expect(_forced, findsOneWidget);
      expect(
        find.text(
          'An update is required to continue. Please install the latest version.',
        ),
        findsOneWidget,
      );
      expect(_update, findsOneWidget);
      expect(find.byType(FilledButton), findsOneWidget); // the only action
      expect(_main, findsNothing);
    });

    testWidgets('appLaunch_forcedUpdateBlocksTheApp_versionMeetsTheMinimum', (
      tester,
    ) async {
      final app = _app(config: _ios(min: '2.0.5+9'));
      await startRepeatLaunch(tester, app);
      await tester.pumpAndSettle();
      expect(_forced, findsNothing);
      expect(_main, findsOneWidget);
    });

    testWidgets('appLaunch_forcedUpdateBlocksTheApp_versionsAreSetPerClient', (
      tester,
    ) async {
      // Flutter Android 1.4.0 is the minimum for this client; 2.1.0 is not.
      final config = clientConfigJson(
        flutterIosMin: '2.1.0',
        flutterAndroidMin: '1.4.0',
      );
      final app = _app(
        config: config,
        platform: AppPlatform.android,
        installed: '1.5.0',
      );
      await startRepeatLaunch(tester, app);
      await tester.pumpAndSettle();
      expect(_forced, findsNothing);
      expect(_main, findsOneWidget);
    });

    testWidgets('appLaunch_forcedUpdateBlocksTheApp_cannotBeDismissed', (
      tester,
    ) async {
      final app = _app(config: _ios(min: '2.1.0'));
      await startRepeatLaunch(tester, app);
      await tester.tapAt(const Offset(20, 300));
      await tester.tapAt(const Offset(195, 700));
      await tester.pump();
      expect(_forced, findsOneWidget);
    });

    testWidgets('appLaunch_forcedUpdateBlocksTheApp_androidBackDoesNotBypass', (
      tester,
    ) async {
      final app = _app(
        config: clientConfigJson(flutterAndroidMin: '2.1.0'),
        platform: AppPlatform.android,
      );
      await startRepeatLaunch(tester, app);
      await tester.binding.handlePopRoute();
      await tester.pump();
      expect(_forced, findsOneWidget);
      expect(_main, findsNothing);
      expect(app.minimizer.calls, 0);
    });

    testWidgets(
      'appLaunch_forcedUpdateBlocksTheApp_returningFromTheStoreKeepsTheScreen',
      (tester) async {
        final app = _app(config: _ios(min: '2.1.0'));
        await startRepeatLaunch(tester, app);
        await tester.tap(_update);
        await tester.pump();
        expect(app.launcher.opened, [Uri.parse(_iosStandard)]);
        await tester.pump(const Duration(seconds: 2));
        expect(_forced, findsOneWidget);
        expect(_update, findsOneWidget);
      },
    );

    testWidgets(
      'appLaunch_forcedUpdateBlocksTheApp_forcedUpdateFromCacheWhileOffline',
      (tester) async {
        final app = _app(online: false, cached: _ios(min: '2.1.0'));
        await startRepeatLaunch(tester, app);
        expect(_forced, findsOneWidget);
        expect(app.remote.requests, isEmpty);
      },
    );

    testWidgets(
      'appLaunch_forcedUpdateBlocksTheApp_freshConfigurationLiftsACachedForcedUpdate',
      (tester) async {
        // Offline start on a cached minimum; the connection returns and the
        // fresh configuration no longer requires the update.
        final app = _app(
          online: false,
          cached: _ios(min: '2.1.0'),
          config: _ios(min: '2.0.0', recommended: '2.5.0'),
        );
        await startRepeatLaunch(tester, app);
        expect(_forced, findsOneWidget);
        app.source.set(online: true);
        await tester.pumpAndSettle();
        expect(_forced, findsNothing);
        // Routing goes on, without the soft dialog.
        expect(_soft, findsNothing);
        expect(_main, findsOneWidget);
      },
    );

    testWidgets(
      'appLaunch_forcedUpdateBlocksTheApp_blockingScreenIsNotReplacedByLoadingDuringTheBackgroundAttempt',
      (tester) async {
        final gate = Completer<RemoteResult>();
        final app = LaunchApp(
          online: false,
          installedVersion: '2.0.5',
          prefs: MemoryLaunchPrefs(firstLaunchDone: true),
          cache: warmCache(_ios(min: '2.1.0')),
          remote: FakeLaunchRemote()..responder = (part, etag) => gate.future,
        );
        await startRepeatLaunch(tester, app);
        expect(_forced, findsOneWidget);
        app.source.set(online: true);
        await tester.pump(const Duration(milliseconds: 300));
        // The attempt runs (requests are out), the blocking screen stays.
        expect(app.remote.requests, isNotEmpty);
        expect(_forced, findsOneWidget);
        expect(find.byType(CircularProgressIndicator), findsNothing);
        gate.complete(const RemoteStatus(500));
        await tester.pumpAndSettle();
        expect(_forced, findsOneWidget);
      },
    );

    testWidgets(
      'appLaunch_forcedUpdateBlocksTheApp_cachedForcedUpdateStaysWhenRefreshFailsOrStillRequiresIt',
      (tester) async {
        final failing = _app(
          online: false,
          cached: _ios(min: '2.1.0'),
          config: _ios(min: '2.0.0'),
        );
        await startRepeatLaunch(tester, failing);
        failing.remote.responder = (part, etag) async =>
            const RemoteStatus(500);
        failing.source.set(online: true);
        await tester.pumpAndSettle();
        expect(_forced, findsOneWidget);

        await tester.pumpWidget(const SizedBox());
        final still = _app(
          online: false,
          cached: _ios(min: '2.1.0'),
          config: _ios(min: '2.3.0'),
        );
        await startRepeatLaunch(tester, still);
        still.source.set(online: true);
        await tester.pumpAndSettle();
        expect(_forced, findsOneWidget);
        expect(_main, findsNothing);
      },
    );

    testWidgets(
      'appLaunch_forcedUpdateBlocksTheApp_appliesWhenCatalogIsUnavailableAfterContinue',
      (tester) async {
        // No catalog (server failure) but a cached minimum above the
        // installed version: the error screen first, the blocking screen
        // only after "Continue".
        final cache = MemoryLaunchCache({
          LaunchPart.clientConfig: storedPart(jsonBytes(_ios(min: '2.1.0'))),
        });
        final app = LaunchApp(
          installedVersion: '2.0.5',
          prefs: MemoryLaunchPrefs(firstLaunchDone: true),
          cache: cache,
          remote: FakeLaunchRemote()
            ..responder = (part, etag) async => const RemoteStatus(500),
        );
        await startRepeatLaunch(tester, app);
        expect(find.text('Something went wrong'), findsOneWidget);
        expect(_forced, findsNothing);
        await tester.tap(find.text('Continue'));
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 300));
        expect(_forced, findsOneWidget);
      },
    );
  });

  group('update action', () {
    testWidgets('appLaunch_updateActionOpensTheStorePage_iosOpensTheAppStore', (
      tester,
    ) async {
      final app = _app(config: _ios(min: '2.1.0'));
      await startRepeatLaunch(tester, app);
      await tester.tap(_update);
      await tester.pump();
      expect(app.launcher.opened.single.toString(), _iosStandard);
    });

    testWidgets(
      'appLaunch_updateActionOpensTheStorePage_allowedConfiguredLinkIsOpened',
      (tester) async {
        const link = 'https://apps.apple.com/us/app/roomplannerar/id1234567890';
        final app = _app(
          config: _ios(min: '2.1.0', storeUrl: link),
        );
        await startRepeatLaunch(tester, app);
        await tester.tap(_update);
        await tester.pump();
        expect(app.launcher.opened.single.toString(), link);
      },
    );

    testWidgets(
      'appLaunch_updateActionOpensTheStorePage_disallowedLinkOpensTheStandardPage',
      (tester) async {
        final app = _app(
          config: _ios(
            min: '2.1.0',
            storeUrl: 'https://apps.apple.com.evil.com/app/id1234567890',
          ),
        );
        await startRepeatLaunch(tester, app);
        await tester.tap(_update);
        await tester.pump();
        expect(app.launcher.opened.single.toString(), _iosStandard);
      },
    );

    testWidgets(
      'appLaunch_updateActionOpensTheStorePage_storeCannotBeOpenedShowsAMessage',
      (tester) async {
        final app = _app(config: _ios(min: '2.1.0'));
        app.launcher.canOpen = (_) => false;
        await startRepeatLaunch(tester, app);
        await tester.tap(_update);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 300));
        expect(find.text('The store could not be opened'), findsOneWidget);
        expect(_forced, findsOneWidget);
      },
    );

    testWidgets(
      'appLaunch_updateActionOpensTheStorePage_unknownAppStoreIdShowsTheMessage',
      (tester) async {
        final app = _app(
          config: _ios(min: '2.1.0'),
          appStoreId: '',
        );
        await startRepeatLaunch(tester, app);
        await tester.tap(_update);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 300));
        expect(app.launcher.opened, isEmpty);
        expect(find.text('The store could not be opened'), findsOneWidget);
      },
    );

    testWidgets(
      'appLaunch_updateActionOpensTheStorePage_flutterAndroidHasNoStoreListing',
      (tester) async {
        // A link in the configuration must not be opened even if it is well
        // formed for another client.
        final config = {
          'clients': {
            'flutterAndroid': {
              'minVersion': '2.1.0',
              'storeUrl': 'https://play.google.com/store/apps/details?id=com.roomplannerar.flutter',
            },
          },
        };
        final app = _app(config: config, platform: AppPlatform.android);
        await startRepeatLaunch(tester, app);
        await tester.tap(_update);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 300));
        expect(app.launcher.opened, isEmpty);
        expect(
          find.text(
            'Install the new version from the test distribution channel you received the app from.',
          ),
          findsOneWidget,
        );
        // The blocking screen stays.
        expect(_forced, findsOneWidget);
        await tester.pump(const Duration(seconds: 7));
      },
    );
  });

  group('soft update', () {
    testWidgets(
      'appLaunch_softUpdateCanBePostponed_versionBelowRecommendedShowsTheDialog',
      (tester) async {
        final app = _app(
          config: _ios(min: '2.0.0', recommended: '2.2.0'),
          installed: '2.1.0',
        );
        await startRepeatLaunch(tester, app);
        expect(_soft, findsOneWidget);
        expect(_update, findsOneWidget);
        expect(_later, findsOneWidget);
        expect(_main, findsNothing);
      },
    );

    testWidgets(
      'appLaunch_softUpdateCanBePostponed_laterContinuesTheLaunchAndStoresTheVersion',
      (tester) async {
        final app = _app(
          config: _ios(min: '2.0.0', recommended: '2.2.0'),
          installed: '2.1.0',
        );
        await startRepeatLaunch(tester, app);
        await tester.tap(_later);
        await tester.pumpAndSettle();
        expect(_soft, findsNothing);
        expect(_main, findsOneWidget);
        expect(app.prefs.later!.version, AppVersion.tryParse('2.2.0'));
      },
    );

    testWidgets(
      'appLaunch_softUpdateCanBePostponed_tapOutsideKeepsTheSoftUpdateDialog',
      (tester) async {
        final app = _app(
          config: _ios(min: '2.0.0', recommended: '2.2.0'),
          installed: '2.1.0',
        );
        await startRepeatLaunch(tester, app);
        await tester.tapAt(const Offset(10, 10));
        await tester.tapAt(const Offset(380, 830));
        await tester.pump();
        expect(_soft, findsOneWidget);
        expect(app.prefs.later, isNull); // not postponed
      },
    );

    testWidgets('appLaunch_softUpdateCanBePostponed_androidBackActsAsLater', (
      tester,
    ) async {
      final app = _app(
        config: clientConfigJson(
          flutterAndroidMin: '2.0.0',
          flutterAndroidRecommended: '2.2.0',
        ),
        platform: AppPlatform.android,
        installed: '2.1.0',
      );
      await startRepeatLaunch(tester, app);
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      expect(_soft, findsNothing);
      expect(_main, findsOneWidget);
      expect(app.prefs.later!.version, AppVersion.tryParse('2.2.0'));
    });

    testWidgets(
      'appLaunch_softUpdateCanBePostponed_postponedDialogIsNotRepeatedOnNextLaunches',
      (tester) async {
        final app = _app(
          config: _ios(min: '2.0.0', recommended: '2.2.0'),
          installed: '2.1.0',
          prefs: MemoryLaunchPrefs(
            firstLaunchDone: true,
            later: LaterRecord(
              version: AppVersion.tryParse('2.2.0')!,
              postponedAt: DateTime.now().toUtc().subtract(
                const Duration(days: 3),
              ),
            ),
          ),
        );
        await startRepeatLaunch(tester, app);
        await tester.pumpAndSettle();
        expect(_soft, findsNothing);
        expect(_main, findsOneWidget);
      },
    );

    testWidgets(
      'appLaunch_softUpdateCanBePostponed_dialogReturnsAfterSevenDays',
      (tester) async {
        final app = _app(
          config: _ios(min: '2.0.0', recommended: '2.2.0'),
          installed: '2.1.0',
          prefs: MemoryLaunchPrefs(
            firstLaunchDone: true,
            later: LaterRecord(
              version: AppVersion.tryParse('2.2.0')!,
              postponedAt: DateTime.now().toUtc().subtract(
                const Duration(days: 8),
              ),
            ),
          ),
        );
        await startRepeatLaunch(tester, app);
        expect(_soft, findsOneWidget);
      },
    );

    testWidgets(
      'appLaunch_softUpdateCanBePostponed_newRecommendedVersionShowsTheDialogAgain',
      (tester) async {
        final app = _app(
          config: _ios(min: '2.0.0', recommended: '2.3.0'),
          installed: '2.1.0',
          prefs: MemoryLaunchPrefs(
            firstLaunchDone: true,
            later: LaterRecord(
              version: AppVersion.tryParse('2.2.0')!,
              postponedAt: DateTime.now().toUtc().subtract(
                const Duration(days: 1),
              ),
            ),
          ),
        );
        await startRepeatLaunch(tester, app);
        expect(_soft, findsOneWidget);
      },
    );

    testWidgets(
      'appLaunch_softUpdateCanBePostponed_updateOpensTheStoreAndKeepsTheDialog',
      (tester) async {
        final app = _app(
          config: _ios(min: '2.0.0', recommended: '2.2.0'),
          installed: '2.1.0',
        );
        await startRepeatLaunch(tester, app);
        await tester.tap(_update);
        await tester.pump();
        expect(app.launcher.opened, hasLength(1));
        await tester.pump(const Duration(seconds: 2));
        expect(_soft, findsOneWidget);
        expect(_later, findsOneWidget);
        expect(app.prefs.later, isNull); // "Update" writes no record
      },
    );

    testWidgets(
      'appLaunch_softUpdateCanBePostponed_flutterAndroidUpdateShowsTheTestChannelMessage',
      (tester) async {
        final app = _app(
          config: clientConfigJson(
            flutterAndroidMin: '2.0.0',
            flutterAndroidRecommended: '2.2.0',
          ),
          platform: AppPlatform.android,
          installed: '2.1.0',
        );
        await startRepeatLaunch(tester, app);
        await tester.tap(_update);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 300));
        expect(app.launcher.opened, isEmpty);
        expect(
          find.textContaining('test distribution channel'),
          findsOneWidget,
        );
        expect(_soft, findsOneWidget);
        await tester.pump(const Duration(seconds: 7));
      },
    );

    testWidgets('appLaunch_softUpdateCanBePostponed_noSoftUpdateOnCachedData', (
      tester,
    ) async {
      final app = _app(
        online: false,
        cached: _ios(min: '2.0.0', recommended: '2.2.0'),
        installed: '2.1.0',
      );
      await startRepeatLaunch(tester, app);
      await tester.pumpAndSettle();
      expect(_soft, findsNothing);
      expect(_main, findsOneWidget);
    });

    testWidgets(
      'appLaunch_softUpdateCanBePostponed_freshCatalogWithCachedClientConfiguration',
      (tester) async {
        // The configuration part of the response is invalid, so the cached copy
        // is used; it recommends a newer version, but no dialog appears.
        final bodies = validBodies();
        bodies[LaunchPart.clientConfig] = jsonBytes({'clients': 'broken'});
        final app = LaunchApp(
          installedVersion: '2.1.0',
          prefs: MemoryLaunchPrefs(firstLaunchDone: true),
          cache: warmCache(_ios(min: '2.0.0', recommended: '2.2.0')),
          remote: FakeLaunchRemote(bodies: bodies),
        );
        await startRepeatLaunch(tester, app);
        await tester.pumpAndSettle();
        expect(_soft, findsNothing);
        expect(_main, findsOneWidget);
      },
    );

    testWidgets(
      'appLaunch_versionComparison_minimumAboveRecommendedShowsOnlyTheForcedScreen',
      (tester) async {
        final app = _app(
          config: _ios(min: '2.3.0', recommended: '2.2.0'),
          installed: '2.1.0',
        );
        await startRepeatLaunch(tester, app);
        expect(_forced, findsOneWidget);
        expect(_soft, findsNothing);
      },
    );

    testWidgets(
      'appLaunch_versionComparison_invalidVersionInConfigurationIsIgnored',
      (tester) async {
        final app = _app(config: _ios(min: 'abc'));
        await startRepeatLaunch(tester, app);
        await tester.pumpAndSettle();
        expect(_forced, findsNothing);
        expect(_main, findsOneWidget);
      },
    );

    testWidgets(
      'appLaunch_softUpdateCanBePostponed_focusOrderMatchesTheVisibleOrder',
      (tester) async {
        final handle = tester.ensureSemantics();
        final app = _app(
          config: _ios(min: '2.0.0', recommended: '2.2.0'),
          installed: '2.1.0',
        );
        await startRepeatLaunch(tester, app);
        // Side by side: Later, then Update.
        final order = _labelsInTraversalOrder(tester, ['Later', 'Update']);
        expect(order, ['Later', 'Update']);
        handle.dispose();
      },
    );
  });
}

/// The given labels in screen-reader traversal order.
List<String> _labelsInTraversalOrder(WidgetTester tester, List<String> labels) {
  final found = <String>[];
  void visit(SemanticsNode node) {
    final label = node.label;
    for (final l in labels) {
      if (label == l) found.add(l);
    }
    node
        .debugListChildrenInOrder(DebugSemanticsDumpOrder.traversalOrder)
        .forEach(visit);
  }

  visit(tester.getSemantics(find.byType(Scaffold).first));
  return found;
}
