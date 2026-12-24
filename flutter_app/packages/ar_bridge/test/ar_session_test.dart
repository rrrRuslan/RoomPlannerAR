import 'dart:convert';
import 'dart:io';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

ArSessionRunning running(
  SceneSetup setup, [
  ArTracking tracking = ArTracking.normal,
]) => ArSessionRunning(tracking: tracking, setup: setup);

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const methods = MethodChannel(ArBridgeChannels.methods);
  const events = EventChannel(ArBridgeChannels.sessionEvents);
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  // The native side is checked against the same examples.
  final examples = jsonDecode(
    File('test/fixtures/ar_session_states.json').readAsStringSync(),
  ) as Map<String, Object?>;

  /// Everything that reaches the native side, in order.
  final calls = <String>[];
  late Object? Function(String method) native;
  MockStreamHandlerEventSink? sink;

  setUp(() {
    calls.clear();
    native = (_) => null;
    messenger
      ..setMockMethodCallHandler(methods, (call) async {
        calls.add(call.method);
        return native(call.method);
      })
      ..setMockStreamHandler(
        events,
        MockStreamHandler.inline(
          onListen: (_, eventSink) {
            calls.add('listen');
            sink = eventSink;
          },
          onCancel: (_) => calls.add('cancel'),
        ),
      );
  });

  tearDown(() {
    messenger
      ..setMockMethodCallHandler(methods, null)
      ..setMockStreamHandler(events, null);
  });

  Future<ArSession> open() async {
    final session = ArBridge().openSession();
    addTearDown(session.close);
    await pumpEventQueue();
    return session;
  }

  test('arSessionSetup_arSessionStartStates_everyNativeStateIsParsed', () {
    expect(
      examples.map(
        (name, wire) => MapEntry(name, ArSessionState.fromWire(wire)),
      ),
      {
        'starting': const ArSessionStarting(),
        'waitingForTracking': running(
          const SetupStartPosition(actionsEnabled: false),
          ArTracking.initializing,
        ),
        'startPosition': running(
          const SetupStartPosition(actionsEnabled: true),
        ),
        'instructionMovingTooFast': running(
          const SetupInstruction(),
          ArTracking.excessiveMotion,
        ),
        'scanning': running(const SetupScanning(progressPercent: 25)),
        'scanningInTheDark': running(
          const SetupScanning(progressPercent: 40),
          ArTracking.insufficientLight,
        ),
        'offTheGrid': running(
          const SetupScanning(
            progressPercent: 40,
            gridHint: GridHint.lookAtScannedArea,
          ),
        ),
        'restartOffered': running(
          const SetupScanning(
            progressPercent: 40,
            gridHint: GridHint.offerRestart,
          ),
        ),
        'completedAtAWhiteWall': running(
          const SetupCompleted(),
          ArTracking.insufficientFeatures,
        ),
        'readyForPlacement': running(const SetupReadyForPlacement()),
        for (final error in ArSessionError.values)
          error.name: ArSessionFailed(error),
      },
    );
  });

  test('arSessionSetup_arSessionStartStates_sessionStarts', () async {
    final session = await open();
    final states = <ArSessionState>[];
    session.states.listen(states.add);

    expect(session.state, const ArSessionStarting());
    // Listening first, so that no state of the new session is lost.
    expect(calls, ['listen', 'openSession']);

    for (final wire in [
      examples['starting'],
      examples['startPosition'],
      examples['startPosition'],
      {'session': 'futureState'},
      {
        ...examples['startPosition']! as Map,
        'setup': {'step': 'futureStep'},
      },
      'not a map',
      null,
      examples['scanning'],
    ]) {
      sink!.success(wire);
    }
    await pumpEventQueue();

    expect(states, [
      running(const SetupStartPosition(actionsEnabled: true)),
      running(const SetupScanning(progressPercent: 25)),
    ]);
    expect(session.state, states.last);
  });

  test('arSessionSetup_trackingGuidanceHints_unknownReasonKeepsTheStep', () {
    final wire = examples['scanning']! as Map<String, Object?>;
    final expected = running(
      const SetupScanning(progressPercent: 25),
      ArTracking.initializing,
    );

    expect(
      ArSessionState.fromWire({...wire, 'tracking': 'futureReason'}),
      expected,
    );
    expect(ArSessionState.fromWire({...wire}..remove('tracking')), expected);
  });

  test('arSessionSetup_arSessionStartStates_equalStatesWithoutConst', () {
    // ignore_for_file: prefer_const_constructors
    final pairs = <(Object, Object)>[
      (ArSessionStarting(), ArSessionStarting()),
      (SetupInstruction(), SetupInstruction()),
      (SetupCompleted(), SetupCompleted()),
      (SetupReadyForPlacement(), SetupReadyForPlacement()),
    ];
    for (final (first, second) in pairs) {
      expect(identical(first, second), isFalse);
      expect(first, second);
      expect(first.hashCode, second.hashCode);
    }
    expect(pairs.map((pair) => pair.$1).toSet(), hasLength(pairs.length));
  });

  test('arSessionSetup_startPositionStep_commandsReachTheNativeSide', () async {
    final session = await open();
    calls.clear();

    await session.scan();
    await session.skip();
    await session.confirm();
    await session.restart();

    expect(calls, ['scan', 'skip', 'confirm', 'restart']);
  });

  test(
    'arSessionSetup_arSessionStartStates_platformWithoutASessionFails',
    () async {
      native = (_) => throw MissingPluginException();
      final session = await open();
      expect(session.state, const ArSessionFailed(ArSessionError.unknown));

      // A command never throws into the screen.
      await session.scan();
      expect(await session.startViewSnapshot(), isNull);
    },
  );

  test('arSessionSetup_arSessionFailure_channelErrorIsAFailure', () async {
    final session = await open();

    sink!.error(code: 'broken');
    await pumpEventQueue();

    expect(session.state, const ArSessionFailed(ArSessionError.unknown));
  });

  test('arSessionSetup_arSessionFailure_noRetryAfterClose', () async {
    final session = await open();
    sink!.success(examples['runtimeFailed']);
    await pumpEventQueue();
    await session.close();
    calls.clear();

    await session.retry();

    expect(session.state, const ArSessionFailed(ArSessionError.runtimeFailed));
    expect(calls, isEmpty);
  });

  test('arSessionSetup_arSessionFailure_retryAfterFailure', () async {
    final session = await open();
    await session.retry();
    expect(calls, ['listen', 'openSession'], reason: 'nothing to retry');

    sink!.success(examples['runtimeFailed']);
    await pumpEventQueue();
    expect(session.state, const ArSessionFailed(ArSessionError.runtimeFailed));

    final retry = session.retry();
    expect(session.state, const ArSessionStarting());
    await retry;
    expect(calls, ['listen', 'openSession', 'openSession']);
  });

  test(
    'arSessionSetup_startViewSnapshotStaysPrivate_snapshotDeletedOnExit',
    () async {
      native = (method) =>
          method == 'startViewSnapshot' ? Uint8List.fromList([1, 2]) : null;
      final session = await open();
      expect(await session.startViewSnapshot(), [1, 2]);

      calls.clear();
      await session.close();
      await session.close();
      expect(calls, unorderedEquals(['cancel', 'closeSession']));

      // Dart keeps no copy and asks nobody after the exit.
      expect(await session.startViewSnapshot(), isNull);
      expect(calls, hasLength(2));
    },
  );

  test('arSessionSetup_exitBeforeTheSessionIsReady_nextSessionIsNotClosedByThePreviousOne', () async {
    final first = await open();
    var firstEnded = false;
    first.states.listen(null, onDone: () => firstEnded = true);
    calls.clear();

    final second = ArBridge().openSession();
    addTearDown(second.close);
    await pumpEventQueue();
    await first.close();

    expect(firstEnded, isTrue);
    expect(calls, ['cancel', 'closeSession', 'listen', 'openSession']);
    sink!.success(examples['startPosition']);
    await pumpEventQueue();
    expect(second.state, isA<ArSessionRunning>());
  });
}
