import XCTest

@testable import ar_bridge

/// The expected values are shared with the Dart and Kotlin tests:
/// `test/fixtures/capability_profiles.json`.
final class DeviceCapabilityProfileTests: XCTestCase {
  func test_deviceSupport_onDeviceArSupportDetection_supportedIphoneIsDetectedOffline() throws {
    try assertWire(DeviceCapabilityProfile(worldTracking: true, lidar: true), equals: "lidar")
    try assertWire(DeviceCapabilityProfile(worldTracking: true, lidar: false), equals: "noLidar")
  }

  func test_deviceSupport_unsupportedDeviceState_iphoneWithoutArTrackingSupport() throws {
    for lidar in [true, false] {
      try assertWire(
        DeviceCapabilityProfile(worldTracking: false, lidar: lidar), equals: "noWorldTracking")
    }
  }

  private func assertWire(
    _ profile: DeviceCapabilityProfile, equals example: String, line: UInt = #line
  ) throws {
    let fixtures = URL(fileURLWithPath: #filePath).resolvingSymlinksInPath()
      .appendingPathComponent("../../../../../test/fixtures/capability_profiles.json").standardized
    let json = try JSONSerialization.jsonObject(with: Data(contentsOf: fixtures)) as? [String: Any]
    let ios = try XCTUnwrap(json?["ios"] as? [String: Any])
    let expected = try XCTUnwrap(ios[example] as? NSDictionary)
    XCTAssertEqual(profile.wire as NSDictionary, expected, example, line: line)
  }
}
