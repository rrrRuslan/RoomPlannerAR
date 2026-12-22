import 'package:flutter/foundation.dart';

/// Whether the device can run AR.
enum ArSupport {
  supported,

  /// Known on the device, also offline: show "device not supported" and never
  /// offer to install the AR services.
  unsupported,

  /// Android only: cannot be told without a network. Show the offline state
  /// with "Retry", not "device not supported".
  undeterminedOffline,

  /// Android only: the check ended without a result. Check again on the next
  /// AR entry, then show the error state with "Retry".
  undeterminedError,
}

/// State of the AR services (Google Play Services for AR).
enum ArServicesState {
  ready,
  notInstalled,
  outdated,

  /// iOS: ARKit needs no extra services.
  notRequired,

  /// AR support is not confirmed, so the services do not matter.
  unknown,
}

/// Environment depth data: LiDAR on iPhone, ARCore Depth API on Android.
enum DepthSupport {
  supported,
  unsupported,

  /// Android only: ARCore tells it only with the AR services installed and the
  /// camera permission granted. Read the profile again after either changes.
  unknown,
}

enum ScanMethod {
  /// Android: the user aims at the room corners.
  guidedCorners,

  /// iPhone with LiDAR: RoomPlan.
  automaticLidar,
}

/// What this device can do in AR (`device-support`), read by the native side
/// as one value. The modes follow the native rules; do not derive them again
/// from the platform or [depth].
///
/// Do not keep a profile between AR entries: read a new one before each.
@immutable
class DeviceCapabilityProfile {
  const DeviceCapabilityProfile({
    required this.arSupport,
    required this.arServices,
    required this.depth,
    required this.designs,
    required this.scanMethods,
    required this.occlusion,
  });

  /// Parses the native value. Throws [FormatException] on anything unexpected,
  /// so a broken answer never turns into available modes.
  factory DeviceCapabilityProfile.fromWire(Object? wire) {
    if (wire case {
      'arSupport': final String arSupport,
      'arServices': final String arServices,
      'depth': final String depth,
      'designs': final bool designs,
      'scanMethods': final List<Object?> scanMethods,
      'occlusion': final bool occlusion,
    }) {
      return DeviceCapabilityProfile(
        arSupport: _byName(ArSupport.values, arSupport),
        arServices: _byName(ArServicesState.values, arServices),
        depth: _byName(DepthSupport.values, depth),
        designs: designs,
        scanMethods: Set.unmodifiable(
          scanMethods.map((method) => _byName(ScanMethod.values, method)),
        ),
        occlusion: occlusion,
      );
    }
    throw FormatException('Unexpected capability profile', wire);
  }

  final ArSupport arSupport;
  final ArServicesState arServices;
  final DepthSupport depth;

  /// Placing models. Stays true while the Android AR services are missing:
  /// starting a design then leads to their installation.
  final bool designs;

  /// Empty when the scan mode must be hidden (iPhone without LiDAR).
  final Set<ScanMethod> scanMethods;

  /// Occlusion of models by real objects.
  final bool occlusion;

  bool get scans => scanMethods.isNotEmpty;

  /// An AR session can be opened right now, without installing or updating the
  /// AR services.
  bool get canStartSession =>
      arSupport == ArSupport.supported &&
      (arServices == ArServicesState.ready ||
          arServices == ArServicesState.notRequired);

  static T _byName<T extends Enum>(List<T> values, Object? name) =>
      values.firstWhere(
        (value) => value.name == name,
        orElse: () => throw FormatException('Unknown $T', name),
      );

  @override
  bool operator ==(Object other) =>
      other is DeviceCapabilityProfile &&
      other.arSupport == arSupport &&
      other.arServices == arServices &&
      other.depth == depth &&
      other.designs == designs &&
      setEquals(other.scanMethods, scanMethods) &&
      other.occlusion == occlusion;

  @override
  int get hashCode => Object.hash(
    arSupport,
    arServices,
    depth,
    designs,
    Object.hashAllUnordered(scanMethods),
    occlusion,
  );

  @override
  String toString() =>
      'DeviceCapabilityProfile($arSupport, $arServices, $depth, '
      'designs: $designs, scanMethods: $scanMethods, occlusion: $occlusion)';
}

/// The native side did not return a usable profile. No mode may be shown as
/// available; read the profile again, then show the error state with "Retry".
class CapabilityProfileException implements Exception {
  const CapabilityProfileException(this.cause);

  final Object cause;

  @override
  String toString() => 'CapabilityProfileException: $cause';
}
