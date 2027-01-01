import 'package:freezed_annotation/freezed_annotation.dart';

part 'saved_scan.freezed.dart';

/// A scan as the list of the storage knows it; the model stays in its file.
@freezed
abstract class SavedScan with _$SavedScan {
  const factory SavedScan({
    required String id,
    required String name,

    /// The moment of saving, UTC.
    required DateTime savedAt,
    String? thumbnailPath,
  }) = _SavedScan;
}

/// Why a scan could not be saved.
enum ScanSaveFailure { noSpace, other }

class ScanSaveException implements Exception {
  const ScanSaveException(this.failure);

  final ScanSaveFailure failure;

  @override
  String toString() => 'ScanSaveException(${failure.name})';
}
