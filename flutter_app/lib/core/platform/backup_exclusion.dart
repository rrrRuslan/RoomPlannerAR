import 'package:flutter/services.dart';

/// Marks a directory as excluded from the iCloud/iTunes backup (iOS). The
/// directory must exist: create it before the call. The mark is set on the
/// directory, because replacing a file atomically would drop it from the file
/// (`design.md`, section 5). Android needs nothing: cloud backup is switched
/// off in the manifest rules.
Future<void> excludeFromBackup(String path) async {
  try {
    await const MethodChannel('com.roomplannerar.flutter/storage')
        .invokeMethod<void>('excludeFromBackup', path);
  } on MissingPluginException {
    // Android and tests: no native side, nothing to exclude.
  } on PlatformException {
    // The cache still works; it only may end up in a backup.
  }
}
