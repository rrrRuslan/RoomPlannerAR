import 'dart:convert';
import 'dart:io';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

RoomScanRunning automatic({bool hasWall = false, RoomScanHint? hint}) =>
    RoomScanRunning(
      capture: AutomaticCapture(hasWall: hasWall),
      hint: hint,
    );

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const methods = MethodChannel(ArBridgeChannels.methods);
  const events = EventChannel(ArBridgeChannels.scanEvents);
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  // The native side is checked against the same examples.
  final examples = jsonDecode(
    File('test/fixtures/room_scan_states.json').readAsStringSync(),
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
        final arguments = call.arguments;
        calls.add(
          arguments == null ? call.method : '${call.method}($arguments)',
        );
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

  Future<RoomScan> open() async {
    final scan = ArBridge().openRoomScan();
    addTearDown(scan.close);
    await pumpEventQueue();
    return scan;
  }

  Future<void> send(Object? wire) async {
    sink!.success(wire);
    await pumpEventQueue();
  }

  test('roomScan_scanSessionStartStates_everyNativeStateIsParsed', () {
    expect(
      examples.map(
        (name, wire) => MapEntry(name, RoomScanState.fromWire(wire)),
      ),
      {
        'starting': const RoomScanStarting(),
        'ready': const RoomScanReady(),
        'nothingFound': automatic(),
        'firstWall': automatic(hasWall: true),
        for (final hint in [
          RoomScanHint.lowLight,
          RoomScanHint.fastMotion,
          RoomScanHint.lowTexture,
        ])
          hint.name: automatic(hint: hint),
        for (final hint in [
          RoomScanHint.tooClose,
          RoomScanHint.tooFar,
          RoomScanHint.recoveringTracking,
        ])
          hint.name: automatic(hasWall: true, hint: hint),
        'processing': const RoomScanProcessing(),
        'processingFailed': const RoomScanProcessingFailed(),
        'interrupted': const RoomScanInterrupted(),
        'trackingLost': const RoomScanInterrupted(trackingLost: true),
        for (final error in [
          RoomScanStartError.cameraUnavailable,
          RoomScanStartError.cameraPermissionDenied,
          RoomScanStartError.notSupported,
        ])
          error.name: RoomScanStartFailed(error),
      },
    );
  });

  test('roomScan_scanSessionStartStates_unknownMessages', () {
    for (final wire in [
      null,
      'not a map',
      {'scan': 'futureState'},
      {'scan': 'running', 'capture': 'futureMethod'},
    ]) {
      expect(RoomScanState.fromWire(wire), isNull);
    }
    expect(
      RoomScanState.fromWire({
        ...examples['firstWall']! as Map,
        'hint': 'futureHint',
      }),
      automatic(hasWall: true),
    );
    expect(
      RoomScanState.fromWire({'scan': 'startFailed', 'error': 'futureError'}),
      const RoomScanStartFailed(RoomScanStartError.unknown),
    );
  });

  test(
    'roomScan_automaticRoomCaptureOnIPhoneWithLidar_finishScanning',
    () async {
      final scan = await open();
      final states = <RoomScanState>[];
      scan.states.listen(states.add);
      expect(scan.state, const RoomScanStarting());
      // Listening first, so that no state of the new scan is lost.
      expect(calls, ['listen', 'openScan({withTips: true, units: metric})']);

      await scan.start();
      expect(calls, hasLength(2), reason: 'no camera image yet');
      await send(examples['ready']);
      await scan.start();
      await send(examples['nothingFound']);
      await send(examples['firstWall']);
      await send(examples['firstWall']);
      await scan.finish();
      await send(examples['processing']);
      await send({'scan': 'completed', 'model': sampleRoomModel.encode()});

      expect(calls.skip(2), ['startScan', 'finishScan']);
      expect(states, [
        const RoomScanReady(),
        automatic(),
        automatic(hasWall: true),
        const RoomScanProcessing(),
        isA<RoomScanCompleted>(),
      ]);
      final RoomScanCompleted(:model) = scan.state as RoomScanCompleted;
      expect(model.encode(), sampleRoomModel.encode());
    },
  );

  test('roomScan_automaticRoomCaptureOnIPhoneWithLidar_finishAppearsAfterFirstWall', () {
    expect(automatic().capture.canFinish, isFalse);
    expect(automatic(hasWall: true).capture.canFinish, isTrue);
  });

  test('roomScan_scanResultPreview_modelOutsideOfTheSchemaIsAnError', () async {
    final scan = await open();
    await send({
      'scan': 'completed',
      'model': File(
        '../../../contracts/examples/room-model/invalid/no-walls.json',
      ).readAsBytesSync(),
    });
    expect(scan.state, const RoomScanProcessingFailed());
  });

  test('roomScan_restartScan_tipsOnlyBeforeTheFirstStart', () async {
    final scan = await open();
    calls.clear();

    // Retry of a camera that did not start: the tips have not been read.
    await send(examples['cameraUnavailable']);
    final retry = scan.restart();
    expect(scan.state, const RoomScanStarting());
    await retry;
    await send(examples['ready']);
    await scan.restart();
    expect(calls, [
      'openScan({withTips: true, units: metric})',
    ], reason: 'nothing to restart');

    await scan.start();
    calls.clear();
    for (final wire in [
      examples['interrupted'],
      examples['processingFailed'],
      {'scan': 'completed', 'model': sampleRoomModel.encode()},
      examples['cameraUnavailable'],
    ]) {
      await send(wire);
      await scan.restart();
      expect(scan.state, const RoomScanStarting());
    }
    expect(calls, List.filled(4, 'openScan({withTips: false, units: metric})'));
  });

  test('roomScan_cancelScanning_cancelOnIos', () async {
    final scan = await open();
    await send(examples['firstWall']);
    calls.clear();

    await scan.close();
    await scan.close();
    await scan.finish();
    await scan.restart();

    expect(calls, unorderedEquals(['cancel', 'closeScan']));
  });

  test('roomScan_cancelScanning_nextScanIsNotClosedByThePreviousOne', () async {
    final first = await open();
    calls.clear();

    final second = await open();
    await first.close();

    expect(calls, [
      'cancel',
      'closeScan',
      'listen',
      'openScan({withTips: true, units: metric})',
    ]);
    await send(examples['ready']);
    expect(second.state, const RoomScanReady());
  });

  test('roomScan_startANewScan_platformThatCannotScan', () async {
    for (final error in [
      MissingPluginException(),
      PlatformException(code: 'notSupported'),
    ]) {
      native = (_) => throw error;
      final scan = await open();
      expect(
        scan.state,
        const RoomScanStartFailed(RoomScanStartError.notSupported),
      );
    }
  });

  test('roomScan_startANewScan_fakeMovesLikeTheNativeSide', () async {
    final scan = FakeRoomScan();
    await scan.start();
    expect(scan.state, const RoomScanStarting());

    scan.emit(const RoomScanReady());
    await scan.start();
    await scan.finish();
    expect(scan.state, automatic());

    scan.emitAutomatic(hasWall: true, hint: RoomScanHint.tooClose);
    await scan.restart();
    expect(scan.state, automatic(hasWall: true, hint: RoomScanHint.tooClose));
    await scan.finish();
    expect(scan.state, const RoomScanProcessing());

    scan.emit(RoomScanCompleted(sampleRoomModel));
    await scan.restart();
    expect(scan.state, const RoomScanStarting());
    await scan.close();
    scan.emit(const RoomScanReady());
    expect(scan.state, const RoomScanStarting());
    expect(scan.isClosed, isTrue);
  });
}
