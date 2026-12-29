import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:path_provider/path_provider.dart';
import 'package:room_planner_ar/core/platform/backup_exclusion.dart';

/// A directory whose files stay on this installation: neither a cloud backup
/// nor a transfer to another device takes them.
Future<Directory> noBackupDirectory() async {
  if (defaultTargetPlatform == TargetPlatform.android) {
    // `noBackupFilesDir`: the manifest rules allow a device transfer of the
    // rest, and path_provider does not offer this one.
    final path = await const MethodChannel('com.roomplannerar.flutter/storage')
        .invokeMethod<String>('noBackupDirectory');
    // An Exception, not a TypeError: who asks for a mark then reads "unset".
    if (path == null) {
      throw const FileSystemException('No directory outside backups');
    }
    return Directory(path);
  }
  final support = await getApplicationSupportDirectory();
  final directory = Directory('${support.path}/no_backup');
  await directory.create(recursive: true);
  await excludeFromBackup(directory.path);
  return directory;
}

/// As [directory], for what must not reach another device: throws where iOS
/// did not take the backup exclusion, instead of going on without it.
Future<Directory> excludedDirectory({
  Future<Directory> Function() directory = noBackupDirectory,
}) async {
  final excluded = await directory();
  if (defaultTargetPlatform == TargetPlatform.iOS &&
      !await excludeFromBackup(excluded.path)) {
    throw const FileSystemException('Not excluded from backups');
  }
  return excluded;
}
