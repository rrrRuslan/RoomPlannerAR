import 'dart:async';
import 'dart:collection';
import 'dart:convert';
import 'dart:io';
import 'dart:math';
import 'dart:typed_data';

import 'package:crypto/crypto.dart';
import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/network/dio_provider.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/no_backup_directory.dart';
import 'package:room_planner_ar/features/catalog/data/no_retry.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog_builder.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

part 'catalog_image_store.g.dart';

const maxImageBytes = 8 * 1024 * 1024;

/// The limits of the icons of the guide, the same in both clients.
const maxGuideIconBytes = 512 * 1024;
const maxGuideIconStoreBytes = 4 * 1024 * 1024;

/// Pictures requested at once by the whole app: the server limits the
/// requests of one address to `/api/v1/assets/`, model files included.
const maxImageRequests = 6;

/// The longest wait the server can ask for before the one repeated request.
const maxRetryAfter = Duration(seconds: 60);

/// How long to wait before asking again after "too many requests" (429) or
/// "busy" (503); `null` for any other failure.
Duration? retryAfterOf(DioException error) {
  final response = error.response;
  if (response?.statusCode != 429 && response?.statusCode != 503) return null;
  final seconds = int.tryParse(response!.headers.value('retry-after') ?? '');
  return Duration(seconds: min(max(seconds ?? 1, 1), maxRetryAfter.inSeconds));
}

/// How long a late "connection lost" is awaited after a socket error.
const imageOfflineWait = Duration(seconds: 1);

/// Whether the first bytes are a PNG, JPEG or WebP signature.
bool isPicture(List<int> head) {
  bool at(int offset, List<int> expected) {
    if (head.length < offset + expected.length) return false;
    for (var i = 0; i < expected.length; i++) {
      if (head[offset + i] != expected[i]) return false;
    }
    return true;
  }

  return at(0, const [0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]) ||
      at(0, const [0xFF, 0xD8, 0xFF]) ||
      at(0, 'RIFF'.codeUnits) && at(8, 'WEBP'.codeUnits);
}

/// One download of a URL, shared by everyone who asks while it runs.
class _Request {
  _Request(bool Function() needed) : needed = [needed];

  final List<bool Function()> needed;
  late final Future<File?> file;
}

/// The turns of picture requests, [maxImageRequests] at a time.
class PictureSlots {
  int _requests = 0;
  final _queue = Queue<Completer<void>>();

  Future<void> take() async {
    if (_requests < maxImageRequests) {
      _requests++;
      return;
    }
    final turn = Completer<void>();
    _queue.add(turn);
    await turn.future; // the slot is handed over
  }

  void release() {
    if (_queue.isEmpty) {
      _requests--;
    } else {
      _queue.removeFirst().complete();
    }
  }
}

/// Pictures kept on disk: one instance for the previews, posters and icons of
/// the catalog, one for the icons of the guide. The content behind a URL never
/// changes (`getAsset`), so a stored copy is never requested again.
class CatalogImageStore {
  CatalogImageStore(
    this.directory,
    this._dio, {
    this.maxFileBytes = maxImageBytes,
    this.maxBytes,
    PictureSlots? slots,
  }) : _slots = slots ?? PictureSlots();

  final Directory directory;
  final Dio _dio;
  final int maxFileBytes;

  /// What all the files may take; the least recently asked for make room.
  /// `null` for the catalog: a picture that was shown stays available offline.
  final int? maxBytes;

  /// The size of the files of a limited store, counted when it is opened.
  int? _total;
  final PictureSlots _slots;
  int _sequence = 0;
  final _running = <String, _Request>{};

  /// Hash of the URL: the file name and the retry key, which may be logged.
  static String keyOf(Uri url) =>
      sha256.convert(utf8.encode(url.toString())).toString();

  File _file(Uri url) => File('${directory.path}/${keyOf(url)}');

  /// The stored copy; a damaged one is deleted and counts as absent.
  File? cached(Uri url) {
    final file = _file(url);
    try {
      if (!file.existsSync()) return null;
      final handle = file.openSync();
      final List<int> head;
      try {
        head = handle.readSync(12);
      } finally {
        handle.closeSync();
      }
      if (isPicture(head)) {
        if (maxBytes != null) _touch(file);
        return file;
      }
      file.deleteSync();
    } on FileSystemException {
      // Unreadable: the same as absent.
    }
    return null;
  }

  /// The time of a file is when it was last asked for.
  void _touch(File file) {
    try {
      file.setLastModifiedSync(DateTime.now());
    } on FileSystemException {
      // The copy is still good.
    }
  }

  /// Drops a copy that could not be decoded.
  Future<void> discard(Uri url) async {
    final file = _file(url);
    if (await file.exists()) await file.delete();
  }

  /// Downloads and stores in its turn; throws if there is no complete 200
  /// answer with a picture. A picture that nobody [needed] any more when its
  /// turn comes is not requested (`null`), so what is on the screen is not
  /// kept waiting by what was scrolled away.
  Future<File?> fetch(Uri url, {required bool Function() needed}) {
    final key = keyOf(url);
    final running = _running[key];
    if (running != null) {
      running.needed.add(needed);
      return running.file;
    }
    final request = _running[key] = _Request(needed);
    return request.file = _inTurn(url, key, request);
  }

  Future<File?> _inTurn(Uri url, String key, _Request request) async {
    await _slots.take();
    try {
      if (!request.needed.any((needed) => needed())) return null;
      // It may have been stored while waiting.
      return cached(url) ?? await _download(url);
    } finally {
      _running.remove(key);
      _slots.release();
    }
  }

  Future<File> _download(Uri url) async {
    final cancel = CancelToken();
    final temporary = File('${_file(url).path}.${_sequence++}.tmp');
    try {
      final response = await _dio.getUri<ResponseBody>(
        url,
        cancelToken: cancel,
        options: Options(
          responseType: ResponseType.stream,
          followRedirects: false,
        ),
      );
      final bytes = BytesBuilder(copy: false);
      await for (final chunk in response.data!.stream) {
        bytes.add(chunk);
        if (bytes.length > maxFileBytes) {
          throw const HttpException('image over the limit');
        }
      }
      final data = bytes.takeBytes();
      final type = response.headers.value(Headers.contentTypeHeader) ?? '';
      if (response.statusCode != 200 ||
          !type.startsWith('image/') ||
          !isPicture(data)) {
        throw const HttpException('no image');
      }
      await temporary.writeAsBytes(data, flush: true);
      final file = await temporary.rename(_file(url).path);
      _makeRoom(file, data.length);
      return file;
    } finally {
      cancel.cancel();
      if (await temporary.exists()) await temporary.delete();
    }
  }

  /// Removes the least recently asked for once all take more than [maxBytes].
  /// The files are only listed then: the running total is enough before.
  void _makeRoom(File added, int size) {
    final limit = maxBytes;
    if (limit == null) return;
    final counted = _total;
    if (counted != null && counted + size <= limit) {
      _total = counted + size;
      return;
    }
    try {
      final files = [
        for (final entity in directory.listSync())
          if (entity is File && !entity.path.endsWith('.tmp'))
            (file: entity, stat: entity.statSync()),
      ]..sort((a, b) => a.stat.modified.compareTo(b.stat.modified));
      var total = files.fold(0, (sum, f) => sum + f.stat.size);
      for (final (:file, :stat) in files) {
        if (total <= limit) break;
        if (file.uri.pathSegments.last == added.uri.pathSegments.last) continue;
        file.deleteSync();
        total -= stat.size;
      }
      _total = total;
    } on FileSystemException {
      // Counted again after a later download.
      _total = null;
    }
  }

  /// Removes what an interrupted process left and counts the rest.
  Future<void> cleanUp() async {
    try {
      var total = 0;
      await for (final entity in directory.list()) {
        if (entity is! File) continue;
        if (entity.path.endsWith('.tmp')) {
          await entity.delete();
        } else if (maxBytes != null) {
          total += await entity.length();
        }
      }
      if (maxBytes != null) _total = total;
    } on FileSystemException {
      // Leftovers are removed the next time.
    }
  }

  /// Removes the copies of pictures that are not among [urls].
  void retain(Set<Uri> urls) {
    final keys = {for (final url in urls) keyOf(url)};
    try {
      for (final entity in directory.listSync()) {
        final name = entity.uri.pathSegments.last;
        if (entity is File && !name.endsWith('.tmp') && !keys.contains(name)) {
          entity.deleteSync();
        }
      }
    } on FileSystemException {
      // Removed the next time.
    }
  }
}

/// The documents that refer to pictures of the catalog, when fresh.
(Map<String, dynamic>?, Map<String, dynamic>?, Map<String, dynamic>?) _fresh(
  LaunchSnapshot snapshot,
) {
  Map<String, dynamic>? of(LaunchPart part) {
    final state = snapshot.part(part);
    return state.freshness == PartFreshness.fresh ? state.json : null;
  }

  return (of(LaunchPart.menu), of(LaunchPart.models), of(LaunchPart.tags));
}

@Riverpod(keepAlive: true)
PictureSlots pictureSlots(Ref ref) => PictureSlots();

@Riverpod(keepAlive: true, retry: noRetry)
Future<CatalogImageStore> catalogImageStore(Ref ref) async {
  final directory = Directory('${(await noBackupDirectory()).path}/images');
  await directory.create(recursive: true);
  final store = CatalogImageStore(
    directory,
    ref.watch(dioProvider),
    slots: ref.watch(pictureSlotsProvider),
  );
  await store.cleanUp();
  // Cached data may be old: only fresh data says what is not used any more.
  ref.listen(launchLoaderProvider.select(_fresh), (_, documents) {
    if (documents case (final menu?, final models?, final tags?)) {
      store.retain(referencedPictures(menu, models, tags));
    }
  }, fireImmediately: true);
  return store;
}

@Riverpod(keepAlive: true, retry: noRetry)
Future<CatalogImageStore> guideIconStore(Ref ref) async {
  final directory = Directory(
    '${(await noBackupDirectory()).path}/guide_icons',
  );
  await directory.create(recursive: true);
  final store = CatalogImageStore(
    directory,
    ref.watch(dioProvider),
    maxFileBytes: maxGuideIconBytes,
    maxBytes: maxGuideIconStoreBytes,
    slots: ref.watch(pictureSlotsProvider),
  );
  await store.cleanUp();
  return store;
}

/// The stored copy of a picture, or `null` for the placeholder. A picture that
/// failed without a connection loads again after it returns.
@riverpod
Future<File?> catalogImage(Ref ref, Uri url) => _picture(
  ref,
  url,
  ref.watch(catalogImageStoreProvider.future),
  retryKey: 'image',
  keep: true,
);

/// The same for an icon of the guide. It is not kept in memory, so that every
/// opening of the menu counts as asking for it.
@riverpod
Future<File?> guideIcon(Ref ref, Uri url) => _picture(
  ref,
  url,
  ref.watch(guideIconStoreProvider.future),
  retryKey: 'icon',
  keep: false,
);

Future<File?> _picture(
  Ref ref,
  Uri url,
  Future<CatalogImageStore> opened, {
  required String retryKey,
  required bool keep,
}) async {
  void retryLater() {
    if (!ref.mounted) return;
    ref.read(reconnectRetryProvider.notifier).register(
      '$retryKey:${CatalogImageStore.keyOf(url)}',
      () {
        if (ref.mounted) ref.invalidateSelf();
      },
    );
  }

  try {
    final store = await opened;
    var file = store.cached(url);
    for (var repeated = false; file == null; repeated = true) {
      if (!ref.mounted) return null;
      if (ref.read(isOnlineProvider).value == false) {
        retryLater();
        return null;
      }
      try {
        file = await store.fetch(url, needed: () => ref.mounted);
        if (file == null) return null;
      } on DioException catch (error) {
        // Not a final refusal: asked once more, outside the queue meanwhile.
        final wait = repeated ? null : retryAfterOf(error);
        if (wait == null || !ref.mounted) rethrow;
        await _pause(ref, wait);
      }
    }
    if (keep && ref.mounted) ref.keepAlive();
    return file;
  } on Object catch (error) {
    if (kDebugMode) debugPrint('catalog image failed: ${error.runtimeType}');
    // Unless the server answered, it may be the connection, which the
    // platform reports a little later.
    final answered =
        error is DioException && error.type == DioExceptionType.badResponse;
    if (!answered && ref.mounted) {
      if (ref.read(isOnlineProvider).value != false) {
        await Future<void>.delayed(imageOfflineWait);
      }
      if (ref.mounted && ref.read(isOnlineProvider).value == false) {
        retryLater();
      }
    }
    return null;
  }
}

/// Waits, but not after the picture stopped being needed.
Future<void> _pause(Ref ref, Duration time) {
  final done = Completer<void>();
  final timer = Timer(time, done.complete);
  ref.onDispose(() {
    timer.cancel();
    if (!done.isCompleted) done.complete();
  });
  return done.future;
}
