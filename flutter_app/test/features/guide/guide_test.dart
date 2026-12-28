import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_image_store.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/guide/domain/guide.dart';
import 'package:room_planner_ar/features/guide/domain/guide_builder.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_controller.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/part_validator.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_harness.dart';
import '../../support/fake_ar_bridge.dart';
import '../../support/guide_screens.dart';
import '../../support/launch_fixtures.dart';

const sections = 'userGuide_guideMenuSections';
const scans = 'userGuide_scansSectionFollowsScansModeAvailability';
const states = 'userGuide_guideMenuStates';

/// The example of the contract.
Map<String, dynamic> example() =>
    (jsonDecode(File('../contracts/examples/guide.json').readAsStringSync())
            as Map<String, dynamic>)['value']
        as Map<String, dynamic>;

List<String> titles(Iterable<GuideTopic> topics) => [
  for (final topic in topics) topic.title,
];

/// A catalog harness whose launch data has this guide.
CatalogHarness harness({
  List<Map<String, dynamic>>? topics,
  bool online = true,
  AppPlatform platform = AppPlatform.android,
  MemoryLaunchCache? cache,

  /// What the phone answers about AR; the last one stays.
  List<DeviceCapabilityProfile?>? profiles,
}) {
  final h = CatalogHarness(
    online: online,
    platform: platform,
    cache: cache,
    bodies: {
      ...catalogBodies(),
      LaunchPart.guide: jsonBytes({'topics': topics ?? someTopics()}),
    },
    overrides: [assetOriginProvider.overrideWithValue(null)],
  );
  if (profiles != null) h.bridge.profiles = profiles;
  h.container.listen(guideProvider, (_, _) {});
  return h;
}

void main() {
  group('the contract example', () {
    final origin = Uri.parse('https://api.roomplannerar.invalid');
    List<GuideTopic> built(String platform) =>
        buildGuide(example(), platform: platform, apiOrigin: origin);

    test('${sections}_bothSectionsPresent', () {
      expect(titles(built('ios')), [
        'Placing your first model',
        'Saving and restoring a design',
        'Room scan with LiDAR',
      ]);
      expect(
        [for (final t in built('ios')) t.section],
        [GuideSection.designs, GuideSection.designs, GuideSection.scans],
      );
    });

    test('${sections}_topicsForIosOnly', () {
      expect(titles(built('android')), [
        'Placing your first model',
        'Saving and restoring a design',
        'Corner capture',
      ]);
    });
  });

  test('${sections}_orderOfTheBackendNotOfTheArray', () {
    final topics = buildGuide({
      'topics': [
        topicJson(1, 'scans', 'S', position: 0),
        topicJson(2, 'designs', 'C', position: 2),
        topicJson(3, 'designs', 'A', position: 1),
        topicJson(4, 'designs', 'B', position: 1),
        topicJson(5, 'designs', 'D')..remove('position'),
      ],
    }, platform: 'ios');

    expect(titles(topics), ['A', 'B', 'C', 'D', 'S']);
  });

  final invalid = {
    'noTitle': {'title': null},
    'blankTitle': {'title': '  '},
    'unknownSection': {'section': 'tours'},
    'noVideo': {'videoUrl': null},
    'fileVideo': {'videoUrl': 'file:///video.mp4'},
    'contentVideo': {'videoUrl': 'content://media/1'},
    'dataVideo': {'videoUrl': 'data:video/mp4;base64,AA'},
    'plainHttpVideo': {'videoUrl': 'http://files.example/video'},
    'videoOfAnotherHost': {'videoUrl': 'https://other.example/video'},
  };
  for (final MapEntry(key: name, value: change) in invalid.entries) {
    test('${sections}_invalidTopicIsSkipped_$name', () {
      final topics = buildGuide(
        {
          'topics': [
            {...topicJson(1, 'designs', 'Broken'), ...change},
            topicJson(2, 'designs', 'Fine'),
          ],
        },
        platform: 'android',
        apiOrigin: Uri.parse('https://files.example'),
      );

      expect(titles(topics), ['Fine']);
    });
  }

  test('${sections}_freshContentWithOneInvalidTopicReplacesTheCache', () async {
    final cache = MemoryLaunchCache({
      LaunchPart.guide: storedPart(
        jsonBytes({
          'topics': [topicJson(9, 'designs', 'Old')],
        }),
      ),
    });
    final fresh = [
      topicJson(1, 'designs', 'New'),
      {...topicJson(2, 'designs', 'Broken'), 'section': 'tours'},
    ];
    final h = harness(topics: fresh, cache: cache);

    await h.launch();
    await settle();

    final state = h.container.read(guideProvider) as GuideContent;
    expect(titles(state.topics), ['New']);
    expect(jsonDecode(utf8.decode(cache.records[LaunchPart.guide]!.body)), {
      'topics': fresh,
    });
  });

  Future<List<String>> shown(CatalogHarness h) async {
    await h.launch();
    await settle();
    return switch (h.container.read(guideProvider)) {
      GuideContent(:final topics) => titles(topics),
      GuideEmpty() => const [],
      final other => fail('$other'),
    };
  }

  const all = [
    'Creating the First Session',
    'Save, Manage & Export PDF',
    'Model Categories Menu Operations',
  ];

  test('${scans}_iphoneWithLidar', () async {
    final h = harness(platform: AppPlatform.ios);

    expect(await shown(h), all);
  });

  test('${scans}_iphoneWithoutLidar', () async {
    final h = harness(
      platform: AppPlatform.ios,
      profiles: [arProfile(scans: false)],
    );

    expect(await shown(h), all.take(2));
  });

  test('${scans}_iphoneWithoutLidarAndOnlyScanTopics', () async {
    final h = harness(
      topics: [topicJson(1, 'scans', 'Scan')],
      platform: AppPlatform.ios,
      profiles: [arProfile(scans: false)],
    );

    expect(await shown(h), isEmpty);
  });

  test('${scans}_androidWithArCore', () async {
    // Android never asks: every phone the app installs on has the mode.
    final h = harness(profiles: [null]);

    expect(await shown(h), all);
    expect(h.bridge.reads, 0);
  });

  test('${scans}_capabilityProfileCannotBeRead', () async {
    final h = harness(platform: AppPlatform.ios, profiles: [null, arProfile()]);
    expect(await shown(h), all.take(2));

    h.container.invalidate(scansAvailableProvider);
    await settle();

    final state = h.container.read(guideProvider) as GuideContent;
    expect(titles(state.topics), all);
  });

  test('${states}_firstOpenWhileLaunchDataIsLoading', () async {
    final h = harness();
    expect(h.container.read(guideProvider), isA<GuideLoading>());

    await h.launch();

    expect(h.container.read(guideProvider), isA<GuideContent>());
  });

  test('${states}_contentFromCacheOffline', () async {
    final cache = MemoryLaunchCache({
      LaunchPart.guide: storedPart(jsonBytes({'topics': someTopics()})),
    });
    final h = harness(online: false, cache: cache);

    expect(await shown(h), all);
    expect(h.remote.requests, isEmpty);
  });

  test('${states}_emptyGuide', () async {
    final h = harness(topics: []);
    await h.launch();

    expect(h.container.read(guideProvider), isA<GuideEmpty>());
  });

  test('${states}_unavailableOfflineWithoutCacheAndRetry', () async {
    final h = harness(online: false);
    await h.connect(false);
    await h.launch();
    expect(h.container.read(guideProvider), isA<GuideOffline>());

    // Still nothing to ask with: the screen shows the hint.
    expect(h.container.read(guideRetryProvider)(), isFalse);
    expect(h.remote.requests, isEmpty);
  });

  test('${states}_unavailableAfterAServerErrorThenRetrySucceeds', () async {
    final h = harness();
    final bodies = h.remote.bodies;
    final guide = bodies[LaunchPart.guide]!;
    bodies[LaunchPart.guide] = jsonBytes({'topics': 'broken'});
    await h.launch();
    expect(h.container.read(guideProvider), isA<GuideError>());
    final asked = h.remote.count(LaunchPart.menu);

    bodies[LaunchPart.guide] = guide;
    expect(h.container.read(guideRetryProvider)(), isTrue);
    expect(h.container.read(guideProvider), isA<GuideLoading>());
    await until(() => h.container.read(guideProvider) is GuideContent);
    await settle();

    // The operation of the launch data: the fresh parts are not asked again.
    expect(h.remote.count(LaunchPart.guide), 2);
    expect(h.remote.count(LaunchPart.menu), asked);
    expect(h.cache.records, contains(LaunchPart.guide));
  });

  test(
    '${states}_iconNotCachedOfflineLoadsAfterTheConnectionReturns',
    () async {
      final server = await FileServer.start();
      addTearDown(server.close);
      final h = harness();
      server.routes['/known'] = FileServer.body(png);
      server.routes['/unknown'] = FileServer.body(png);
      File? latest(Uri url) => h.container.read(guideIconProvider(url)).value;
      void show(Uri url) =>
          h.container.listen(guideIconProvider(url), (_, _) {});
      final known = server.url('/known');
      final unknown = server.url('/unknown');
      show(known);
      await until(() => latest(known) != null);

      await h.connect(false);
      show(unknown);
      await settle();
      expect(latest(known), isNotNull);
      expect(latest(unknown), isNull);

      await h.connect(true);
      await until(() => latest(unknown) != null);
      expect(server.requests, ['/known', '/unknown']);
    },
  );

  test('${states}_onlyImagesWithinTheLimitsAreStored', () async {
    final server = await FileServer.start();
    addTearDown(server.close);
    final h = harness();
    server.routes['/text'] = FileServer.body(png, type: 'text/html');
    server.routes['/big'] = FileServer.body([
      ...png,
      ...List.filled(maxImageBytes, 0),
    ]);
    final store = CatalogImageStore(h.images, h.dio);

    for (final path in ['/text', '/big', '/missing']) {
      await expectLater(
        store.fetch(server.url(path), needed: () => true),
        throwsA(anything),
        reason: path,
      );
      expect(store.cached(server.url(path)), isNull);
    }
    expect(h.images.listSync(), isEmpty);
  });

  test('${states}_iconsHaveTheirOwnStoreAndLimits', () async {
    expect(maxGuideIconBytes, 512 * 1024);
    expect(maxGuideIconStoreBytes, 4 * 1024 * 1024);
    final server = await FileServer.start();
    addTearDown(server.close);
    final h = CatalogHarness(realStorage: true);
    server.routes['/fits'] = FileServer.body([
      ...png,
      ...List.filled(maxGuideIconBytes - png.length, 0),
    ]);
    server.routes['/big'] = FileServer.body([
      ...png,
      ...List.filled(maxGuideIconBytes - png.length + 1, 0),
    ]);
    final icons = await h.container.read(guideIconStoreProvider.future);

    await icons.fetch(server.url('/fits'), needed: () => true);
    await expectLater(
      icons.fetch(server.url('/big'), needed: () => true),
      throwsA(anything),
    );

    expect(icons.directory.path, '${h.directory.path}/guide_icons');
    expect(icons.maxBytes, maxGuideIconStoreBytes);
    expect(icons.cached(server.url('/fits')), isNotNull);
    expect(icons.cached(server.url('/big')), isNull);

    // The fresh catalog removes what it does not use; the icons are not its.
    final stray = File('${h.directory.path}/images/stray');
    stray.parent.createSync(recursive: true);
    stray.writeAsBytesSync(png);
    await h.container.read(catalogImageStoreProvider.future);
    h.container.listen(launchLoaderProvider, (_, _) {});
    await h.container.read(launchLoaderProvider.notifier).start();
    await until(() => !stray.existsSync());
    expect(icons.cached(server.url('/fits')), isNotNull);
  });

  test('${states}_iconsStoredBeforeTheStartCountToTheLimit', () async {
    final server = await FileServer.start();
    addTearDown(server.close);
    final h = CatalogHarness(realStorage: true);
    final directory = Directory('${h.directory.path}/guide_icons')
      ..createSync(recursive: true);
    final old = File('${directory.path}/old');
    old.openSync(mode: FileMode.write)
      ..truncateSync(maxGuideIconStoreBytes)
      ..closeSync();
    old.setLastModifiedSync(DateTime.utc(2026));
    server.routes['/new'] = FileServer.body(png);

    final icons = await h.container.read(guideIconStoreProvider.future);
    await icons.fetch(server.url('/new'), needed: () => true);

    expect(old.existsSync(), isFalse);
    expect(icons.cached(server.url('/new')), isNotNull);
  });

  test('${states}_catalogPicturesAreNeverEvicted', () async {
    final server = await FileServer.start();
    addTearDown(server.close);
    final h = CatalogHarness(realStorage: true);
    final store = await h.container.read(catalogImageStoreProvider.future);
    expect(store.maxBytes, isNull);
    // More than any limit a cache could reasonably have; sparse on disk.
    final shown = File('${store.directory.path}/shown');
    shown.openSync(mode: FileMode.write)
      ..writeFromSync(png)
      ..truncateSync(200 * 1024 * 1024)
      ..closeSync();
    server.routes['/next'] = FileServer.body(png);
    final next = server.url('/next');
    final file = await store.fetch(next, needed: () => true);
    final written = DateTime.utc(2026);
    file!.setLastModifiedSync(written);

    expect(store.cached(next), isNotNull);

    expect(shown.existsSync(), isTrue);
    // Nor is the time of asking kept: nothing depends on it.
    expect(file.lastModifiedSync().toUtc(), written);
  });

  test('${states}_iconsWaitForTheSharedQueue', () async {
    final server = await FileServer.start();
    addTearDown(server.close);
    final h = CatalogHarness(realStorage: true);
    final gates = [
      for (var i = 0; i < maxImageRequests; i++) Completer<bool>(),
    ];
    for (final (i, gate) in gates.indexed) {
      server.routes['/$i'] = FileServer.gated(png, gate);
      h.container.listen(catalogImageProvider(server.url('/$i')), (_, _) {});
    }
    server.routes['/icon'] = FileServer.body(png);
    await until(() => server.requests.length == maxImageRequests);

    final icon = server.url('/icon');
    h.container.listen(guideIconProvider(icon), (_, _) {});
    await settle();
    expect(server.requests, isNot(contains('/icon')));

    gates.first.complete(true);
    await until(() => h.container.read(guideIconProvider(icon)).value != null);
    for (final gate in gates.skip(1)) {
      gate.complete(true);
    }
  });

  test('${states}_aPositionOutOfRangeOrFractionalDoesNotBreakTheGuide', () {
    final guide = buildGuide({
      'topics': [
        topicJson(1, 'designs', 'None')..remove('position'),
        topicJson(2, 'designs', 'Huge', position: 3000000000),
        topicJson(3, 'designs', 'First', position: 1),
      ],
    }, platform: 'ios');
    expect([for (final t in guide) t.title], ['First', 'Huge', 'None']);

    // A fraction is not an integer of the contract: the launch check refuses
    // the document, and the copy before it stays.
    final check = validatePart(
      LaunchPart.guide,
      jsonBytes({
        'topics': [
          {...topicJson(1, 'designs', 'Half'), 'position': 1.5},
        ],
      }),
    );
    expect(check.isValid, isFalse);
  });

  test('${states}_theLeastRecentlyAskedForIconMakesRoom', () async {
    final server = await FileServer.start();
    addTearDown(server.close);
    final h = harness();
    final store = CatalogImageStore(h.images, h.dio, maxBytes: png.length * 2);
    final urls = [for (var i = 0; i < 3; i++) server.url('/$i')];
    for (var i = 0; i < 3; i++) {
      server.routes['/$i'] = FileServer.body(png);
    }
    for (var i = 0; i < 2; i++) {
      final file = await store.fetch(urls[i], needed: () => true);
      file!.setLastModifiedSync(DateTime.utc(2026, 1, 1 + i));
    }

    // The older of the two is asked for again.
    expect(store.cached(urls[0]), isNotNull);
    await store.fetch(urls[2], needed: () => true);

    expect(store.cached(urls[0]), isNotNull);
    expect(store.cached(urls[1]), isNull);
    expect(store.cached(urls[2]), isNotNull);
  });
}
