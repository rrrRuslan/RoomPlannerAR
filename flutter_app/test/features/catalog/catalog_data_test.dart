import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog_builder.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_controller.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_controller.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';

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
    final provider = categoryControllerProvider(chairs, kitchen);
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
      h.container.read(categoryControllerProvider(islands, kitchen)),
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
}
