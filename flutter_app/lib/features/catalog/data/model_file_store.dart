import 'dart:io';

import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/no_backup_directory.dart';
import 'package:room_planner_ar/features/catalog/data/no_retry.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';

part 'model_file_store.g.dart';

/// A verified file on the device.
typedef StoredModel = ({File file, int version});

/// Model files, kept by model id and version (never by the file name of the
/// URL). Verified files only; downloads are written under `tmp/` with the
/// final extension and renamed into place. Nothing is ever removed except
/// older versions of a model that was updated.
class ModelFileStore {
  ModelFileStore(this.directory);

  final Directory directory;
  int _sequence = 0;

  static final _name = RegExp(r'^(.+)_(\d+)\.(usdz|glb)$');

  Directory get _tmp => Directory('${directory.path}/tmp');

  /// Removes what an interrupted process left. Call before any download.
  Future<void> cleanUp() async {
    try {
      if (await _tmp.exists()) await _tmp.delete(recursive: true);
    } on FileSystemException {
      // Leftovers are removed the next time.
    }
  }

  List<({String id, StoredModel stored})> _all() {
    try {
      return [
        for (final entity in directory.listSync())
          if (entity is File)
            if (_name.firstMatch(entity.uri.pathSegments.last) case final m?)
              (
                id: m.group(1)!,
                stored: (file: entity, version: int.parse(m.group(2)!)),
              ),
      ];
    } on FileSystemException {
      return const [];
    }
  }

  Set<String> ids() => {for (final entry in _all()) entry.id};

  /// The newest verified version of the model, if the file is still there.
  StoredModel? find(String id) {
    StoredModel? best;
    for (final entry in _all()) {
      if (entry.id == id && entry.stored.version > (best?.version ?? 0)) {
        best = entry.stored;
      }
    }
    return best;
  }

  /// A new empty place for one download.
  File temporary(CatalogModel model) {
    _tmp.createSync(recursive: true);
    return File(
      '${_tmp.path}/${_sequence++}-${model.id}_${model.version}'
      '.${model.file.format.name}',
    );
  }

  /// Atomic: the file appears complete or not at all. Synchronous, so that a
  /// cancellation cannot slip in between its check and the rename.
  File commit(File temporary, CatalogModel model) {
    final target = temporary.renameSync(
      '${directory.path}/${model.id}_${model.version}'
      '.${model.file.format.name}',
    );
    for (final entry in _all()) {
      if (entry.id == model.id && entry.stored.version < model.version) {
        try {
          entry.stored.file.deleteSync();
        } on FileSystemException {
          // The newer version wins in [find] anyway.
        }
      }
    }
    return target;
  }
}

/// Private storage that is neither backed up nor cleared as a cache:
/// `noBackupFilesDir` on Android, an excluded Application Support directory on
/// iOS.
@Riverpod(keepAlive: true, retry: noRetry)
Future<ModelFileStore> modelFileStore(Ref ref) async {
  final directory = Directory('${(await noBackupDirectory()).path}/models');
  await directory.create(recursive: true);
  final store = ModelFileStore(directory);
  await store.cleanUp();
  return store;
}
