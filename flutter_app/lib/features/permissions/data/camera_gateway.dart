import 'package:flutter/services.dart';
import 'package:room_planner_ar/features/permissions/domain/camera_status.dart';

/// The native side of the camera permission (`MainActivity.kt`,
/// `AppDelegate.swift`).
abstract interface class CameraGateway {
  Future<CameraFacts> facts();

  /// Shows the system request and completes with what is true after it.
  Future<CameraFacts> request();

  /// The page of the app in the system Settings; `false` when it did not open.
  Future<bool> openSettings();
}

class PlatformCameraGateway implements CameraGateway {
  const PlatformCameraGateway();

  static const channel = MethodChannel('com.roomplannerar.flutter/permissions');

  @override
  Future<CameraFacts> facts() => _read('cameraFacts');

  @override
  Future<CameraFacts> request() => _read('requestCamera');

  @override
  Future<bool> openSettings() async {
    try {
      return await channel.invokeMethod<bool>('openSettings') ?? false;
    } on Exception {
      return false;
    }
  }

  Future<CameraFacts> _read(String method) async {
    final map = await channel.invokeMapMethod<String, Object?>(method);
    if (map == null) throw const FormatException('No camera facts');
    return CameraFacts(
      granted: map['granted'] == true,
      denied: map['denied'] == true,
      rationale: map['rationale'] == true,
      restricted: map['restricted'] == true,
    );
  }
}
