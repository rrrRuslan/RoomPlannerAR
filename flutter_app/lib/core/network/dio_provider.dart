import 'package:dio/dio.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'dio_provider.g.dart';

/// Backend base URL; override with `--dart-define=API_BASE_URL=...`.
/// The default works for the iOS simulator; on the Android emulator use
/// `http://10.0.2.2:8080` (cleartext is for local development only, ADR-010).
const apiBaseUrl = String.fromEnvironment(
  'API_BASE_URL',
  defaultValue: 'http://localhost:8080',
);

/// The only place a [Dio] is created. Repositories in `features/*/data`
/// depend on this (through the generated `api_client`); providers and widgets
/// must not use it directly.
@Riverpod(keepAlive: true)
Dio dio(Ref ref) {
  return Dio(
    BaseOptions(
      baseUrl: apiBaseUrl,
      connectTimeout: const Duration(seconds: 10),
      receiveTimeout: const Duration(seconds: 20),
    ),
  );
}
