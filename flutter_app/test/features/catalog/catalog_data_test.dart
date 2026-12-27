import 'dart:io';

import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog_builder.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_controller.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_controller.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_harness.dart';
import '../../support/launch_fixtures.dart';

CatalogState catalogOf(CatalogHarness h) => h.container.read(catalogProvider);

Catalog contentOf(CatalogHarness h) => (catalogOf(h) as CatalogContent).catalog;

/// Keeps the derived providers alive, as the screen would.
List<CatalogState> watch(CatalogHarness h) {
  final seen = <CatalogState>[];
  h.container.listen(
    catalogProvider,
    (_, next) => seen.add(next),
    fireImmediately: true,
  );
  h.container.listen(roomSelectionProvider, (_, _) {});
  return seen;
}

String? selected(CatalogHarness h) => h.container.read(roomSelectionProvider);

MemoryLaunchCache warmCache() => MemoryLaunchCache({
  for (final entry in catalogBodies().entries)
    entry.key: storedPart(entry.value),
});

void main() {
  test(
    'modelCatalog_catalogContentComesFromLaunchData_catalogOpenedWithFreshData',
    () async {
      final h = CatalogHarness();
      await h.launch();
      final requests = h.remote.requests.length;

      final seen = watch(h);

      expect(seen.single, isA<CatalogContent>());
      expect(h.remote.requests.length, requests, reason: 'no own requests');
      expect(contentOf(h).rooms.map((r) => r.name), [
        'Kitchen',
        'Bedroom',
        'Home office',
      ], reason: 'active rooms first, data order inside');
    },
  );

  test('modelCatalog_catalogContentComesFromLaunchData_catalogOpenedOfflineWithCachedData', () async {
    final h = CatalogHarness(online: false, cache: warmCache());
    await h.launch();
    watch(h);

    expect(catalogOf(h), isA<CatalogContent>());
  });

  test('modelCatalog_catalogContentComesFromLaunchData_refreshedDataArrivesWhileTheCatalogIsOpen', () async {
    final h = CatalogHarness(online: false, cache: warmCache());
    h.remote.bodies[LaunchPart.models] = jsonBytes(
      modelsJson(
        models: [
          modelJson(101, chairs, tags: [tKitchen]),
          modelJson(104, chairs, tags: [tKitchen]),
        ],
      ),
    );
    await h.launch();
    watch(h);
    await until(() => selected(h) != null);
    h.container.read(roomSelectionProvider.notifier).select(bedroom);
    final provider = categoryControllerProvider(h.opening(chairs, kitchen));
    h.container.listen(provider, (_, _) {});
    CategoryOpen open() => h.container.read(provider) as CategoryOpen;
    expect(open().models.map((m) => m.id), [id(101)]);
    h.container.read(provider.notifier).openFilter();

    await h.connect(true); // the loader retries by itself
    await until(() => open().models.length == 2, 'new data');

    expect(selected(h), bedroom);
    expect(open().groups.single.tagIds, {tKitchen});
    expect(open().draft!.selected, {tKitchen});
    expect(open().draftCount, 2);
  });

  test('modelCatalog_catalogItemsWithoutRequiredDataAreHidden_itemsWithoutANameOrPlatformFileAreHidden', () async {
    final noName = modelJson(1, chairs, name: ' ');
    final noFile = modelJson(2, chairs)..['files'] = <String, dynamic>{};
    final badSha = modelJson(3, chairs)
      ..['files'] = {'android': fileJson('a.glb', sha: 'ZZ')};
    final http = modelJson(4, chairs)
      ..['files'] = {
        'android': fileJson('a.glb')..['url'] = 'http://files.example/a',
      };
    final noSurface = modelJson(5, chairs)..['placement'] = {'surface': 'x'};
    final wall = modelJson(6, chairs)
      ..['placement'] = {'surface': 'wall', 'canHoldItems': true};
    final catalog = buildCatalog(
      menu: menuJson(
        rooms: [
          {'id': hallway, 'active': true},
          roomJson(kitchen, 'Kitchen', categories: [chairs]),
        ],
      ),
      models: modelsJson(
        models: [noName, noFile, badSha, http, noSurface, wall],
      ),
      tags: {
        'tagTypes': [
          {'id': material},
          {'id': color, 'name': 'Color'},
        ],
        'tags': [
          {'id': tWood, 'typeId': material, 'name': 'wood'},
          {'id': tBlack, 'typeId': color},
        ],
      },
      format: ModelFormat.glb,
    );

    expect(catalog.models.map((m) => m.id), [id(6)]);
    expect(catalog.models.single.canHoldItems, isFalse, reason: 'floor only');
    expect(catalog.rooms.map((r) => r.id), [kitchen]);
    expect(catalog.tagTypes, isEmpty, reason: 'no shown type with a tag');
  });

  for (final (platform, name, format, path) in [
    (
      AppPlatform.ios,
      'iosClientGetsAnIosModelFile',
      ModelFormat.usdz,
      '/ios/101.usdz',
    ),
    (
      AppPlatform.android,
      'androidClientGetsAnAndroidModelFile',
      ModelFormat.glb,
      '/android/101.glb',
    ),
  ]) {
    test(
      'modelCatalog_catalogItemsWithoutRequiredDataAreHidden_$name',
      () async {
        final h = CatalogHarness(platform: platform);
        await h.launch();
        watch(h);

        final file = contentOf(h).models.first.file;
        expect(file.format, format);
        expect(file.url.path, path);
      },
    );
  }

  test('modelCatalog_catalogAvailabilityStates_catalogOpenedAfterContinueWithoutDataOffline', () async {
    final h = CatalogHarness(online: false);
    await h.launch();
    watch(h);

    expect(catalogOf(h), const CatalogState.offline());
    expect(h.container.read(catalogRetryProvider)(), isFalse);
    expect(catalogOf(h), const CatalogState.offline());
  });

  test(
    'modelCatalog_catalogAvailabilityStates_catalogOpenedAfterAServerError',
    () async {
      final h = CatalogHarness();
      h.remote.responder = (_, _) async => const RemoteStatus(500);
      await h.launch();
      final seen = watch(h);
      expect(seen.last, const CatalogState.error());

      h.remote.responder = null;
      expect(h.container.read(catalogRetryProvider)(), isTrue);
      await until(() => catalogOf(h) is CatalogContent);

      expect(seen.map((s) => s.runtimeType.toString()), [
        contains('Error'),
        contains('Loading'),
        contains('Content'),
      ]);
    },
  );

  test('modelCatalog_catalogAvailabilityStates_validEmptyCatalog', () async {
    final h = CatalogHarness(
      bodies: catalogBodies(models: modelsJson(models: [])),
    );
    await h.launch();
    watch(h);

    expect(catalogOf(h), const CatalogState.empty());
  });

  test('modelCatalog_roomSelection_switchRoom', () async {
    final h = CatalogHarness();
    await h.launch();
    watch(h);
    await until(() => selected(h) == kitchen);

    h.container.read(roomSelectionProvider.notifier).select(bedroom);

    expect(contentOf(h).room(selected(h))!.categories.map((c) => c.name), [
      'Chairs',
    ]);
  });

  test(
    'modelCatalog_roomSelection_selectedRoomIsRestoredAfterRelaunch',
    () async {
      final h = CatalogHarness(storedRoom: bedroom);
      await h.launch();
      watch(h);
      await until(() => selected(h) != null);
      expect(selected(h), bedroom);

      h.container.read(roomSelectionProvider.notifier).select(kitchen);
      expect(h.room.value, kitchen);
    },
  );

  for (final (name, remembered) in [('gone', hallway), ('inactive', office)]) {
    test(
      'modelCatalog_roomSelection_rememberedRoomIsNoLongerAvailable_$name',
      () async {
        final h = CatalogHarness(storedRoom: remembered);
        await h.launch();
        watch(h);
        await until(() => selected(h) != null);

        expect(selected(h), kitchen);
      },
    );
  }

  test('modelCatalog_unavailableRoomsAndCategoriesAreShownAsComingSoon_tapOnAnInactiveCategory', () async {
    final h = CatalogHarness();
    await h.launch();
    watch(h);

    expect(contentOf(h).openCategory(islands), isNull);
    expect(
      contentOf(h).room(kitchen)!.categories[1],
      isA<CatalogCategory>()
          .having((c) => c.name, 'name', 'Islands')
          .having((c) => c.available, 'available', false),
    );
    expect(
      h.container.read(categoryControllerProvider(h.opening(islands, kitchen))),
      const CategoryState.closed(),
    );
  });

  test('modelCatalog_unavailableRoomsAndCategoriesAreShownAsComingSoon_tapOnAnInactiveRoom', () async {
    final h = CatalogHarness();
    await h.launch();
    watch(h);
    await until(() => selected(h) == kitchen);

    h.container.read(roomSelectionProvider.notifier).select(office);

    expect(selected(h), kitchen);
    expect(h.room.value, isNull);
    expect(contentOf(h).room(office)!.active, isFalse);
  });

  test('modelCatalog_unavailableRoomsAndCategoriesAreShownAsComingSoon_activeCategoryWithoutModels', () async {
    final h = CatalogHarness();
    await h.launch();
    watch(h);

    final category = contentOf(h).room(kitchen)!.categories[2];
    expect(category.name, 'Shelves');
    expect(category.available, isFalse);
  });

  // connectivity

  test('connectivity_previouslyLoadedDataStaysAvailableOffline_launchOfflineWithStoredData', () async {
    final h = CatalogHarness(online: false, cache: warmCache());
    await h.launch();
    watch(h);

    expect(contentOf(h).models, hasLength(8));
  });

  test('connectivity_previouslyLoadedDataStaysAvailableOffline_firstLaunchOfflineWithoutStoredData', () async {
    final h = CatalogHarness(online: false);
    await h.launch();
    watch(h);

    expect(catalogOf(h), const CatalogState.offline());
  });

  for (final (name, answer) in <(String, RemoteResult)>[
    ('refreshFailsWhileStoredDataIsShown', const RemoteNetworkError()),
    (
      'invalidResponseDoesNotReplaceStoredData',
      RemoteOk(jsonBytes('<html>sign in</html>'), null),
    ),
  ]) {
    test(
      'connectivity_previouslyLoadedDataStaysAvailableOffline_$name',
      () async {
        final h = CatalogHarness(cache: warmCache());
        h.remote.responder = (_, _) async => answer;
        watch(h);
        await h.launch();

        expect(contentOf(h).models, hasLength(8));
        expect(h.cache.writes, 0);
      },
    );
  }

  test('connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_catalogLoadsAfterTheConnectionReturns', () async {
    final h = CatalogHarness(online: false);
    await h.launch();
    watch(h);

    await h.connect(true);
    await until(() => catalogOf(h) is CatalogContent);
  });

  test('connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_retryAfterRestoreFails', () async {
    final h = CatalogHarness(online: false);
    h.remote.responder = (_, _) async => const RemoteStatus(503);
    await h.launch();
    watch(h);

    await h.connect(true);
    await until(() => catalogOf(h) is CatalogError);
    final requests = h.remote.requests.length;
    await settle();

    expect(h.remote.requests.length, requests, reason: 'no loop');
  });

  const roomSelection = 'modelCatalog_roomSelection';

  test('${roomSelection}_replacementStaysForTheSession', () async {
    final h = CatalogHarness(
      online: false,
      cache: warmCache(),
      storedRoom: hallway,
    );
    h.remote.bodies[LaunchPart.menu] = jsonBytes(
      menuJson(
        rooms: [
          roomJson(kitchen, 'Kitchen', categories: [chairs]),
          roomJson(hallway, 'Hallway', categories: [chairs]),
        ],
      ),
    );
    await h.launch();
    watch(h);
    await until(() => selected(h) == kitchen);

    await h.connect(true);
    await until(() => contentOf(h).room(hallway) != null, 'new data');

    expect(selected(h), kitchen);
    expect(h.room.value, hallway, reason: 'the replacement is not stored');
  });

  testWidgets('${roomSelection}_newDataReadWhileWidgetsBuild', (tester) async {
    late CatalogHarness h;
    await tester.runAsync(() async {
      h = CatalogHarness(storedRoom: bedroom);
      h.remote.responder = (_, _) async => const RemoteStatus(500);
      await h.launch();
    });
    Widget app(Widget child) =>
        UncontrolledProviderScope(container: h.container, child: child);
    final screen = Consumer(
      builder: (context, ref, _) {
        ref.watch(catalogProvider);
        ref.watch(roomSelectionProvider);
        return const SizedBox();
      },
    );
    await tester.pumpWidget(app(screen));
    await tester.pumpAndSettle();
    await tester.pumpWidget(app(const SizedBox()));
    await tester.pumpAndSettle();
    h.remote.responder = null;
    await tester.runAsync(
      () => h.container.read(launchLoaderProvider.notifier).retry(),
    );

    await tester.pumpWidget(app(screen));
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    expect(h.container.read(roomSelectionProvider), bedroom);
  });

  test('${roomSelection}_storedOnTheDisk', () async {
    final first = CatalogHarness(realStorage: true);
    await first.launch();
    watch(first);
    await until(() => selected(first) == kitchen);
    first.container.read(roomSelectionProvider.notifier).select(bedroom);
    final file = File('${first.directory.path}/catalog-room');
    await until(() => file.existsSync());

    final next = CatalogHarness(realStorage: true, directory: first.directory);
    await next.launch();
    watch(next);
    await until(() => selected(next) != null);

    expect(selected(next), bedroom);
  });

  const hidden = 'modelCatalog_catalogItemsWithoutRequiredDataAreHidden';

  test('${hidden}_fileOfAnotherHost', () {
    Catalog build(String url) => buildCatalog(
      menu: menuJson(),
      models: modelsJson(
        models: [
          modelJson(1, chairs)
            ..['previewUrl'] = url
            ..['files'] = {'android': fileJson('a.glb')..['url'] = url},
        ],
      ),
      tags: null,
      format: ModelFormat.glb,
      apiOrigin: Uri.parse('https://api.example'),
    );

    expect(build('https://API.example:443/a').models, hasLength(1));
    for (final url in [
      'https://files.example/a',
      'https://api.example:8443/a',
      'https://api.example@files.example/a',
    ]) {
      expect(build(url).models, isEmpty, reason: url);
    }
  });

  test('${hidden}_duplicatesAndLetterCaseOfIds', () {
    const upper = 'ABCDEF00-0000-4000-8000-000000000001';
    final catalog = buildCatalog(
      menu: {
        'rooms': [
          roomJson(upper, 'First', categories: [upper]),
          roomJson(upper.toLowerCase(), 'Second'),
        ],
        'categories': [
          {'id': upper, 'name': 'One', 'active': true},
          {'id': upper.toLowerCase(), 'name': 'Two', 'active': true},
        ],
      },
      models: modelsJson(
        models: [
          modelJson(1, upper, name: 'Kept'),
          modelJson(1, upper.toLowerCase(), name: 'Dropped'),
        ],
      ),
      tags: {
        'tagTypes': [
          {'id': material, 'name': 'Material'},
          {'id': material, 'name': 'Again'},
        ],
        'tags': [
          {'id': upper, 'typeId': material, 'name': 'wood'},
          {'id': upper.toLowerCase(), 'typeId': material, 'name': 'oak'},
        ],
      },
      format: ModelFormat.glb,
    );

    expect(catalog.rooms.map((r) => r.name), ['First']);
    expect(catalog.rooms.single.categories.map((c) => c.name), ['One']);
    expect(catalog.rooms.single.categories.single.available, isTrue);
    expect(catalog.models.map((m) => m.name), ['Kept']);
    expect(catalog.tagTypes.map((t) => t.name), ['Material']);
    expect(catalog.tagTypes.single.tags.single.id, upper.toLowerCase());
  });

  test('modelCatalog_catalogAvailabilityStates_modelsNoRoomLeadsTo', () async {
    final h = CatalogHarness(
      bodies: catalogBodies(models: modelsJson(models: [modelJson(1, id(99))])),
    );
    await h.launch();
    watch(h);

    expect(catalogOf(h), const CatalogState.empty());
  });

  test(
    'modelCatalog_catalogContentComesFromLaunchData_dataWithoutTags',
    () async {
      final h = CatalogHarness(
        cache: MemoryLaunchCache({
          for (final entry in catalogBodies().entries)
            if (entry.key != LaunchPart.tags)
              entry.key: storedPart(entry.value),
        }),
        online: false,
      );
      await h.launch();
      watch(h);
      final provider = categoryControllerProvider(h.opening(chairs));
      h.container.listen(provider, (_, _) {});
      final open = h.container.read(provider) as CategoryOpen;

      expect(contentOf(h).tagTypes, isEmpty);
      expect(open.models, hasLength(2));
      expect(open.groups, isEmpty);
    },
  );

  test('${hidden}_originOfFileUrls', () {
    Uri? of(String base, {bool debug = false}) =>
        assetOriginOf(base, debug: debug);

    expect(of('https://api.example')!.host, 'api.example');
    expect(of('https://api.example', debug: true)!.port, 443);
    expect(of('http://localhost:8080', debug: true), isNull);
    expect(of('http://localhost:8080')!.port, 8080);
  });
}
