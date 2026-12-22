import 'dart:async';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/part_validator.dart';

/// Outcome of one request of one part.
sealed class RemoteResult {
  const RemoteResult();
}

/// 200 with a body within the limit.
final class RemoteOk extends RemoteResult {
  const RemoteOk(this.body, this.etag);
  final Uint8List body;
  final String? etag;
}

final class RemoteNotModified extends RemoteResult {
  const RemoteNotModified();
}

/// Any other HTTP status (429, 5xx, 3xx, ...). The body is never read.
final class RemoteStatus extends RemoteResult {
  const RemoteStatus(this.status, {this.retryAfter});
  final int status;

  /// Only for diagnostics: `Retry-After` does not change behaviour (A4).
  final String? retryAfter;
}

final class RemoteOversize extends RemoteResult {
  const RemoteOversize();
}

/// No complete HTTP response: DNS, TLS, reset, cut body.
final class RemoteNetworkError extends RemoteResult {
  const RemoteNetworkError();
}

final class RemoteCancelled extends RemoteResult {
  const RemoteCancelled();
}

abstract interface class LaunchRemote {
  /// One request. Never throws; never retries or follows redirects.
  ///
  /// [cancelToken] is the token of one attempt: the call only listens to it
  /// for the length of the request, and a new attempt brings a new token, so
  /// listeners do not pile up on a long-lived token.
  Future<RemoteResult> fetch(
    LaunchPart part, {
    String? etag,
    required CancelToken cancelToken,
  });
}

/// Reads the raw body (the cache keeps it byte for byte and the validator
/// applies the same rules to network and cached bodies), counts bytes while
/// streaming and gives up on the first byte over the limit.
class DioLaunchRemote implements LaunchRemote {
  const DioLaunchRemote(this._dio);

  final Dio _dio;

  @override
  Future<RemoteResult> fetch(
    LaunchPart part, {
    String? etag,
    required CancelToken cancelToken,
  }) async {
    // Own token: dropping this response must not cancel the other parts.
    final local = CancelToken();
    unawaited(cancelToken.whenCancel.then((e) => local.cancel(e.error)));
    try {
      final response = await _dio.get<ResponseBody>(
        part.path,
        cancelToken: local,
        options: Options(
          responseType: ResponseType.stream,
          followRedirects: false,
          validateStatus: (_) => true,
          headers: {'Accept': 'application/json', 'If-None-Match': ?etag},
        ),
      );
      final body = response.data!;
      final status = response.statusCode ?? 0;
      if (status == 304) {
        local.cancel('discarded');
        return const RemoteNotModified();
      }
      if (status != 200) {
        // The body (Problem Details) is not read: the decision is the status.
        local.cancel('discarded');
        return RemoteStatus(
          status,
          retryAfter: response.headers.value('retry-after'),
        );
      }
      final encoded = response.headers.value('content-encoding');
      final declared = int.tryParse(
        response.headers.value(Headers.contentLengthHeader) ?? '',
      );
      if ((encoded == null || encoded == 'identity') &&
          declared != null &&
          declared > maxPartBytes) {
        local.cancel('discarded');
        return const RemoteOversize();
      }
      final out = BytesBuilder(copy: false);
      await for (final chunk in body.stream) {
        out.add(chunk);
        if (out.length > maxPartBytes) {
          local.cancel('oversize'); // drops the connection
          return const RemoteOversize();
        }
      }
      return RemoteOk(out.takeBytes(), response.headers.value('etag'));
    } on DioException catch (error) {
      return error.type == DioExceptionType.cancel
          ? const RemoteCancelled()
          : const RemoteNetworkError();
    } on Object {
      return const RemoteNetworkError();
    }
  }
}
