import 'dart:async';
import 'dart:io';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/catalog/data/model_downloader.dart';
import 'package:room_planner_ar/features/catalog/data/model_file_store.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';

part 'model_downloads.g.dart';

/// One opening of a category screen: the "current list" of the specification.
/// It hands at most one model to its [ModelInsertion], and none once closed.
class ModelList {
  ModelList(this.categoryId, this._insertion);

  final String categoryId;
  final ModelInsertion _insertion;

  /// The model to hand over once its download ends.
  String? _wanted;
  int _taps = 0;
  bool _closed = false;
  bool _delivered = false;

  bool get _done => _closed || _delivered;
}

/// All model downloads of the app. They live longer than the screens: leaving
/// a category lets the download finish into the store without insertion.
@Riverpod(keepAlive: true)
class ModelDownloads extends _$ModelDownloads {
  final _jobs = <String, _Job>{};
  final _lists = <ModelList>{};

  /// Cancelled downloads that may still hold their temporary files.
  final _unwinding = <Future<void>>{};

  /// Category of each failed model.
  final _failedIn = <String, String>{};

  @override
  ModelDownloadsState build() {
    ref.listen(isOnlineProvider, (_, next) {
      if (next.value != false) return;
      // Sockets may stay silent for long after the network is gone.
      for (final job in _jobs.values) {
        job.connectionLost = true;
        job.cancel.cancel();
      }
    });
    ref.onDispose(() {
      for (final job in _jobs.values) {
        job.superseded = true;
        job.cancel.cancel();
      }
    });
    return const ModelDownloadsState();
  }

  ModelList openList(String categoryId, ModelInsertion insertion) {
    final list = ModelList(categoryId, insertion);
    _lists.add(list);
    return list;
  }

  /// Leaving the category: no insertion any more, errors are forgotten.
  void closeList(ModelList list) {
    list
      .._closed = true
      .._wanted = null;
    _lists.remove(list);
    if (!ref.mounted || _isOpen(list.categoryId)) return;
    final gone = {
      for (final entry in _failedIn.entries)
        if (entry.value == list.categoryId) entry.key,
    };
    _failedIn.removeWhere((id, _) => gone.contains(id));
    _publish(
      failed: {...state.failed}..removeWhere((id, _) => gone.contains(id)),
    );
  }

  /// Re-reads which files are on the device (on opening a category).
  Future<void> refresh() async {
    final store = await _store();
    if (store != null && ref.mounted) _publish(onDevice: store.ids());
  }

  /// `null` when the storage cannot be used; the next call tries again.
  Future<ModelFileStore?> _store() async {
    try {
      return await ref.read(modelFileStoreProvider.future);
    } on Object catch (error) {
      _log(error);
      if (ref.mounted) ref.invalidate(modelFileStoreProvider);
      return null;
    }
  }

  /// A tap on a model card. The last tap of a list wins.
  Future<SelectOutcome> select(ModelList list, CatalogModel model) async {
    if (list._done) return SelectOutcome.superseded;
    final tap = ++list._taps;
    final store = await _store();
    // The screen may have been left, or a model handed over, meanwhile.
    if (!ref.mounted || tap != list._taps || list._done) {
      return SelectOutcome.superseded;
    }
    if (store == null) {
      _fail(model, DownloadFailure.unknown);
      return SelectOutcome.downloading;
    }

    final stored = store.find(model.id);
    _publish(onDevice: store.ids());
    final online = ref.read(isOnlineProvider).value ?? true;
    // A stored file is used as it is when current, or when there is no way
    // to update it.
    if (stored != null && (stored.version >= model.version || !online)) {
      _cancelOthers(list, model.id);
      _insert(list, (model: model, file: stored.file, version: stored.version));
      return SelectOutcome.inserted;
    }
    if (!online) return SelectOutcome.offline;

    _cancelOthers(list, model.id);
    list._wanted = model.id;
    final running = _jobs[model.id];
    if (running != null) {
      if (running.model.version >= model.version && !running.connectionLost) {
        return SelectOutcome.downloading;
      }
      _cancel(running);
    }
    final job = _jobs[model.id] = _Job(model, [..._unwinding]);
    _forgetFailure(model.id);
    _publish(progress: {...state.progress, model.id: 0});
    unawaited(_run(job, store));
    return SelectOutcome.downloading;
  }

  bool _isOpen(String categoryId) =>
      _lists.any((l) => l.categoryId == categoryId);

  /// Cancels the downloads of the current list only.
  void _cancelOthers(ModelList list, String keep) {
    list._wanted = null;
    final others = [
      for (final job in _jobs.values)
        if (job.model.categoryId == list.categoryId && job.model.id != keep)
          job,
    ];
    for (final job in others) {
      _cancel(job);
      _jobs.remove(job.model.id);
    }
    _publish(
      progress: {...state.progress}
        ..removeWhere((id, _) => others.any((j) => j.model.id == id)),
    );
  }

  void _cancel(_Job job) {
    job.superseded = true;
    job.cancel.cancel();
    final done = job.done.future;
    _unwinding.add(done);
    done.whenComplete(() => _unwinding.remove(done)).ignore();
  }

  Future<void> _run(_Job job, ModelFileStore store) async {
    try {
      // Written only after the cancelled files are gone: two large files at
      // once could report a full storage that is not.
      await Future.wait(job.after);
      if (ref.mounted && !job.superseded) await _download(job, store);
    } finally {
      job.done.complete();
    }
  }

  Future<void> _download(_Job job, ModelFileStore store) async {
    final model = job.model;
    DownloadFailure? failure;
    ReadyModel? ready;
    try {
      final temporary = store.temporary(model);
      try {
        await ref
            .read(modelDownloaderProvider)
            .download(
              model.file,
              temporary,
              cancelToken: job.cancel,
              onProgress: (percent) {
                if (ref.mounted && identical(_jobs[model.id], job)) {
                  _publish(progress: {...state.progress, model.id: percent});
                }
              },
            );
        // Checked and renamed without a gap: a cancelled download leaves
        // nothing.
        if (!job.superseded) {
          final file = store.commit(temporary, model);
          ready = (model: model, file: file, version: model.version);
        }
      } finally {
        if (temporary.existsSync()) temporary.deleteSync();
      }
    } on DownloadException catch (error) {
      failure = error.reason;
    } on Object catch (error) {
      _log(error);
      failure = error is FileSystemException
          ? storageFailure(error)
          : DownloadFailure.unknown;
    }
    if (!ref.mounted || job.superseded || !identical(_jobs[model.id], job)) {
      return;
    }
    _jobs.remove(model.id);
    // Without a connection the cause is the connection, unless the file or
    // the storage is to blame.
    if (job.connectionLost ||
        (ref.read(isOnlineProvider).value == false &&
            failure != DownloadFailure.storageFull &&
            failure != DownloadFailure.fileCorrupted)) {
      failure = DownloadFailure.networkUnavailable;
    }
    final wanting = [
      for (final list in _lists)
        if (list._wanted == model.id && !list._done) list,
    ];
    for (final list in wanting) {
      list._wanted = null;
    }
    final old = ready == null ? store.find(model.id) : null;
    _publish(
      progress: {...state.progress}..remove(model.id),
      onDevice: store.ids(),
    );
    if (ready == null && old != null) {
      // A failed update is silent: the stored version goes into the scene.
      ready = (model: model, file: old.file, version: old.version);
    } else if (ready == null) {
      if (kDebugMode) debugPrint('model download failed: ${failure?.name}');
      _fail(model, failure ?? DownloadFailure.unknown);
      return;
    }
    for (final list in wanting) {
      _insert(list, ready);
    }
  }

  void _insert(ModelList list, ReadyModel ready) {
    if (list._done) return;
    list
      .._delivered = true
      .._wanted = null;
    list._insertion.insert(ready);
  }

  void _fail(CatalogModel model, DownloadFailure reason) {
    // Nobody looks at this category: it is just "not downloaded".
    if (!_isOpen(model.categoryId)) return;
    _failedIn[model.id] = model.categoryId;
    _publish(failed: {...state.failed, model.id: reason});
  }

  void _forgetFailure(String id) {
    _failedIn.remove(id);
    _publish(failed: {...state.failed}..remove(id));
  }

  void _publish({
    Set<String>? onDevice,
    Map<String, int>? progress,
    Map<String, DownloadFailure>? failed,
  }) {
    if (!ref.mounted) return;
    state = state.copyWith(
      onDevice: onDevice ?? state.onDevice,
      progress: progress ?? state.progress,
      failed: failed ?? state.failed,
    );
  }

  /// Type only: messages of system errors carry paths and URLs.
  void _log(Object error) {
    final code = error is FileSystemException
        ? ' ${error.osError?.errorCode}'
        : '';
    debugPrint('model download: ${error.runtimeType}$code');
  }
}

class _Job {
  _Job(this.model, this.after);

  final CatalogModel model;

  /// The cancelled downloads to wait for, and the end of this one.
  final List<Future<void>> after;
  final done = Completer<void>();
  final cancel = CancelToken();

  /// Cancelled by a newer choice: ends without a trace.
  bool superseded = false;
  bool connectionLost = false;
}
