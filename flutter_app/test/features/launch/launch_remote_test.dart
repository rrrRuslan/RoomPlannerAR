import 'dart:async';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/part_validator.dart';

class _Adapter implements HttpClientAdapter {
  _Adapter(this.handler);

  final Future<ResponseBody> Function(RequestOptions options) handler;
  final seen = <RequestOptions>[];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) {
    seen.add(options);
    return handler(options);
  }

  @override
  void close({bool force = false}) {}
}

ResponseBody _body(
  Stream<Uint8List> stream,
  int status, {
  Map<String, List<String>> headers = const {},
}) => ResponseBody(stream, status, headers: headers);

Future<RemoteResult> _fetch(_Adapter adapter, {String? etag}) {
  final dio = Dio(BaseOptions(baseUrl: 'https://api.example.test'))
    ..httpClientAdapter = adapter;
  return DioLaunchRemote(dio)
      .fetch(LaunchPart.guide, etag: etag, cancelToken: CancelToken());
}

void main() {
  test(
    'appLaunch_launchDataIsLoadedOncePerColdStart_okReturnsRawBodyAndEtag',
    () async {
      final adapter = _Adapter(
        (_) async => _body(
          Stream.value(Uint8List.fromList([1, 2, 3])),
          200,
          headers: {
            'etag': ['"e1"'],
          },
        ),
      );
      final result = await _fetch(adapter, etag: '"old"') as RemoteOk;
      expect(result.body, [1, 2, 3]);
      expect(result.etag, '"e1"');
      final request = adapter.seen.single;
      expect(request.path, '/api/v1/guide');
      expect(request.headers['If-None-Match'], '"old"');
      expect(request.followRedirects, isFalse);
    },
  );

  test(
    'appLaunch_launchDataIsLoadedOncePerColdStart_noEtagSendsNoIfNoneMatch',
    () async {
      final adapter = _Adapter((_) async => _body(const Stream.empty(), 304));
      expect(await _fetch(adapter), isA<RemoteNotModified>());
      expect(adapter.seen.single.headers.containsKey('If-None-Match'), isFalse);
    },
  );

  test('appLaunch_launchDataIsLoadedOncePerColdStart_statusIsReportedWithoutReadingTheBody', () async {
    final adapter = _Adapter(
      (_) async => _body(
        Stream.value(Uint8List.fromList([1])),
        429,
        headers: {
          'retry-after': ['30'],
        },
      ),
    );
    final result = await _fetch(adapter) as RemoteStatus;
    expect(result.status, 429);
    expect(result.retryAfter, '30');
  });

  test(
    'appLaunch_launchDataPartsAreValidatedIndependently_redirectIsNotFollowed',
    () async {
      final adapter = _Adapter(
        (_) async => _body(
          const Stream.empty(),
          302,
          headers: {
            'location': ['https://evil.test/'],
          },
        ),
      );
      final result = await _fetch(adapter) as RemoteStatus;
      expect(result.status, 302);
      expect(adapter.seen, hasLength(1));
    },
  );

  test('appLaunch_launchDataPartsAreValidatedIndependently_declaredLengthOverLimitIsNotRead', () async {
    final adapter = _Adapter(
      (_) async => _body(
        Stream.value(Uint8List(1)),
        200,
        headers: {
          'content-length': ['${maxPartBytes + 1}'],
        },
      ),
    );
    expect(await _fetch(adapter), isA<RemoteOversize>());
    // The connection is dropped without reading the body.
    expect(adapter.seen.single.cancelToken!.isCancelled, isTrue);
  });

  test('appLaunch_launchDataPartsAreValidatedIndependently_streamOverLimitIsOversize', () async {
    final adapter = _Adapter(
      (_) async => _body(
        Stream.fromIterable([
          for (var i = 0; i < 8; i++) Uint8List(maxPartBytes ~/ 4),
        ]),
        200,
      ),
    );
    expect(await _fetch(adapter), isA<RemoteOversize>());
  });

  test('appLaunch_launchDataPartsAreValidatedIndependently_exactlyTheLimitIsAccepted', () async {
    final adapter = _Adapter(
      (_) async => _body(Stream.value(Uint8List(maxPartBytes)), 200),
    );
    expect(await _fetch(adapter), isA<RemoteOk>());
  });

  test('appLaunch_launchDataIsLoadedOncePerColdStart_connectionFailureIsANetworkError', () async {
    final adapter = _Adapter(
      (options) async => throw DioException.connectionError(
        requestOptions: options,
        reason: 'x',
      ),
    );
    expect(await _fetch(adapter), isA<RemoteNetworkError>());
  });

  test(
    'appLaunch_launchDataIsLoadedOncePerColdStart_cancelIsReportedAsCancelled',
    () async {
      final token = CancelToken();
      final dio = Dio(BaseOptions(baseUrl: 'https://api.example.test'))
        ..httpClientAdapter = _Adapter((options) async {
          token.cancel();
          throw DioException.requestCancelled(
            requestOptions: options,
            reason: 'cancelled',
          );
        });
      final result = await DioLaunchRemote(dio)
          .fetch(LaunchPart.menu, cancelToken: token);
      expect(result, isA<RemoteCancelled>());
    },
  );
}
