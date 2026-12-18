import 'package:flutter/services.dart';

import 'ar_bridge_channels.dart';
import 'ar_session_state.dart';

/// Dart entry point of the native AR plugin.
///
/// AR is not implemented in Dart (docs/PROJECT.md, section 11.1): this class
/// only asks the platform what the device supports and listens to session
/// events. Errors from the platform ([PlatformException]) are passed to the
/// caller, so it can tell "not supported" from "check failed" and offer a
/// retry.
class ArBridge {
  ArBridge({MethodChannel? methodChannel, EventChannel? eventChannel})
    : _methods = methodChannel ?? const MethodChannel(ArBridgeChannels.methods),
      _events =
          eventChannel ?? const EventChannel(ArBridgeChannels.sessionEvents);

  final MethodChannel _methods;
  final EventChannel _events;

  /// Whether the device supports AR tracking (ARKit world tracking on iOS,
  /// ARCore on Android). A missing result is treated as `false`.
  Future<bool> isArSupported() => _invokeBool(ArBridgeMethods.isArSupported);

  /// Whether room scanning is available on the device. On iPhone this means
  /// LiDAR scene reconstruction; without it the scan mode is hidden and only
  /// designs are available. A missing result is treated as `false`.
  Future<bool> isScanningSupported() =>
      _invokeBool(ArBridgeMethods.isScanningSupported);

  /// AR session states reported by the native side.
  ///
  /// Each event is a map with a `state` key holding an
  /// [ArSessionState.wireName]. Events with an unknown state or shape are
  /// skipped.
  Stream<ArSessionState> get sessionStates => _events
      .receiveBroadcastStream()
      .map(_parseState)
      .where((state) => state != null)
      .cast<ArSessionState>();

  Future<bool> _invokeBool(String method) async =>
      await _methods.invokeMethod<bool>(method) ?? false;

  static ArSessionState? _parseState(Object? event) =>
      event is Map ? ArSessionState.fromWire(event['state']) : null;
}
