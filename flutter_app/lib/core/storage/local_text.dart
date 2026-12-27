import 'dart:io';

import 'package:room_planner_ar/core/platform/no_backup_directory.dart';

/// A short string that lasts as long as the installation.
abstract interface class LocalText {
  /// `null` when nothing was stored or it cannot be read.
  Future<String?> read();

  /// A write that fails is dropped.
  Future<void> write(String value);
}

class FileText implements LocalText {
  FileText(this.directory, this.name);

  FileText.noBackup(String name) : this(noBackupDirectory, name);

  final Future<Directory> Function() directory;
  final String name;
  Future<void> _tail = Future.value();

  Future<File> get _file async => File('${(await directory()).path}/$name');

  @override
  Future<String?> read() async {
    try {
      return await (await _file).readAsString();
    } on Exception {
      return null;
    }
  }

  /// Writes go one after another, so the last one wins.
  @override
  Future<void> write(String value) => _tail = _tail.then((_) async {
    try {
      final file = await _file;
      final temp = File('${file.path}.tmp');
      await temp.writeAsString(value, flush: true);
      await temp.rename(file.path);
    } on Exception {
      // Chosen again the next time.
    }
  });
}
