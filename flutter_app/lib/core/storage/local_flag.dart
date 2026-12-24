import 'dart:io';

/// A yes/no mark that lasts as long as the installation.
abstract interface class LocalFlag {
  /// `false` when the mark is missing or cannot be read.
  Future<bool> isSet();

  /// A write that fails is dropped: the mark then stays as it was.
  Future<void> set(bool value);
}

/// The mark as an empty file in [directory].
class FileFlag implements LocalFlag {
  FileFlag(this.directory, this.name);

  final Future<Directory> Function() directory;
  final String name;

  Future<File> get _file async => File('${(await directory()).path}/$name');

  @override
  Future<bool> isSet() async {
    try {
      return await (await _file).exists();
    } on Exception {
      return false;
    }
  }

  @override
  Future<void> set(bool value) async {
    try {
      final file = await _file;
      if (value) {
        await file.create(recursive: true);
      } else if (await file.exists()) {
        await file.delete();
      }
    } on Exception {
      // Asked for again the next time.
    }
  }
}
