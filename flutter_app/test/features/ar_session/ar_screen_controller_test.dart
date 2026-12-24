import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/features/ar_session/domain/ar_screen_state.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_screen_controller.dart';

import '../../support/fake_ar_bridge.dart';

const _position = SetupStartPosition(actionsEnabled: true);
const _second = Duration(seconds: 1);

void main() {
  late FakeArSession session;
  late FakeArSessionBridge bridge;
  late ProviderContainer container;

  ArScreenState read() => container.read(arScreenProvider);

  Future<void> open(WidgetTester tester) async {
    session = FakeArSession();
    bridge = FakeArSessionBridge(session);
    container = ProviderContainer(
      overrides: [arBridgeProvider.overrideWithValue(bridge)],
    );
    container.listen(arScreenProvider, (_, _) {});
  }

  /// Delivers the states of the session.
  Future<void> emit(
    WidgetTester tester,
    SceneSetup setup, [
    ArTracking tracking = ArTracking.normal,
  ]) async {
    session.emitSetup(setup, tracking: tracking);
    await tester.pump();
  }

  const hints = 'arSessionSetup_trackingGuidanceHints';

  testWidgets('${hints}_staysAtLeastASecond', (tester) async {
    await open(tester);
    await emit(tester, _position, ArTracking.excessiveMotion);
    expect(read().hint, ArTracking.excessiveMotion);
    await emit(tester, _position);
    expect(read().hint, ArTracking.excessiveMotion);
    await tester.pump(_second);
    expect(read().hint, isNull);
    container.dispose();
  });

  testWidgets('${hints}_latestOneAfterTheSecond', (tester) async {
    await open(tester);
    await emit(tester, _position, ArTracking.excessiveMotion);
    await emit(tester, _position, ArTracking.insufficientLight);
    await emit(tester, _position, ArTracking.insufficientFeatures);
    await tester.pump(_second);
    expect(read().hint, ArTracking.insufficientFeatures);
    await tester.pump(_second);
    await emit(tester, _position);
    expect(read().hint, isNull);
    container.dispose();
  });

  testWidgets('${hints}_sameReasonSoonAfterIsQuiet', (tester) async {
    await open(tester);
    await emit(tester, _position, ArTracking.excessiveMotion);
    expect(read().quietHint, isFalse);
    await tester.pump(_second);
    await emit(tester, _position);
    await emit(tester, _position, ArTracking.excessiveMotion);
    expect(read().quietHint, isTrue);
    await tester.pump(_second);
    await emit(tester, _position);
    await tester.pump(const Duration(seconds: 5));
    await emit(tester, _position, ArTracking.excessiveMotion);
    expect(read().quietHint, isFalse);
    container.dispose();
  });

  testWidgets('arSessionSetup_readyForPlacementState_noticeForThreeSeconds', (
    tester,
  ) async {
    await open(tester);
    await emit(tester, const SetupCompleted());
    await container.read(arScreenProvider.notifier).confirm();
    await tester.pump();
    expect(read().readyNotice, isTrue);
    await tester.pump(const Duration(milliseconds: 2900));
    expect(read().readyNotice, isTrue);
    // Coming back from the background repeats the step, not the notice.
    await emit(tester, const SetupReadyForPlacement(), ArTracking.initializing);
    await tester.pump(const Duration(milliseconds: 100));
    expect(read().readyNotice, isFalse);
    await emit(tester, const SetupReadyForPlacement());
    expect(read().readyNotice, isFalse);
    container.dispose();
  });

  testWidgets('arSessionSetup_arSessionFailure_dropsTheHint', (tester) async {
    await open(tester);
    await emit(tester, _position, ArTracking.excessiveMotion);
    session.emit(const ArSessionFailed(ArSessionError.runtimeFailed));
    await tester.pump();
    expect(read().hint, isNull);
    await container.read(arScreenProvider.notifier).retry();
    await tester.pump();
    expect(read().session, const ArSessionStarting());
    expect(session.commands, ['retry']);
    container.dispose();
  });

  testWidgets(
    'arSessionSetup_backgroundingAndReturningToTheArSession_keepsTheStep',
    (tester) async {
      await open(tester);
      await emit(tester, const SetupScanning(progressPercent: 60));
      await emit(
        tester,
        const SetupScanning(progressPercent: 60),
        ArTracking.initializing,
      );
      expect(read().setup, const SetupScanning(progressPercent: 60));
      expect(read().hint, ArTracking.initializing);
      await tester.pump(_second);
      await emit(tester, const SetupScanning(progressPercent: 60));
      expect(read().hint, isNull);
      expect(bridge.sessions, hasLength(1));
      expect(session.isClosed, isFalse);
      container.dispose();
    },
  );
}
