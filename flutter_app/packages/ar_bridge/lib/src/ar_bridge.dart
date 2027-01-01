import 'package:flutter/services.dart';

import 'ar_bridge_channels.dart';
import 'ar_services_install_result.dart';
import 'ar_session.dart';
import 'ar_session_state.dart';
import 'device_capability_profile.dart';
import 'guided_capture.dart';
import 'model_file_check.dart';
import 'room_scan.dart';
import 'room_scan_state.dart';

/// Dart entry point of the native AR plugin.
///
/// AR is not implemented in Dart (docs/PROJECT.md, section 11.1): this class
/// only asks the platform what the device supports and opens the session.
class ArBridge {
  ArBridge({
    MethodChannel? methodChannel,
    EventChannel? eventChannel,
    EventChannel? scanEventChannel,
  }) : _methods =
           methodChannel ?? const MethodChannel(ArBridgeChannels.methods),
       _events =
           eventChannel ?? const EventChannel(ArBridgeChannels.sessionEvents),
       _scanEvents =
           scanEventChannel ?? const EventChannel(ArBridgeChannels.scanEvents);

  final MethodChannel _methods;
  final EventChannel _events;
  final EventChannel _scanEvents;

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

  /// Whether a downloaded catalog model opens as a 3D model: GLB on Android,
  /// USDZ on iOS. Call it after the SHA-256 check, before the file is kept as
  /// ready. No AR and no camera are needed.
  ///
  /// iOS opens only files whose name ends in `.usdz`: keep the extension on a
  /// temporary file too. Do not change the file until the call completes; files
  /// are checked one after another. A result nobody needs any more can be
  /// ignored. Never throws: a broken answer is [ModelFileCheck.notChecked].
  Future<ModelFileCheck> checkModelFile(String path) async {
    try {
      final result = await _methods.invokeMethod<Object?>(
        ArBridgeMethods.checkModelFile,
        path,
      );
      return ModelFileCheck.values.firstWhere(
        (value) => value.name == result,
        orElse: () => ModelFileCheck.notChecked,
      );
    } on Exception {
      return ModelFileCheck.notChecked;
    }
  }

  /// Opens the AR session of a new design; the camera starts at once. Check the
  /// profile and the camera permission first: the plugin never asks for it. A
  /// session that cannot start is [ArSessionFailed], not an exception.
  ArSession openSession() => ChannelArSession(_methods, _events);

  /// Opens the scan of a room; the camera starts at once and shows the room
  /// under the tips. Check `scanMethods` of the profile and the camera
  /// permission first: the plugin never asks for it. A scan that cannot start is
  /// [RoomScanStartFailed], not an exception. Close the `ArSession` first: the
  /// camera is only one.
  ///
  /// [units] are for the guided scan (Android): what its sizes are rounded to
  /// and how the lengths over the camera look. They stay until `close`.
  RoomScan openRoomScan({ScanUnits units = ScanUnits.metric}) =>
      ChannelRoomScan(_methods, _scanEvents, units);
}
