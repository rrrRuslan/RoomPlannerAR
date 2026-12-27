import 'dart:convert';
import 'dart:io';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:crypto/crypto.dart';
import 'package:dio/dio.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/network/dio_provider.dart';
import 'package:room_planner_ar/features/catalog/data/model_file_verifier.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';

part 'model_downloader.g.dart';

/// Where the bytes of a download go; replaced in tests to fill the storage.
abstract interface class PartSink {
  Future<void> add(List<int> bytes);

  /// Flushes and closes.
  Future<void> close();
}

class FileSink implements PartSink {
  FileSink(this._file);

  static Future<PartSink> open(File file) async =>
      FileSink(await file.open(mode: FileMode.write));

  final RandomAccessFile _file;

  @override
  Future<void> add(List<int> bytes) => _file.writeFrom(bytes);

  @override
  Future<void> close() async {
    try {
      await _file.flush();
    } finally {
      await _file.close();
    }
  }
}

/// Streams one model file into a temporary file and checks it: size, SHA-256,
/// opens as a model. The caller renames the file after a success and deletes it
/// otherwise.
class ModelDownloader {
  ModelDownloader(this._dio, this._verifier, {this.openSink = FileSink.open});

  final Dio _dio;
  final ModelFileVerifier _verifier;
  final Future<PartSink> Function(File) openSink;

  /// Throws [DownloadException]. [onProgress] gets 0..100 when it changes.
  Future<void> download(
    ModelFile file,
    File target, {
    required CancelToken cancelToken,
    required void Function(int percent) onProgress,
  }) async {
    // Own token: a dropped response closes its connection.
    final local = CancelToken();
    cancelToken.whenCancel.then((e) => local.cancel(e.error)).ignore();
    PartSink? sink;
    try {
      final response = await _dio.getUri<ResponseBody>(
        file.url,
        cancelToken: local,
        options: Options(
          responseType: ResponseType.stream,
          followRedirects: false,
          validateStatus: (_) => true,
          headers: {'Accept-Encoding': 'identity'},
        ),
      );
      final status = response.statusCode;
      if (status != 200) {
        throw DownloadException(
          status == 404
              ? DownloadFailure.notFound
              : DownloadFailure.serverError,
        );
      }
      final out = sink = await openSink(target);
      late final Digest digest;
      final hash = sha256.startChunkedConversion(
        ChunkedConversionSink.withCallback((all) => digest = all.single),
      );
      var received = 0;
      var percent = 0;
      await for (final chunk in response.data!.stream) {
        received += chunk.length;
        // More than announced: stop before it reaches the storage.
        if (received > file.sizeBytes) {
          throw const DownloadException(DownloadFailure.fileCorrupted);
        }
        await out.add(chunk);
        hash.add(chunk);
        final next = received * 100 ~/ file.sizeBytes;
        if (next != percent) onProgress(percent = next);
      }
      sink = null;
      await out.close();
      hash.close();
      if (received != file.sizeBytes || digest.toString() != file.sha256) {
        throw const DownloadException(DownloadFailure.fileCorrupted);
      }
      switch (await _verifier(target)) {
        case ModelFileCheck.ready:
          break;
        case ModelFileCheck.damaged:
          throw const DownloadException(DownloadFailure.fileCorrupted);
        // The phone, not the file: never reported as a damaged one.
        case ModelFileCheck.notChecked:
          throw const DownloadException(DownloadFailure.notChecked);
      }
    } on DownloadException {
      rethrow;
    } on DioException catch (error) {
      // A stream timeout or a socket error: no usable answer.
      throw DownloadException(switch (error.type) {
        DioExceptionType.connectionTimeout ||
        DioExceptionType.sendTimeout ||
        DioExceptionType.receiveTimeout => DownloadFailure.timeout,
        _ when error.error is FileSystemException => storageFailure(
          error.error! as FileSystemException,
        ),
        _ => DownloadFailure.serverError,
      });
    } on FileSystemException catch (error) {
      throw DownloadException(storageFailure(error));
    } on HttpException {
      throw const DownloadException(DownloadFailure.serverError);
    } on SocketException {
      throw const DownloadException(DownloadFailure.serverError);
    } on Object {
      throw const DownloadException(DownloadFailure.unknown);
    } finally {
      local.cancel('done');
      try {
        await sink?.close();
      } on FileSystemException {
        // The reason of the failure is already being thrown.
      }
    }
  }
}

/// ENOSPC, and EDQUOT of Darwin and Linux.
DownloadFailure storageFailure(FileSystemException error) =>
    const {28, 69, 122}.contains(error.osError?.errorCode)
    ? DownloadFailure.storageFull
    : DownloadFailure.unknown;

@riverpod
ModelDownloader modelDownloader(Ref ref) => ModelDownloader(
  ref.watch(dioProvider),
  ref.watch(modelFileVerifierProvider),
);
