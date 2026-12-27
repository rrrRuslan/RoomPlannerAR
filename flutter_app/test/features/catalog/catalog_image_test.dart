import 'dart:io';

import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_image_store.dart';

import '../../support/catalog_harness.dart';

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
  server.routes[path] = FileServer.body([1, 2, 3]);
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

    expect(stored()!.readAsBytesSync(), [1, 2, 3]);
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
}
