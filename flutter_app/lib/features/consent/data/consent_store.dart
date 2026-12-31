import 'dart:convert';
import 'dart:io';

import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/no_backup_directory.dart';
import 'package:room_planner_ar/features/consent/domain/consent.dart';

part 'consent_store.g.dart';

abstract interface class ConsentStore {
  /// `null` when there is no answer that can be read.
  Future<ConsentRecord?> read();

  /// Throws when the record is not saved; what was saved before then stays.
  Future<void> write(ConsentRecord record);
}

/// One file outside backups and device transfers, replaced as a whole.
class FileConsentStore implements ConsentStore {
  FileConsentStore([this.directory = noBackupDirectory]);

  final Future<Directory> Function() directory;
  Future<void> _tail = Future.value();

  Future<File> get _file async => File('${(await directory()).path}/consent');

  @override
  Future<ConsentRecord?> read() async {
    try {
      final json = jsonDecode(await (await _file).readAsString());
      if (json case {'granted': final bool granted, 'cleanup': final bool c}) {
        return ConsentRecord(granted: granted, cleanupPending: c);
      }
      return null;
    } on Exception {
      return null;
    }
  }

  /// Writes go one after another, so the last one wins.
  @override
  Future<void> write(ConsentRecord record) {
    final written = _tail.then((_) => _replace(record));
    _tail = written.catchError((Object _) {});
    return written;
  }

  Future<void> _replace(ConsentRecord record) async {
    // A consent must not travel to another device. A refusal may: it starts
    // nothing, and holding it back would keep the consent in force.
    if (record.granted) await excludedDirectory(directory: directory);
    final file = await _file;
    final temp = File('${file.path}.tmp');
    await temp.writeAsString(
      jsonEncode({'granted': record.granted, 'cleanup': record.cleanupPending}),
      flush: true,
    );
    await temp.rename(file.path);
  }
}

@Riverpod(keepAlive: true)
ConsentStore consentStore(Ref ref) => FileConsentStore();
