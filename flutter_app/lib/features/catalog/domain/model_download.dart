import 'dart:io';

import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';

part 'model_download.freezed.dart';

/// Why a download failed; the names match `error_code` of `analytics`.
enum DownloadFailure {
  networkUnavailable,
  timeout,
  serverError,
  notFound,
  storageFull,
  fileCorrupted,

  /// The phone could not tell whether the file opens as a model; the file is
  /// not to blame.
  notChecked,
  unknown,
}

final class DownloadException implements Exception {
  const DownloadException(this.reason);
  final DownloadFailure reason;
}

/// How one model card looks.
@freezed
sealed class ModelCardStatus with _$ModelCardStatus {
  const factory ModelCardStatus.notDownloaded() = ModelNotDownloaded;
  const factory ModelCardStatus.downloaded() = ModelDownloaded;

  /// [percent] 100 means the file is being checked.
  const factory ModelCardStatus.downloading(int percent) = ModelDownloading;
  const factory ModelCardStatus.failed(DownloadFailure reason) = ModelFailed;
}

@freezed
abstract class ModelDownloadsState with _$ModelDownloadsState {
  const factory ModelDownloadsState({
    /// Ids with a verified file of any version.
    @Default({}) Set<String> onDevice,

    /// Percent of the running downloads by model id.
    @Default({}) Map<String, int> progress,
    @Default({}) Map<String, DownloadFailure> failed,
  }) = _ModelDownloadsState;
  const ModelDownloadsState._();

  ModelCardStatus status(String id) {
    if (progress[id] case final percent?) {
      return ModelCardStatus.downloading(percent);
    }
    if (failed[id] case final reason?) return ModelCardStatus.failed(reason);
    return onDevice.contains(id)
        ? const ModelCardStatus.downloaded()
        : const ModelCardStatus.notDownloaded();
  }
}

/// A model with a verified file, ready for the scene.
typedef ReadyModel = ({CatalogModel model, File file, int version});

/// The receiver of the chosen model: the editor (slice 7a). Until then a
/// debug double; choosing it also closes the catalog.
abstract interface class ModelInsertion {
  void insert(ReadyModel ready);
}

/// What a tap on a model did.
enum SelectOutcome {
  /// Handed to [ModelInsertion] at once.
  inserted,

  /// A download runs; the model is handed over when it is verified.
  downloading,

  /// No connection and no file: show the message, nothing changed.
  offline,

  /// A later tap took over before this one was handled.
  superseded,
}
