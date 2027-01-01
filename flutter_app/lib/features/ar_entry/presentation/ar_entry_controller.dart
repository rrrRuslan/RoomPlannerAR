import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/no_backup_directory.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/storage/local_flag.dart';
import 'package:room_planner_ar/features/ar_entry/domain/ar_entry_state.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/permissions/data/camera_permission_service.dart';
import 'package:room_planner_ar/features/permissions/domain/camera_status.dart';
import 'package:room_planner_ar/features/permissions/presentation/camera_dialogs.dart';

part 'ar_entry_controller.g.dart';

/// "Got it" on the lower-accuracy warning: once per installation.
@Riverpod(keepAlive: true)
LocalFlag lowerAccuracyAcknowledged(Ref ref) =>
    FileFlag(noBackupDirectory, 'lower-accuracy-acknowledged');

/// The steps between a create action and the AR screen, the same as in the
/// native client (`ArEntryViewModel.kt`). A step whose condition is met is
/// skipped, and nothing is remembered between two actions.
///
/// iOS: device check, warning, camera. Android: device check, AR services,
/// camera, profile again, warning (ARCore tells the depth support only with
/// the camera granted).
@Riverpod(keepAlive: true)
class ArEntry extends _$ArEntry {
  /// Goes up with every dropped action: what it still awaits is ignored.
  int _run = 0;
  GalleryItemKind _kind = GalleryItemKind.design;
  bool _scans = false;
  bool _requesting = false;

  /// The installation of this action said it was done: services that are still
  /// missing are an error.
  bool _installed = false;

  /// The installation that runs, also for an action that was left meanwhile.
  Future<ArServicesInstallResult>? _installation;

  @override
  ArEntryState build() => const ArEntryState.idle();

  bool get _android => ref.read(appPlatformProvider) == AppPlatform.android;

  Future<void> start(GalleryItemKind kind) async {
    if (state is! ArEntryIdle) return;
    _kind = kind;
    _installed = false;
    state = const ArEntryState.busy();
    await _guarded(_checkDevice);
  }

  Future<void> retry() async {
    final blocked = state;
    if (blocked is! ArEntryBlocked ||
        blocked.retrying ||
        blocked.reason == ArBlock.unsupported) {
      return;
    }
    state = blocked.copyWith(retrying: true);
    _installed = false;
    await _guarded(_checkDevice);
  }

  /// "Close", "OK", "Cancel" or "back": the action is dropped.
  void cancel() {
    if (state is ArEntryIdle || state is ArEntryBusy) return;
    _run++;
    state = const ArEntryState.idle();
  }

  /// "Continue" on the explanation.
  Future<void> requestCamera() async {
    if (state is! ArEntryExplanation || _requesting) return;
    _requesting = true;
    try {
      await _guarded((run) async {
        final outcome = await ref.read(cameraPermissionProvider).request();
        if (run != _run) return;
        switch (outcome) {
          case CameraRequestOutcome.granted:
            await _afterCamera(run);
          case CameraRequestOutcome.denied:
            state = const ArEntryState.idle();
          case CameraRequestOutcome.needsSettings:
            _cameraDialog(CameraDialog.settings);
          case CameraRequestOutcome.restricted:
            _cameraDialog(CameraDialog.restricted);
        }
      });
    } finally {
      _requesting = false;
    }
  }

  /// The action does not continue after Settings.
  Future<void> openSettings() async {
    final asked = switch (state) {
      ArEntryCameraDialog(dialog: CameraDialog.settings) => true,
      _ => false,
    };
    if (!asked) return;
    final run = _run;
    state = const ArEntryState.busy();
    var opened = false;
    try {
      opened = await ref.read(cameraPermissionProvider).openSettings();
    } on Exception {
      // Reported like a page that did not open.
    } finally {
      // Also after an Error: "busy" cannot be left by the user.
      if (run == _run) {
        if (opened) {
          state = const ArEntryState.idle();
        } else {
          _cameraDialog(CameraDialog.settingsNotOpened);
        }
      }
    }
  }

  /// "Got it".
  Future<void> acknowledge() async {
    if (state is! ArEntryWarning) return;
    state = const ArEntryState.busy();
    await _guarded((run) async {
      await ref.read(lowerAccuracyAcknowledgedProvider).set(true);
      if (run != _run) return;
      if (_android) {
        _open();
      } else {
        await _camera(run);
      }
    });
  }

  /// The AR screen was left.
  void finished() {
    if (state is ArEntryOpening) state = const ArEntryState.idle();
  }

  /// A step that fails for no known reason ends in the error state.
  Future<void> _guarded(Future<void> Function(int run) step) async {
    final run = _run;
    try {
      await step(run);
    } on Exception {
      if (run == _run) state = const ArEntryState.blocked(ArBlock.checkFailed);
    }
  }

  Future<void> _checkDevice(int run) => _whenReady(run, (profile) async {
    if (_android) {
      await _camera(run);
    } else if (await _warningNeeded(profile)) {
      if (run == _run) state = const ArEntryState.lowerAccuracyWarning();
    } else {
      await _camera(run);
    }
  });

  Future<bool> _warningNeeded(DeviceCapabilityProfile profile) async =>
      profile.depth == DepthSupport.unsupported &&
      !await ref.read(lowerAccuracyAcknowledgedProvider).isSet();

  /// Reads the profile; [next] runs only when an AR session can start.
  Future<void> _whenReady(
    int run,
    Future<void> Function(DeviceCapabilityProfile profile) next,
  ) async {
    final profile = await _profile();
    if (run != _run) return;
    if (profile == null) return _block(ArBlock.checkFailed);
    _scans = profile.scans;
    switch (profile.arSupport) {
      case ArSupport.unsupported:
        _block(ArBlock.unsupported);
      case ArSupport.undeterminedOffline:
        _block(ArBlock.offline);
      case ArSupport.undeterminedError:
        _block(ArBlock.checkFailed);
      case ArSupport.supported:
        switch (profile.arServices) {
          case ArServicesState.ready || ArServicesState.notRequired:
            await next(profile);
          case ArServicesState.unknown:
            _block(ArBlock.checkFailed);
          case ArServicesState.notInstalled || ArServicesState.outdated:
            if (_installed) {
              _block(ArBlock.servicesFailed);
            } else {
              await _install(run);
            }
        }
    }
  }

  /// With one automatic retry; null when it cannot be read.
  Future<DeviceCapabilityProfile?> _profile() async {
    final bridge = ref.read(arBridgeProvider);
    for (var attempt = 1; ; attempt++) {
      try {
        final profile = await bridge.readCapabilityProfile();
        if (profile.arSupport != ArSupport.undeterminedError || attempt == 2) {
          return profile;
        }
      } on CapabilityProfileException {
        if (attempt == 2) return null;
      }
    }
  }

  void _block(ArBlock reason) => state = ArEntryState.blocked(reason);

  Future<void> _install(int run) async {
    final blocked = state;
    state = ArEntryState.installing(
      retried: blocked is ArEntryBlocked ? blocked.reason : null,
    );
    // Never a second one while the system still shows the first.
    final installation = _installation ??= ref
        .read(arBridgeProvider)
        .installArServices()
        .whenComplete(() => _installation = null);
    final result = await installation;
    if (run != _run) return;
    switch (result) {
      case ArServicesInstallResult.ready:
        _installed = true;
        state = const ArEntryState.busy();
        await _checkDevice(run);
      case ArServicesInstallResult.declined:
        state = const ArEntryState.servicesDeclined();
      case ArServicesInstallResult.failed:
        _block(ArBlock.servicesFailed);
      case ArServicesInstallResult.offline:
        _block(ArBlock.servicesOffline);
    }
  }

  Future<void> _camera(int run) async {
    final status = await ref.read(cameraPermissionProvider).status();
    if (run != _run) return;
    switch (status) {
      case CameraStatus.granted:
        await _afterCamera(run);
      case CameraStatus.notRequested || CameraStatus.denied:
        state = ArEntryState.cameraExplanation(scans: _scans);
      case CameraStatus.permanentlyDenied:
        _cameraDialog(CameraDialog.settings);
      case CameraStatus.restricted:
        _cameraDialog(CameraDialog.restricted);
    }
  }

  void _cameraDialog(CameraDialog dialog) => state = ArEntryState.cameraDialog(
    dialog,
    scan: _kind == GalleryItemKind.scan,
  );

  /// On Android the depth support is known only now.
  Future<void> _afterCamera(int run) async {
    if (!_android) return _open();
    state = const ArEntryState.busy();
    await _whenReady(run, (profile) async {
      final warn = await _warningNeeded(profile);
      if (run != _run) return;
      if (warn) {
        state = const ArEntryState.lowerAccuracyWarning();
      } else {
        _open();
      }
    });
  }

  void _open() => state = ArEntryState.opening(_kind);
}
