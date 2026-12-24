import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/monotonic_time.dart';
import 'package:room_planner_ar/core/platform/no_backup_directory.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/storage/local_flag.dart';
import 'package:room_planner_ar/features/permissions/data/camera_gateway.dart';
import 'package:room_planner_ar/features/permissions/domain/camera_status.dart';

part 'camera_permission_service.g.dart';

/// No person answers a system request this fast: it was not shown.
const Duration _unaskedBelow = Duration(milliseconds: 500);

/// The camera permission for both platforms. The rules are those of the native
/// Android client (`CameraPermission.kt`).
///
/// Android does not tell "never asked" from "don't ask again": both have no
/// rationale. So a denial seen once (the rationale) is remembered until the
/// access is granted. A closed request leaves no rationale and no mark.
///
/// The mark can be wrong after Settings, and a denial made there leaves none.
/// So the mark is dropped on the way to Settings, and set again when a request
/// is refused unasked. How fast a refusal comes depends on the phone, so the
/// second one in a row without a rationale also leads to Settings, but leaves
/// no mark: the user may have closed the request both times.
class CameraPermissionService {
  CameraPermissionService({
    required this.gateway,
    required this.platform,
    required this.deniedMark,
    required this.refusedMark,
    this.clock = monotonicTimeIncludingSleep,
  });

  final CameraGateway gateway;
  final AppPlatform platform;

  /// The camera was denied and no grant has been seen since.
  final LocalFlag deniedMark;

  /// The last request ended without the access and without a rationale.
  final LocalFlag refusedMark;
  final Duration Function() clock;

  /// Read before every action, never cached.
  Future<CameraStatus> status() async => _status(await gateway.facts());

  Future<CameraRequestOutcome> request() async {
    final asked = clock();
    final facts = await gateway.request();
    final unasked = clock() - asked < _unaskedBelow;
    return switch (await _status(facts)) {
      CameraStatus.granted => CameraRequestOutcome.granted,
      CameraStatus.restricted => CameraRequestOutcome.restricted,
      // iOS: a refusal cancels quietly; the next action leads to Settings.
      _ when platform == AppPlatform.ios => CameraRequestOutcome.denied,
      _ when await _onlySettingsHelp(facts, unasked) =>
        CameraRequestOutcome.needsSettings,
      _ => CameraRequestOutcome.denied,
    };
  }

  /// Opens the Settings page; the user may change the mode there, which cannot
  /// be read back.
  Future<bool> openSettings() async {
    await deniedMark.set(false);
    await refusedMark.set(false);
    return gateway.openSettings();
  }

  Future<CameraStatus> _status(CameraFacts facts) async {
    if (facts.restricted) return CameraStatus.restricted;
    if (platform == AppPlatform.ios) {
      if (facts.granted) return CameraStatus.granted;
      return facts.denied
          ? CameraStatus.permanentlyDenied
          : CameraStatus.notRequested;
    }
    if (facts.granted) {
      await deniedMark.set(false);
      await refusedMark.set(false);
      return CameraStatus.granted;
    }
    if (facts.rationale) {
      await deniedMark.set(true);
      await refusedMark.set(false);
      return CameraStatus.denied;
    }
    return await deniedMark.isSet()
        ? CameraStatus.permanentlyDenied
        : CameraStatus.notRequested;
  }

  /// After a request that ended without the access.
  Future<bool> _onlySettingsHelp(CameraFacts facts, bool unasked) async {
    if (facts.rationale) return false;
    // The system answered without showing its request.
    if (unasked) {
      await deniedMark.set(true);
      return true;
    }
    final again = await refusedMark.isSet();
    await refusedMark.set(true);
    return again;
  }
}

@Riverpod(keepAlive: true)
CameraGateway cameraGateway(Ref ref) => const PlatformCameraGateway();

@Riverpod(keepAlive: true)
CameraPermissionService cameraPermission(Ref ref) => CameraPermissionService(
  gateway: ref.watch(cameraGatewayProvider),
  platform: ref.watch(appPlatformProvider),
  deniedMark: FileFlag(noBackupDirectory, 'camera-denied'),
  refusedMark: FileFlag(noBackupDirectory, 'camera-refused'),
);
