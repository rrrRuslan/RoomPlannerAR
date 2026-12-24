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

/// The check of the AR support of the device (`gallery.md`, 2.1); loading
/// while it runs. Android only: the profile call answers once ARCore has. How
/// it ends does not matter here: the states of `device-support` are shown on
/// entering AR.
@Riverpod(keepAlive: true)
Future<void> arSupportCheck(Ref ref) async {
  if (ref.watch(appPlatformProvider) != AppPlatform.android) return;
  try {
    await ref.watch(arBridgeProvider).readCapabilityProfile();
  } on CapabilityProfileException catch (_) {}
}
