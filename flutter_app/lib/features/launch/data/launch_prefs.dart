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
      return _first.existsSync();
    } on Object {
      return false;
    }
  }

  @override
  Future<void> markFirstLaunchDone() async {
    await directory.create(recursive: true);
    await _first.writeAsString('1', flush: true);
  }

  @override
  Future<LaterRecord?> readLater() async {
    try {
      if (!_later.existsSync()) return null;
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
  Future<void> writeLater(LaterRecord record) async {
    await directory.create(recursive: true);
    final temp = File('${_later.path}.tmp');
    await temp.writeAsString(
      jsonEncode({
        'version': record.version.normalized,
        'postponedAt': record.postponedAt.toUtc().toIso8601String(),
      }),
      flush: true,
    );
    await temp.rename(_later.path);
  }
}
