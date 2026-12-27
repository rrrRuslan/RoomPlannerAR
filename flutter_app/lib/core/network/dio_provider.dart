import 'dart:io';

import 'package:dio/dio.dart';
import 'package:dio/io.dart';
import 'package:flutter/foundation.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/network/dev_ca.dart';

part 'dio_provider.g.dart';

/// Backend base URL; set with `--dart-define=API_BASE_URL=...`.
/// Only debug builds have a default (iOS simulator; on the Android emulator
/// use `http://10.0.2.2:8080`). Cleartext is for local development only
/// (ADR-010); a release build without the define fails fast.
const apiBaseUrl = String.fromEnvironment(
  'API_BASE_URL',
  defaultValue: kDebugMode ? 'http://localhost:8080' : '',
);

/// The only place a [Dio] is created. Repositories in `features/*/data`
/// depend on this; providers and widgets must not use it directly. The launch
/// data uses it without the generated `api_client` (raw body, ETag and a size
/// limit while reading are needed, which the generated API classes hide).
@Riverpod(keepAlive: true)
Dio dio(Ref ref) {
  if (apiBaseUrl.isEmpty) {
    throw StateError(
      'API_BASE_URL is not set (--dart-define=API_BASE_URL=...)',
    );
  }
  return createDio(apiBaseUrl, devCa: devCaBase64);
}

/// [devCa] as in [devSecurityContext]; ignored by release builds.
Dio createDio(String baseUrl, {String devCa = ''}) {
  final dio = Dio(
    BaseOptions(
      baseUrl: baseUrl,
      connectTimeout: const Duration(seconds: 10),
      receiveTimeout: const Duration(seconds: 20),
    ),
  );
  final context = devSecurityContext(devCa);
  if (context != null) {
    dio.httpClientAdapter = IOHttpClientAdapter(
      // The idle timeout of the client Dio makes by itself.
      createHttpClient: () =>
          HttpClient(context: context)
            ..idleTimeout = const Duration(seconds: 3),
    );
  }
  return dio;
}
