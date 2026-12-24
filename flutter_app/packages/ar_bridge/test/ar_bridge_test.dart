import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('skeleton_arBridge_channelNamesUsePluginNamespace', () {
    expect(ArBridgeChannels.methods, 'com.roomplannerar.ar_bridge/methods');
    expect(
      ArBridgeChannels.sessionEvents,
      'com.roomplannerar.ar_bridge/session_events',
    );
    expect(ArView.viewType, 'com.roomplannerar.ar_bridge/ar_view');
  });
}
