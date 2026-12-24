import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_session_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_ar_bridge.dart';

void main() {
  late FakeArSessionBridge bridge;

  FakeArSession session() => bridge.sessions.single;

  setUp(() => bridge = FakeArSessionBridge());

  Future<void> open(WidgetTester tester) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: [arBridgeProvider.overrideWithValue(bridge)],
        child: MaterialApp(
          theme: AppTheme.light(),
          supportedLocales: AppLocalizations.supportedLocales,
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          home: Builder(
            builder: (context) => Scaffold(
              body: TextButton(
                onPressed: () => Navigator.of(context).push<void>(
                  MaterialPageRoute(
                    builder: (context) => ArSessionScreen(
                      onExit: () => Navigator.of(context).pop(),
                    ),
                  ),
                ),
                child: const Text('main'),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('main'));
    // The spinner of "Starting" never settles.
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));
  }

  Future<void> step(
    WidgetTester tester,
    SceneSetup setup, [
    ArTracking tracking = ArTracking.normal,
  ]) async {
    session().emitSetup(setup, tracking: tracking);
    await tester.pumpAndSettle();
  }

  testWidgets('arSessionSetup_arSessionStartStates_sessionStarts', (
    tester,
  ) async {
    await open(tester);
    expect(find.text('Starting'), findsOneWidget);
    expect(find.text('Cancel'), findsOneWidget);
    await step(tester, const SetupStartPosition(actionsEnabled: true));
    expect(find.text('Starting'), findsNothing);
    expect(find.text('Scan'), findsOneWidget);
    expect(bridge.sessions, hasLength(1));
  });

  testWidgets('arSessionSetup_startPositionStep_actionsWaitForTracking', (
    tester,
  ) async {
    await open(tester);
    await step(tester, const SetupStartPosition(actionsEnabled: false));
    await tester.tap(find.text('Scan'));
    await tester.tap(find.text('Skip'));
    expect(session().commands, isEmpty);
    await step(tester, const SetupStartPosition(actionsEnabled: true));
    await tester.tap(find.text('Scan'));
    await tester.pumpAndSettle();
    expect(session().commands, ['scan']);
    // The instruction: 0 % and no "Skip".
    expect(find.text('0%'), findsOneWidget);
    expect(find.text('Skip'), findsNothing);
  });

  testWidgets('arSessionSetup_startPositionStep_skip', (tester) async {
    await open(tester);
    await step(tester, const SetupStartPosition(actionsEnabled: true));
    await tester.tap(find.text('Skip'));
    await tester.pumpAndSettle();
    expect(session().commands, ['skip']);
  });

  testWidgets('arSessionSetup_surroundingsScanProgress_toReadyForPlacement', (
    tester,
  ) async {
    await open(tester);
    await step(tester, const SetupScanning(progressPercent: 40));
    expect(find.text('40%'), findsOneWidget);
    await step(tester, const SetupCompleted());
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    expect(session().commands, ['confirm']);
    expect(find.text('Cancel'), findsNothing);
    await tester.tap(find.text('Close'));
    await tester.pumpAndSettle();
    expect(find.text('main'), findsOneWidget);
    expect(session().commands, ['confirm', 'close']);
  });

  testWidgets('arSessionSetup_lookingAwayFromTheScanGrid_restart', (
    tester,
  ) async {
    await open(tester);
    await step(
      tester,
      const SetupScanning(progressPercent: 40, gridHint: GridHint.offerRestart),
    );
    await tester.tap(find.bySemanticsLabel('Restart'));
    await tester.pumpAndSettle();
    expect(session().commands, ['restart']);
    expect(find.text('Scan'), findsOneWidget);
  });

  testWidgets(
    'arSessionSetup_exitBeforeTheSessionIsReady_cancelWhileStarting',
    (tester) async {
      await open(tester);
      await tester.tap(find.text('Cancel'));
      await tester.pumpAndSettle();
      expect(find.text('main'), findsOneWidget);
      expect(session().commands, ['close']);
      expect(session().isClosed, isTrue);
    },
  );

  testWidgets('arSessionSetup_exitBeforeTheSessionIsReady_androidBack', (
    tester,
  ) async {
    await open(tester);
    await step(tester, const SetupStartPosition(actionsEnabled: true));
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.text('main'), findsOneWidget);
    expect(session().commands, ['close']);
  });

  testWidgets('arSessionSetup_exitBeforeTheSessionIsReady_iosNoSwipeBack', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    await open(tester);
    await step(tester, const SetupStartPosition(actionsEnabled: true));
    await tester.dragFrom(const Offset(2, 300), const Offset(600, 0));
    await tester.pumpAndSettle();
    expect(find.text('Scan'), findsOneWidget);
    expect(session().commands, isEmpty);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('arSessionSetup_arSessionFailure_retryAndClose', (tester) async {
    await open(tester);
    session().emit(const ArSessionFailed(ArSessionError.cameraUnavailable));
    await tester.pumpAndSettle();
    expect(find.text('Could not start AR'), findsOneWidget);
    await tester.tap(find.text('Retry'));
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('Starting'), findsOneWidget);
    session().emit(const ArSessionFailed(ArSessionError.runtimeFailed));
    await tester.pumpAndSettle();
    expect(find.text('AR session stopped'), findsOneWidget);
    await tester.tap(find.text('Close'));
    await tester.pumpAndSettle();
    expect(find.text('main'), findsOneWidget);
    expect(session().commands, ['retry', 'close']);
  });

  testWidgets('arSessionSetup_newDesignOpensTheArSession_anotherAfterExit', (
    tester,
  ) async {
    await open(tester);
    await tester.tap(find.text('Cancel'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('main'));
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));
    expect(bridge.sessions, hasLength(2));
    expect(bridge.sessions.first.isClosed, isTrue);
    expect(bridge.sessions.last.isClosed, isFalse);
  });

  testWidgets('arSessionSetup_arSessionStartStates_cameraViewStaysInTheTree', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await open(tester);
    // "Starting" ends with the first camera frame: the view has to be there.
    final view = tester.element(find.byType(ArView));
    session().emit(const ArSessionFailed(ArSessionError.runtimeFailed));
    await tester.pumpAndSettle();
    expect(tester.element(find.byType(ArView)), same(view));
    await tester.tap(find.text('Retry'));
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('Starting'), findsOneWidget);
    expect(tester.element(find.byType(ArView)), same(view));
    session().emitSetup(const SetupStartPosition(actionsEnabled: true));
    await tester.pumpAndSettle();
    expect(tester.element(find.byType(ArView)), same(view));
    expect(
      find.ancestor(
        of: find.byType(ArView),
        matching: find.byType(ExcludeSemantics),
      ),
      findsWidgets,
    );
    semantics.dispose();
  });
}
