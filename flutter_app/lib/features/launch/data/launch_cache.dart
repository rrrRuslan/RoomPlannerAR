import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/part_validator.dart';

/// A stored part: the response body byte for byte and its `ETag`.
final class CachedPart {
  const CachedPart({required this.body, this.etag});

  final Uint8List body;
  final String? etag;
}

/// Launch data cache (`design.md`, section 1): one independent record per
/// part.
abstract interface class LaunchCache {
  /// `null` when the record is absent, unreadable, of another format or
  /// origin, or larger than the limit (such a part counts as absent).
  Future<CachedPart?> read(LaunchPart part);

  /// Atomic replace. Throws if the write fails or the body is over the limit;
  /// the old record stays intact.
  Future<void> write(LaunchPart part, Uint8List body, String? etag);

  /// Removes temporary files left by an interrupted write.
  Future<void> cleanUp();
}

/// One file per part: a JSON header line (`formatVersion`, `origin`, `etag`,
/// `savedAt`, `bodyLength`), `\n`, then the body unchanged. The body and the
/// ETag live in one file, so they cannot diverge; the file is written to a
/// temporary file, flushed and renamed over the old one.
class FileLaunchCache implements LaunchCache {
  FileLaunchCache(
    this.directory, {
    required this.origin,
    DateTime Function()? now,
  }) : _now = now ?? DateTime.now;

  static const formatVersion = 1;
  static const maxEtagLength = 256;

  /// Room for the JSON header line on top of the body limit.
  static const maxHeaderBytes = 4096;

  final Directory directory;

  /// Scheme, host and port of the API the records come from; records of
  /// another origin are ignored (a debug build against another backend).
  final String origin;
  final DateTime Function() _now;
  final _tails = <LaunchPart, Future<void>>{};

  File _file(LaunchPart part) =>
      File('${directory.path}/${part.fileName}.part');

  @override
  Future<CachedPart?> read(LaunchPart part) async {
    try {
      final file = _file(part);
      // A file of an absurd size is not read at all (a missing file throws
      // below and counts as an absent record).
      if (await file.length() > maxPartBytes + maxHeaderBytes) return null;
      final bytes = await file.readAsBytes();
      final newline = bytes.indexOf(0x0A);
      if (newline < 0) return null;
      final header = jsonDecode(utf8.decode(bytes.sublist(0, newline)));
      if (header is! Map<String, dynamic>) return null;
      if (header['formatVersion'] != formatVersion) return null;
      if (header['origin'] != origin) return null;
      final length = header['bodyLength'];
      final etag = header['etag'];
      final body = bytes.sublist(newline + 1);
      if (length is! int || length != body.length || length > maxPartBytes) {
        return null;
      }
      if (etag != null && etag is! String) return null;
      return CachedPart(body: body, etag: _storable(etag as String?));
    } on Object {
      return null;
    }
  }

  @override
  Future<void> write(LaunchPart part, Uint8List body, String? etag) {
    // Writes of one part go one after another.
    final previous = _tails[part] ?? Future<void>.value();
    final next = previous
        .catchError((Object _) {})
        .then((_) => _write(part, body, etag));
    _tails[part] = next;
    return next;
  }

  /// The `ETag` goes back into an `If-None-Match` header, where `dart:io`
  /// throws on anything but printable ASCII: such a value is not stored.
  static String? _storable(String? etag) {
    if (etag == null || etag.isEmpty || etag.length > maxEtagLength) {
      return null;
    }
    for (final unit in etag.codeUnits) {
      if (unit < 0x20 || unit > 0x7E) return null;
    }
    return etag;
  }

  Future<void> _write(LaunchPart part, Uint8List body, String? etag) async {
    if (body.length > maxPartBytes) {
      throw ArgumentError.value(body.length, 'body', 'larger than the limit');
    }
    await directory.create(recursive: true);
    final stored = _storable(etag);
    final header = utf8.encode(
      jsonEncode({
        'formatVersion': formatVersion,
        'origin': origin,
        'etag': stored,
        'savedAt': _now().toUtc().toIso8601String(),
        'bodyLength': body.length,
      }),
    );
    final temp = File('${_file(part).path}.tmp');
    final handle = await temp.open(mode: FileMode.write);
    try {
      await handle.writeFrom(header);
      await handle.writeFrom(const [0x0A]);
      await handle.writeFrom(body);
      await handle.flush();
    } finally {
      await handle.close();
    }
    await temp.rename(_file(part).path);
  }

  @override
  Future<void> cleanUp() async {
    try {
      await for (final entity in directory.list()) {
        if (entity is File && entity.path.endsWith('.tmp')) {
          await entity.delete();
        }
      }
    } on Object {
      // Leftovers are harmless.
    }
  }
}
