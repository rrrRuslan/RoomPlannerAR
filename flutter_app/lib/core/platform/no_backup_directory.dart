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
