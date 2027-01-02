import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/room_scan/data/scan_store.dart';
import 'package:room_planner_ar/features/room_scan/data/scan_thumbnail.dart';
import 'package:room_planner_ar/features/room_scan/domain/name_state.dart';
import 'package:room_planner_ar/features/room_scan/domain/saved_scan.dart';
import 'package:room_planner_ar/features/room_scan/domain/scan_name.dart';

part 'scan_save_controller.g.dart';

/// Saving from one name dialog. Going to the background changes nothing here:
/// the save goes on, and one result is saved once.
@riverpod
class ScanSave extends _$ScanSave {
  /// The same for every "Save" of this dialog.
  final _id = ScanStore.newId();

  @override
  NameState build() => const NameState.editing();

  /// The text has changed: the message goes.
  void edited() {
    if (state case NameEditing(error: _?)) state = const NameState.editing();
  }

  Future<void> save(String input, RoomModel model) async {
    if (state is! NameEditing) return;
    final name = ScanName.of(input);
    if (name == null) {
      state = const NameState.editing(error: NameError.length);
      return;
    }
    state = const NameState.saving();
    final store = ref.read(scanStoreProvider);
    final render = ref.read(scanThumbnailProvider);
    try {
      final thumbnail = await render(model);
      await store.save(
        id: _id,
        name: name,
        modelBytes: model.encode(),
        thumbnailPng: thumbnail,
      );
      if (ref.mounted) state = const NameState.saved();
    } on ScanSaveException catch (error) {
      if (!ref.mounted) return;
      state = NameState.editing(
        error: switch (error.failure) {
          ScanSaveFailure.noSpace => NameError.noSpace,
          ScanSaveFailure.other => NameError.saveFailed,
        },
      );
    }
  }
}
