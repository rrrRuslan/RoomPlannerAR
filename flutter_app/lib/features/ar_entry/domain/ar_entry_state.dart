import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/permissions/presentation/camera_dialogs.dart';

part 'ar_entry_state.freezed.dart';

/// Why AR cannot start (`ar-session.md`, 1.2).
enum ArBlock {
  offline,
  servicesOffline,
  checkFailed,
  servicesFailed,
  unsupported,
}

/// Where the steps between a create action and the AR screen stand.
@freezed
sealed class ArEntryState with _$ArEntryState {
  const ArEntryState._();

  const factory ArEntryState.idle() = ArEntryIdle;

  /// Checking: the create action shows progress.
  const factory ArEntryState.busy() = ArEntryBusy;

  /// The AR services are being installed. [retried] is the blocking screen
  /// that asked for it.
  const factory ArEntryState.installing({ArBlock? retried}) = ArEntryInstalling;

  /// The user refused the installation.
  const factory ArEntryState.servicesDeclined() = ArEntryServicesDeclined;

  const factory ArEntryState.blocked(
    ArBlock reason, {
    @Default(false) bool retrying,
  }) = ArEntryBlocked;

  const factory ArEntryState.lowerAccuracyWarning() = ArEntryWarning;

  /// [scans]: the device can scan rooms, so the camera is for that too.
  const factory ArEntryState.cameraExplanation({required bool scans}) =
      ArEntryExplanation;

  /// [scan]: the dialog is on the way to a room scan.
  const factory ArEntryState.cameraDialog(
    CameraDialog dialog, {
    @Default(false) bool scan,
  }) = ArEntryCameraDialog;

  /// Every step is done: the AR screen is to be opened.
  const factory ArEntryState.opening(GalleryItemKind kind) = ArEntryOpening;

  /// Something lies over the main screen.
  bool get covers => switch (this) {
    ArEntryIdle() || ArEntryBusy() || ArEntryOpening() => false,
    ArEntryInstalling(:final retried) => retried != null,
    _ => true,
  };

  /// The create action shows progress.
  bool get creating => switch (this) {
    ArEntryBusy() || ArEntryInstalling() || ArEntryOpening() => true,
    _ => false,
  };
}
