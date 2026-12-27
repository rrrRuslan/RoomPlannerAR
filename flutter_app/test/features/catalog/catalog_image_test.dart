import 'dart:async';
import 'dart:io';

import 'package:dio/dio.dart';

import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_image_store.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_harness.dart';
import '../../support/launch_fixtures.dart';

late FileServer server;

/// Watches the picture, as a card on the screen would.
File? Function() show(CatalogHarness h, Uri url) {
  File? latest;
  h.container.listen(
    catalogImageProvider(url),
    (_, next) => latest = next.value,
    fireImmediately: true,
  );
  return () => latest;
}

Uri preview(String path) {
  server.routes[path] = FileServer.body(png);
  return server.url(path);
}

void main() {
  setUp(() async => server = await FileServer.start());
  tearDown(() => server.close());

  test('modelCatalog_categoryModelList_previewsOffline', () async {
    final h = CatalogHarness();
    final known = preview('/known');
    final file = show(h, known);
    await until(() => file() != null);

    final next = CatalogHarness(online: false, directory: h.directory);
    await next.connect(false);
    final stored = show(next, known);
    final unknown = show(next, preview('/unknown'));
    await until(() => stored() != null);
    await settle();

    expect(stored()!.readAsBytesSync(), png);
    expect(unknown(), isNull, reason: 'the placeholder');
    expect(server.requests, ['/known']);
  });

  test('connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_missingPreviewsLoadAfterTheConnectionReturns', () async {
    final h = CatalogHarness();
    final shown = show(h, preview('/shown'));
    await until(() => shown() != null);
    await h.connect(false);
    final missing = show(h, preview('/missing'));
    await settle();

    await h.connect(true);
    await until(() => missing() != null);

    expect(server.requests, ['/shown', '/missing']);
  });

  test('connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_nothingFailedBeforeTheConnectionWasLost', () async {
    final h = CatalogHarness();
    final file = show(h, preview('/a'));
    await until(() => file() != null);

    await h.connect(false);
    await h.connect(true);
    await settle();

    expect(server.requests, ['/a']);
  });

  test('connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_sameDataShownOnSeveralScreens', () async {
    final h = CatalogHarness();
    await h.connect(false);
    final url = preview('/a');
    final first = show(h, url);
    final second = show(h, url);
    await settle();

    await h.connect(true);
    await until(() => first() != null && second() != null);

    expect(server.requests, ['/a']);
  });

  test('connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_connectionRestoredWhileTheAppIsInBackground', () async {
    final h = CatalogHarness();
    await h.connect(false);
    final file = show(h, preview('/a'));
    await settle();
    final binding = TestWidgetsFlutterBinding.instance;
    for (final state in [
      AppLifecycleState.inactive,
      AppLifecycleState.hidden,
      AppLifecycleState.paused,
    ]) {
      binding.handleAppLifecycleStateChanged(state);
    }

    await h.connect(true);
    await settle();
    expect(server.requests, isEmpty);
    for (final state in [
      AppLifecycleState.hidden,
      AppLifecycleState.inactive,
      AppLifecycleState.resumed,
    ]) {
      binding.handleAppLifecycleStateChanged(state);
    }
    await until(() => file() != null);
  });

  test(
    'modelCatalog_categoryModelList_pictureServerErrorStoresNothing',
    () async {
      final h = CatalogHarness();
      server.routes['/broken'] = FileServer.status(500);
      final file = show(h, server.url('/broken'));
      await until(() => server.requests.isNotEmpty);
      await settle();

      expect(file(), isNull);
      expect(h.images.listSync(), isEmpty);
    },
  );

  /// A server that answers slowly and counts the requests it holds at once.
  /// [serve] refuses with the given statuses first.
  ({int Function() peak, void Function(String, List<int>) serve}) counting() {
    var now = 0, peak = 0;
    return (
      peak: () => peak,
      serve: (path, refusals) {
        final left = [...refusals];
        server.routes[path] = (request) async {
          peak = ++now > peak ? now : peak;
          await Future<void>.delayed(const Duration(milliseconds: 30));
          now--;
          if (left.isNotEmpty) {
            request.response.headers.set('retry-after', '1');
            return FileServer.status(left.removeAt(0))(request);
          }
          return FileServer.body(png)(request);
        };
      },
    );
  }

  for (final status in [429, 503]) {
    test(
      'modelCatalog_categoryModelList_29PicturesAtMostSixAtOnceAndOneShownAfter$status',
      () async {
        final h = CatalogHarness();
        final load = counting();
        for (var n = 0; n < 29; n++) {
          load.serve('/$n', [if (n == 3) status]);
        }
        final pictures = [
          for (var n = 0; n < 29; n++) show(h, server.url('/$n')),
        ];

        await until(() => pictures.every((file) => file() != null));

        expect(load.peak(), maxImageRequests);
        expect(server.requests, hasLength(30));
        expect(server.count('/3'), 2);
      },
    );
  }

  test(
    'modelCatalog_categoryModelList_pictureRefusedTwiceStaysAPlaceholder',
    () async {
      final h = CatalogHarness();
      counting().serve('/a', [429, 429, 429]);
      final file = show(h, server.url('/a'));

      await until(() => server.count('/a') == 2);
      await Future<void>.delayed(const Duration(milliseconds: 1300));

      expect(file(), isNull);
      expect(server.count('/a'), 2);
    },
  );

  test(
    'modelCatalog_categoryModelList_pictureNotNeededAnyMoreIsNotRequested',
    () async {
      final h = CatalogHarness();
      final load = counting();
      for (var n = 0; n < 7; n++) {
        load.serve('/$n', []);
      }
      final shown = [for (var n = 0; n < 6; n++) show(h, server.url('/$n'))];
      // Scrolled away while it waits for its turn.
      h.container
          .listen(catalogImageProvider(server.url('/6')), (_, _) {})
          .close();

      await until(() => shown.every((file) => file() != null));
      await settle();

      expect(server.count('/6'), 0);
    },
  );

  test('modelCatalog_categoryModelList_retryAfterIsCappedAtAMinute', () {
    Duration? wait(int status, String? header) => retryAfterOf(
      DioException.badResponse(
        statusCode: status,
        requestOptions: RequestOptions(),
        response: Response(
          requestOptions: RequestOptions(),
          statusCode: status,
          headers: Headers.fromMap({
            if (header != null) 'retry-after': [header],
          }),
        ),
      ),
    );

    expect(wait(429, '30'), const Duration(seconds: 30));
    expect(wait(503, '3600'), maxRetryAfter);
    expect(wait(429, null), const Duration(seconds: 1));
    expect(wait(500, '30'), isNull);
  });

  const list = 'modelCatalog_categoryModelList';

  Future<CatalogImageStore> storeOf(CatalogHarness h) =>
      h.container.read(catalogImageStoreProvider.future);

  test('${list}_onlyPictureSignaturesAreStored', () async {
    expect(isPicture(png), isTrue);
    expect(isPicture([0xFF, 0xD8, 0xFF, 0xE0]), isTrue);
    expect(isPicture('RIFF0000WEBPVP8 '.codeUnits), isTrue);
    expect(isPicture('RIFF0000WAVEfmt '.codeUnits), isFalse);

    final h = CatalogHarness();
    server.routes['/page'] = FileServer.body('<html>'.codeUnits);
    final file = show(h, server.url('/page'));
    await until(() => server.requests.isNotEmpty);
    await settle();

    expect(file(), isNull);
    expect(h.images.listSync(), isEmpty);
  });

  test('${list}_damagedCopyIsLoadedAgain', () async {
    final h = CatalogHarness();
    final url = preview('/a');
    File('${h.images.path}/${CatalogImageStore.keyOf(url)}')
        .writeAsBytesSync([0, 0, 0]);

    final file = show(h, url);
    await until(() => file() != null);

    expect(file()!.readAsBytesSync(), png);
    expect(server.requests, ['/a']);
  });

  /// Takes every slot of the queue until the returned gate is completed.
  (Completer<void>, List<Future<File?>>) occupy(CatalogImageStore store) {
    final gate = Completer<void>();
    final busy = [
      for (var n = 0; n < maxImageRequests; n++)
        () {
          server.routes['/$n'] = (request) async {
            await gate.future;
            await FileServer.body(png)(request);
          };
          return store.fetch(server.url('/$n'), needed: () => true);
        }(),
    ];
    return (gate, busy);
  }

  test('${list}_sameUrlIsRequestedOnce', () async {
    final h = CatalogHarness();
    final store = await storeOf(h);
    final (gate, busy) = occupy(store);
    final url = preview('/a');

    // The first asker is gone by the time its turn comes, the second is not.
    final both = [
      store.fetch(url, needed: () => false),
      store.fetch(url, needed: () => true),
    ];
    gate.complete();
    final files = await Future.wait(both);
    await Future.wait(busy);

    expect(files.first?.path, files.last?.path);
    expect(files.last, isNotNull);
    expect(server.count('/a'), 1);
  });

  test('${list}_copyStoredWhileWaitingIsNotRequested', () async {
    final h = CatalogHarness();
    final store = await storeOf(h);
    final (gate, busy) = occupy(store);
    final waiting = store.fetch(preview('/last'), needed: () => true);
    File('${h.images.path}/${CatalogImageStore.keyOf(server.url('/last'))}')
        .writeAsBytesSync(png);
    gate.complete();
    await Future.wait([...busy, waiting]);

    expect(server.count('/last'), 0);
  });

  test('${list}_cleanUpWithoutTheDirectory', () async {
    final gone = Directory('${Directory.systemTemp.path}/no-such-catalog');

    await CatalogImageStore(gone, Dio()).cleanUp();
  });

  for (final (name, fresh) in [('freshData', true), ('cachedData', false)]) {
    test('${list}_unusedPicturesAndLaunchDataIs_$name', () async {
      final h = CatalogHarness(
        realStorage: true,
        online: fresh,
        cache: MemoryLaunchCache({
          for (final entry in catalogBodies().entries)
            entry.key: storedPart(entry.value),
        }),
      );
      await h.launch();
      final images = Directory('${h.directory.path}/images')..createSync();
      File at(String url) =>
          File('${images.path}/${CatalogImageStore.keyOf(Uri.parse(url))}')
            ..writeAsBytesSync(png);
      final used = at('https://files.example/preview/101');
      final unused = at('https://files.example/preview/999');

      h.container.listen(catalogImageStoreProvider, (_, _) {});
      await storeOf(h);

      expect(used.existsSync(), isTrue);
      expect(unused.existsSync(), !fresh);
    });
  }
}
