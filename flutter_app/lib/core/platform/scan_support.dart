import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';

part 'scan_support.g.dart';

@Riverpod(keepAlive: true)
ArBridge arBridge(Ref ref) => ArBridge();

/// Whether the scan mode exists on this device (`device-support`, "Scans mode
/// availability"): on every Android phone the app installs on (AR Required),
/// on iPhone only with LiDAR. Until the profile is read, and when it cannot be,
/// the answer is no: nothing unavailable is offered.
@Riverpod(keepAlive: true)
FutureOr<bool> scansAvailable(Ref ref) {
  if (ref.watch(appPlatformProvider) == AppPlatform.android) return true;
  return ref
      .watch(arBridgeProvider)
      .readCapabilityProfile()
      .then(
        (profile) => profile.scans,
        onError: (Object _) => false,
        // The next look at the screen asks again (`ref.invalidate`).
      );
}
