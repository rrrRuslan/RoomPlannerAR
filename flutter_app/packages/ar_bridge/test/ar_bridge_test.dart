import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const methods = MethodChannel(ArBridgeChannels.methods);
  const events = EventChannel(ArBridgeChannels.sessionEvents);
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  late ArBridge bridge;

  void answer(Object? Function(MethodCall call) handler) {
    messenger.setMockMethodCallHandler(methods, (call) async => handler(call));
  }

  void emit(List<Object?> payloads) {
    messenger.setMockStreamHandler(
      events,
      MockStreamHandler.inline(
        onListen: (arguments, sink) {
          payloads.forEach(sink.success);
          sink.endOfStream();
        },
      ),
    );
  }

  setUp(() => bridge = ArBridge());

  tearDown(() {
    messenger.setMockMethodCallHandler(methods, null);
    messenger.setMockStreamHandler(events, null);
  });

  test('skeleton_arBridge_channelNamesUsePluginNamespace', () {
    expect(ArBridgeChannels.methods, 'com.roomplannerar.ar_bridge/methods');
    expect(
      ArBridgeChannels.sessionEvents,
      'com.roomplannerar.ar_bridge/session_events',
    );
    expect(ArView.viewType, 'com.roomplannerar.ar_bridge/ar_view');
  });

  test('skeleton_arBridge_isScanningSupportedReturnsPlatformValue', () async {
    final calls = <String>[];
    answer((call) {
      calls.add(call.method);
      return true;
    });

    expect(await bridge.isScanningSupported(), isTrue);
    expect(calls, ['isScanningSupported']);
  });

  test('skeleton_arBridge_isArSupportedReturnsPlatformValue', () async {
    final calls = <String>[];
    answer((call) {
      calls.add(call.method);
      return false;
    });

    expect(await bridge.isArSupported(), isFalse);
    expect(calls, ['isArSupported']);
  });

  test('skeleton_arBridge_nullResultMeansUnsupported', () async {
    answer((_) => null);

    expect(await bridge.isArSupported(), isFalse);
    expect(await bridge.isScanningSupported(), isFalse);
  });

  test('skeleton_arBridge_platformErrorIsPassedToCaller', () async {
    answer((_) => throw PlatformException(code: 'UNAVAILABLE'));

    await expectLater(
      bridge.isArSupported(),
      throwsA(isA<PlatformException>()),
    );
  });

  test('skeleton_arBridge_sessionStatesAreParsed', () async {
    emit([
      for (final state in ArSessionState.values) {'state': state.wireName},
    ]);

    expect(await bridge.sessionStates.toList(), ArSessionState.values);
  });

  test('skeleton_arBridge_unknownSessionEventsAreSkipped', () async {
    emit([
      {'state': 'tracking'},
      {'state': 'futureState'},
      'not a map',
      null,
      {'other': 'stopped'},
      {'state': 'stopped'},
    ]);

    expect(await bridge.sessionStates.toList(), [
      ArSessionState.tracking,
      ArSessionState.stopped,
    ]);
  });
}
