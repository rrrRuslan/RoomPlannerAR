import ARKit

/// What this iPhone can do in AR (`device-support`, "On-device AR support
/// detection"). ARKit answers on the device, so the profile never needs a
/// network, a permission or extra services.
struct DeviceCapabilityProfile: Equatable {
  let worldTracking: Bool
  let lidar: Bool

  /// Read again on every request; nothing is cached.
  static func current() -> DeviceCapabilityProfile {
    DeviceCapabilityProfile(
      worldTracking: ARWorldTrackingConfiguration.isSupported,
      // Only LiDAR devices support scene reconstruction (same check as in the reference app).
      lidar: ARWorldTrackingConfiguration.supportsSceneReconstruction(.mesh))
  }

  /// Automatic room scanning and occlusion need LiDAR. Without it there is no
  /// occlusion at all: people occlusion is deliberately not reported.
  private var depthAvailable: Bool { worldTracking && lidar }

  /// Parsed by `lib/src/device_capability_profile.dart`; shared examples:
  /// `test/fixtures/capability_profiles.json`.
  var wire: [String: Any] {
    [
      "arSupport": worldTracking ? "supported" : "unsupported",
      "arServices": "notRequired",
      "depth": depthAvailable ? "supported" : "unsupported",
      "designs": worldTracking,
      "scanMethods": depthAvailable ? ["automaticLidar"] : [String](),
      "occlusion": depthAvailable,
    ]
  }
}
