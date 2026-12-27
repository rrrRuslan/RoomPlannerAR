import 'dart:async';
import 'dart:collection';
import 'dart:convert';
import 'dart:io';
import 'dart:math';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/files/sha256.dart';
import 'package:room_planner_ar/core/network/dio_provider.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/no_backup_directory.dart';

part 'catalog_image_store.g.dart';

const maxImageBytes = 10 * 1024 * 1024;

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

/// Previews, posters and icons kept on disk. The content behind a URL never
/// changes (`getAsset`), so a stored copy is never requested again.
class CatalogImageStore {
  CatalogImageStore(this.directory, this._dio);

  final Directory directory;
  final Dio _dio;
  int _sequence = 0;
  int _requests = 0;
  final _queue = Queue<Completer<void>>();

  /// Hash of the URL: the file name and the retry key, which may be logged.
  static String keyOf(Uri url) =>
      (Sha256()..add(utf8.encode(url.toString()))).close();

  File _file(Uri url) => File('${directory.path}/${keyOf(url)}');

  File? cached(Uri url) {
    final file = _file(url);
    return file.existsSync() ? file : null;
  }

  /// Drops a copy that could not be decoded.
  Future<void> discard(Uri url) async {
    final file = _file(url);
    if (await file.exists()) await file.delete();
  }

  /// Downloads and stores in its turn; throws if there is no complete 200
  /// answer. A picture that is not [needed] any more when its turn comes is not
  /// requested (`null`), so what is on the screen is not kept waiting by what
  /// was scrolled away.
  Future<File?> fetch(Uri url, {required bool Function() needed}) async {
    if (_requests < maxImageRequests) {
      _requests++;
    } else {
      final turn = Completer<void>();
      _queue.add(turn);
      await turn.future; // the slot is handed over
    }
    try {
      return needed() ? await _download(url) : null;
    } finally {
      if (_queue.isEmpty) {
        _requests--;
      } else {
        _queue.removeFirst().complete();
      }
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
        if (bytes.length > maxImageBytes) {
          throw const HttpException('image over the limit');
        }
      }
      if (response.statusCode != 200 || bytes.isEmpty) {
        throw const HttpException('no image');
      }
      await temporary.writeAsBytes(bytes.takeBytes(), flush: true);
      return await temporary.rename(_file(url).path);
    } finally {
      cancel.cancel();
      if (await temporary.exists()) await temporary.delete();
    }
  }

  Future<void> cleanUp() async {
    await for (final entity in directory.list()) {
      if (entity is File && entity.path.endsWith('.tmp')) await entity.delete();
    }
  }
}

@Riverpod(keepAlive: true)
Future<CatalogImageStore> catalogImageStore(Ref ref) async {
  final directory = Directory('${(await noBackupDirectory()).path}/images');
  await directory.create(recursive: true);
  final store = CatalogImageStore(directory, ref.watch(dioProvider));
  await store.cleanUp();
  return store;
}

/// The stored copy of a picture, or `null` for the placeholder. A picture that
/// failed without a connection loads again after it returns.
@riverpod
Future<File?> catalogImage(Ref ref, Uri url) async {
  void retryLater() {
    if (!ref.mounted) return;
    ref.read(reconnectRetryProvider.notifier).register(
      'image:${CatalogImageStore.keyOf(url)}',
      () {
        if (ref.mounted) ref.invalidateSelf();
      },
    );
  }

  try {
    final store = await ref.watch(catalogImageStoreProvider.future);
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
    if (ref.mounted) ref.keepAlive();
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
