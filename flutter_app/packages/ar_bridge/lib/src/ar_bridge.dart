import 'package:flutter/services.dart';

import 'ar_bridge_channels.dart';
import 'ar_services_install_result.dart';
import 'ar_session_state.dart';
import 'device_capability_profile.dart';

/// Dart entry point of the native AR plugin.
///
/// AR is not implemented in Dart (docs/PROJECT.md, section 11.1): this class
/// only asks the platform what the device supports and listens to session
/// events.
class ArBridge {
  ArBridge({MethodChannel? methodChannel, EventChannel? eventChannel})
    : _methods = methodChannel ?? const MethodChannel(ArBridgeChannels.methods),
      _events =
          eventChannel ?? const EventChannel(ArBridgeChannels.sessionEvents);

  final MethodChannel _methods;
  final EventChannel _events;

  /// Reads what the device can do in AR. Every call checks the device again:
  /// call it at launch, before every entry into AR and on "Retry".
  ///
  /// May take a while on Android (ARCore can query its service), so show a
  /// loading state. Throws [CapabilityProfileException] when the profile
  /// cannot be read; that is not the same as [ArSupport.unsupported].
  Future<DeviceCapabilityProfile> readCapabilityProfile() async {
    try {
      return DeviceCapabilityProfile.fromWire(
        await _methods.invokeMethod<Object?>(
          ArBridgeMethods.getCapabilityProfile,
        ),
      );
    } on Exception catch (error, stackTrace) {
      Error.throwWithStackTrace(CapabilityProfileException(error), stackTrace);
    }
  }

  /// Installs or updates the AR services through the official ARCore flow on
  /// Google Play. Call it when the profile has [ArServicesState.notInstalled] or
  /// [ArServicesState.outdated], also on "Retry". iOS never reports them.
  ///
  /// Completes when the user is back in the app, so show a loading state.
  /// Never throws: a broken answer is [ArServicesInstallResult.failed].
  Future<ArServicesInstallResult> installArServices() async {
    try {
      final result = await _methods.invokeMethod<Object?>(
        ArBridgeMethods.installArServices,
      );
      return ArServicesInstallResult.values.firstWhere(
        (value) => value.name == result,
        orElse: () => ArServicesInstallResult.failed,
      );
    } on Exception {
      return ArServicesInstallResult.failed;
    }
  }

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

  static ArSessionState? _parseState(Object? event) =>
      event is Map ? ArSessionState.fromWire(event['state']) : null;
}
