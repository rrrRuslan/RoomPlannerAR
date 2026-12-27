import 'dart:async';
import 'dart:convert';
import 'dart:io';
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

/// How long a late "connection lost" is awaited after a socket error.
const imageOfflineWait = Duration(seconds: 1);

/// Previews, posters and icons kept on disk. The content behind a URL never
/// changes (`getAsset`), so a stored copy is never requested again.
class CatalogImageStore {
  CatalogImageStore(this.directory, this._dio);

  final Directory directory;
  final Dio _dio;
  int _sequence = 0;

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

  /// Downloads and stores; throws if there is no complete 200 answer.
  Future<File> fetch(Uri url) async {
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
    if (file == null) {
      if (ref.read(isOnlineProvider).value == false) {
        retryLater();
        return null;
      }
      file = await store.fetch(url);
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
