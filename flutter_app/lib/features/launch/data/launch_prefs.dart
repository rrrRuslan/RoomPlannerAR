import 'dart:convert';
import 'dart:io';

import 'package:room_planner_ar/features/launch/domain/app_version.dart';
import 'package:room_planner_ar/features/launch/domain/later_record.dart';

/// Small launch-related state kept next to the cache, as files and not as
/// system settings: those are included in the iCloud backup (`design.md`,
/// section 5).
abstract interface class LaunchPrefs {
  /// `false` when the mark is missing or cannot be read (a launch counts as
  /// the first one until its splash has fully played).
  Future<bool> isFirstLaunchDone();
  Future<void> markFirstLaunchDone();

  /// `null` when absent or unreadable ("Later" then does not apply).
  Future<LaterRecord?> readLater();
  Future<void> writeLater(LaterRecord record);
}

class FileLaunchPrefs implements LaunchPrefs {
  FileLaunchPrefs(this.directory);

  final Directory directory;

  File get _first => File('${directory.path}/first_launch_done');
  File get _later => File('${directory.path}/later.json');

  @override
  Future<bool> isFirstLaunchDone() async {
    try {
      return await _first.exists();
    } on Object {
      return false;
    }
  }

  @override
  Future<void> markFirstLaunchDone() => _writeAtomically(_first, '1');

  @override
  Future<LaterRecord?> readLater() async {
    try {
      final json = jsonDecode(await _later.readAsString());
      if (json is! Map<String, dynamic>) return null;
      final version = AppVersion.tryParse(json['version'] as String?);
      final at = DateTime.tryParse(json['postponedAt'] as String? ?? '');
      if (version == null || at == null) return null;
      return LaterRecord(version: version, postponedAt: at.toUtc());
    } on Object {
      return null;
    }
  }

  @override
  Future<void> writeLater(LaterRecord record) => _writeAtomically(
    _later,
    jsonEncode({
      'version': record.version.normalized,
      'postponedAt': record.postponedAt.toUtc().toIso8601String(),
    }),
  );

  static int _sequence = 0;

  /// Temporary file, flush, rename over the target. The temporary name is
  /// unique per call, so concurrent writes never share a file; a failed write
  /// removes its own file and leaves the target as it was.
  Future<void> _writeAtomically(File target, String content) async {
    await directory.create(recursive: true);
    final temp = File(
      '${target.path}.${DateTime.now().microsecondsSinceEpoch}.${_sequence++}.tmp',
    );
    try {
      await temp.writeAsString(content, flush: true);
      await temp.rename(target.path);
    } on Object {
      try {
        if (await temp.exists()) await temp.delete();
      } on Object {
        // Nothing more to do.
      }
      rethrow;
    }
  }
}
