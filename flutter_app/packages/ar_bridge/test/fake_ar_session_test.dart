import 'dart:typed_data';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('arSessionSetup_readyForPlacementState_fakeWalksToTheEditor', () async {
    final session = FakeArSession(snapshot: Uint8List(1));
    final steps = <SceneSetup>[];
    session.states.listen((state) {
      if (state is ArSessionRunning) steps.add(state.setup);
    });

    await session.scan();
    expect(session.state, const ArSessionStarting(), reason: 'not running yet');

    session.emitSetup(const SetupStartPosition(actionsEnabled: true));
    await session.scan();
    session.emitSetup(const SetupScanning(progressPercent: 60));
    await session.restart();
    expect(await session.startViewSnapshot(), isNull);
    await session.skip();
    session.emitSetup(const SetupCompleted());
    await session.confirm();
    await pumpEventQueue();

    expect(steps, const [
      SetupStartPosition(actionsEnabled: true),
      SetupInstruction(),
      SetupScanning(progressPercent: 60),
      SetupStartPosition(actionsEnabled: true),
      SetupScanning(progressPercent: 0),
      SetupCompleted(),
      SetupReadyForPlacement(),
    ]);
  });

  test(
    'arSessionSetup_limitedTrackingInTheEditor_fakeHasNoRestartInTheEditor',
    () async {
      for (final step in const [SetupCompleted(), SetupReadyForPlacement()]) {
        final session = FakeArSession(snapshot: Uint8List(1))..emitSetup(step);

        await session.restart();

        expect(
          session.state,
          ArSessionRunning(tracking: ArTracking.normal, setup: step),
        );
        expect(await session.startViewSnapshot(), isNotNull);
      }
    },
  );

  test('arSessionSetup_arSessionFailure_fakeRetriesAndCloses', () async {
    final session = FakeArSession()
      ..emit(const ArSessionFailed(ArSessionError.cameraUnavailable));

    await session.retry();
    expect(session.state, const ArSessionStarting());

    await session.close();
    session.emit(const ArSessionFailed(ArSessionError.unknown));
    expect(session.isClosed, isTrue);
    expect(session.state, const ArSessionStarting());
    expect(session.commands, ['retry', 'close']);
  });
}
