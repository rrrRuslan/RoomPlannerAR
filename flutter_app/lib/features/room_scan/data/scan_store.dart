import 'dart:convert';
import 'dart:io';
import 'dart:math';
import 'dart:typed_data';

import 'package:path_provider/path_provider.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/wall_clock.dart';
import 'package:room_planner_ar/features/room_scan/domain/saved_scan.dart';

part 'scan_store.g.dart';

/// Writes one file of a scan.
typedef ScanFileWriter = Future<void> Function(File file, List<int> bytes);

Future<void> _write(File file, List<int> bytes) =>
    file.writeAsBytes(bytes, flush: true);

/// Errors of a full disk or quota: ENOSPC, and EDQUOT of iOS and Android.
const _noSpaceCodes = {28, 69, 122};

/// Saved scans, only on the device (`room-scan`, "Save scan on device").
///
/// One directory per scan, named with a generated id: `model.json` (the
/// `RoomModel`), `meta.json` (name and date) and `thumbnail.png`. A scan is
/// written beside the others and renamed at the end, so the list never has a
/// part of it. Names and contents never go into a log.
class ScanStore {
  ScanStore({
    required this._directory,
    required this._now,
    this._writeFile = _write,
  });

  static const model = 'model.json';
  static const meta = 'meta.json';
  static const thumbnail = 'thumbnail.png';

  /// A name of 30 characters and a date; anything bigger is not a meta file.
  static const _maxMetaBytes = 16 * 1024;

  /// Directories that are not scans start with it.
  static const _hidden = '.';

  final Future<Directory> Function() _directory;
  final DateTime Function() _now;
  final ScanFileWriter _writeFile;

  /// Being written right now: not left over.
  final _writing = <String>{};

  static String newId() {
    final random = Random.secure();
    final bytes = List.generate(16, (_) => random.nextInt(256));
    bytes[6] = bytes[6] & 0x0f | 0x40;
    bytes[8] = bytes[8] & 0x3f | 0x80;
    final hex = [for (final b in bytes) b.toRadixString(16).padLeft(2, '0')]
        .join();
    return '${hex.substring(0, 8)}-${hex.substring(8, 12)}-'
        '${hex.substring(12, 16)}-${hex.substring(16, 20)}-'
        '${hex.substring(20)}';
  }

  /// Saves the scan as [id]; saving the same id again does nothing. Without
  /// [thumbnailPng] the scan is saved without a picture. Throws
  /// [ScanSaveException], and then nothing of the scan stays.
  Future<void> save({
    required String id,
    required String name,
    required Uint8List modelBytes,
    Uint8List? thumbnailPng,
  }) async {
    Directory? temporary;
    final part = '${_hidden}new-$id';
    _writing.add(part);
    try {
      final root = await _directory();
      final target = Directory('${root.path}/$id');
      if (await target.exists()) return;
      temporary = Directory('${root.path}/$part');
      if (await temporary.exists()) await temporary.delete(recursive: true);
      await temporary.create(recursive: true);
      await _writeFile(File('${temporary.path}/$model'), modelBytes);
      await _writeFile(
        File('${temporary.path}/$meta'),
        utf8.encode(
          jsonEncode({
            'name': name,
            'savedAt': _now().toUtc().toIso8601String(),
          }),
        ),
      );
      if (thumbnailPng != null) {
        await _writeFile(File('${temporary.path}/$thumbnail'), thumbnailPng);
      }
      await temporary.rename(target.path);
    } on Exception catch (error) {
      await _remove(temporary);
      throw ScanSaveException(
        error is FileSystemException &&
                _noSpaceCodes.contains(error.osError?.errorCode)
            ? ScanSaveFailure.noSpace
            : ScanSaveFailure.other,
      );
    } finally {
      _writing.remove(part);
    }
  }

  /// Every saved scan. Throws when the storage cannot be read.
  Future<List<SavedScan>> list() async {
    final root = await _directory();
    if (!await root.exists()) return const [];
    final scans = <SavedScan>[];
    await for (final entry in root.list()) {
      if (entry is! Directory) continue;
      final id = _nameOf(entry);
      if (id.startsWith(_hidden)) {
        // Left by a process that ended in the middle of a save or a deletion.
        if (!_writing.contains(id)) await _remove(entry);
        continue;
      }
      final scan = await _read(entry, id);
      if (scan != null) scans.add(scan);
    }
    return scans;
  }

  /// Returns the ids that could not be removed. An unknown id counts as
  /// removed.
  Future<Set<String>> delete(Set<String> ids) async {
    final root = await _directory();
    final failed = <String>{};
    for (final id in ids) {
      final directory = Directory('${root.path}/$id');
      try {
        if (!await directory.exists()) continue;
        // Gone from the list at once, also if removing the files fails.
        final gone = await directory.rename('${root.path}/${_hidden}del-$id');
        await _remove(gone);
      } on FileSystemException {
        failed.add(id);
      }
    }
    return failed;
  }

  static String _nameOf(Directory directory) =>
      directory.uri.pathSegments.lastWhere((segment) => segment.isNotEmpty);

  Future<SavedScan?> _read(Directory directory, String id) async {
    try {
      final file = File('${directory.path}/$meta');
      if (await file.length() > _maxMetaBytes) return null;
      final json = jsonDecode(await file.readAsString());
      if (json case {'name': final String name, 'savedAt': final String date}) {
        final savedAt = DateTime.tryParse(date);
        if (savedAt == null) return null;
        final picture = File('${directory.path}/$thumbnail');
        return SavedScan(
          id: id,
          name: name,
          savedAt: savedAt.toUtc(),
          thumbnailPath: await picture.exists() ? picture.path : null,
        );
      }
      return null;
    } on FileSystemException {
      return null;
    } on FormatException {
      return null;
    }
  }

  Future<void> _remove(Directory? directory) async {
    try {
      if (directory != null && await directory.exists()) {
        await directory.delete(recursive: true);
      }
    } on FileSystemException {
      // Not listed anyway; the next read of the list tries again.
    }
  }
}

/// In the private storage of the app: on iOS in the iCloud backup, on Android
/// out of the cloud backup and in the transfer to a new phone, like designs.
@Riverpod(keepAlive: true)
ScanStore scanStore(Ref ref) => ScanStore(
  directory: () async {
    final support = await getApplicationSupportDirectory();
    return Directory('${support.path}/scans');
  },
  now: ref.watch(wallClockProvider),
);
