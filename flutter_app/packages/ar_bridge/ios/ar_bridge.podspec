# CocoaPods fallback; the host app uses Swift Package Manager (ar_bridge/Package.swift).
Pod::Spec.new do |s|
  s.name             = 'ar_bridge'
  s.version          = '0.1.0'
  s.summary          = 'RoomPlannerAR native AR bridge (ARKit/RoomPlan on iOS).'
  s.description      = 'RoomPlannerAR native AR bridge (ARKit/RoomPlan on iOS).'
  s.homepage         = 'https://github.com/rrrRuslan/RoomPlannerAR'
  s.license          = { :type => 'Proprietary', :text => 'Internal RoomPlannerAR package.' }
  s.author           = 'RoomPlannerAR'
  s.source           = { :path => '.' }
  s.source_files     = 'ar_bridge/Sources/ar_bridge/**/*.swift'
  s.resource_bundles = { 'ar_bridge_privacy' => ['ar_bridge/Sources/ar_bridge/PrivacyInfo.xcprivacy'] }
  s.dependency 'Flutter'
  s.frameworks       = 'ARKit', 'AVFoundation', 'RealityKit', 'RoomPlan'
  # ADR-009: iOS 17+.
  s.platform = :ios, '17.0'

  s.pod_target_xcconfig = { 'DEFINES_MODULE' => 'YES', 'EXCLUDED_ARCHS[sdk=iphonesimulator*]' => 'i386' }
  s.swift_version = '5.0'
end
