import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';

DeviceCapabilityProfile arProfile({
  ArSupport support = ArSupport.supported,
  ArServicesState services = ArServicesState.ready,
  DepthSupport depth = DepthSupport.supported,
  bool scans = true,
}) => DeviceCapabilityProfile(
  arSupport: support,
  arServices: services,
  depth: depth,
  designs: true,
  scanMethods: {if (scans) ScanMethod.guidedCorners},
  occlusion: false,
);

/// A device: every read takes the next of [profiles], the last one stays;
/// null is a profile that cannot be read.
class FakeArBridge extends ArBridge {
  FakeArBridge([List<DeviceCapabilityProfile?>? profiles])
    : profiles = profiles ?? [arProfile()];

  List<DeviceCapabilityProfile?> profiles;
  int reads = 0;
  int installs = 0;

  /// Completed by the test to end an installation.
  Completer<ArServicesInstallResult> installation = Completer();

  @override
  Future<DeviceCapabilityProfile> readCapabilityProfile() async {
    reads++;
    final next = profiles.length > 1 ? profiles.removeAt(0) : profiles.single;
    if (next == null) throw const CapabilityProfileException('broken');
    return next;
  }

  @override
  Future<ArServicesInstallResult> installArServices() {
    installs++;
    return installation.future;
  }
}

/// A device whose AR sessions are [FakeArSession]s.
class FakeArSessionBridge extends FakeArBridge {
  FakeArSessionBridge([this.first]);

  FakeArSession? first;
  final List<FakeArSession> sessions = [];

  @override
  ArSession openSession() {
    final session = sessions.isEmpty
        ? first ?? FakeArSession()
        : FakeArSession();
    sessions.add(session);
    return session;
  }
}
