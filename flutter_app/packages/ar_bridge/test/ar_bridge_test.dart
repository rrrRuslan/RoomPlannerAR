import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const events = EventChannel(ArBridgeChannels.sessionEvents);
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  late ArBridge bridge;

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
