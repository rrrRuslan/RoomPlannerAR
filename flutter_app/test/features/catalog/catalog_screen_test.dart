import 'dart:io';

import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_screen.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_screen.dart';
import 'package:room_planner_ar/features/catalog/presentation/model_card.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_screens.dart';

/// "Sofas" with [count] models of the kitchen.
Map<String, dynamic> manySofas(int count) => modelsJson(
  models: [
    for (var i = 0; i < count; i++) modelJson(300 + i, sofas, tags: [tKitchen]),
  ],
);

Future<void> back(WidgetTester tester) async {
  await tester.binding.handlePopRoute();
  await settleScreens(tester);
}

void main() {
  testWidgets(
    'modelCatalog_catalogContentComesFromLaunchData_freshDataShowsAtOnce',
    (tester) async {
      final screens = CatalogScreens();
      await screens.pump(tester);

      expect(find.text('Catalog'), findsOneWidget);
      expect(find.text('Kitchen'), findsOneWidget);
      expect(find.text('Chairs'), findsOneWidget);
      expect(find.bySemanticsLabel('Loading'), findsNothing);
    },
  );

  testWidgets(
    'modelCatalog_catalogContentComesFromLaunchData_newDataKeepsFilterAndScroll',
    (tester) async {
      final screens = CatalogScreens(
        state: CatalogState.content(testCatalog(models: manySofas(40))),
      );
      await screens.pump(tester);
      await screens.open(tester, 'Sofas');
      await tester.drag(find.byType(CustomScrollView), const Offset(0, -600));
      await settleScreens(tester);
      final scroll = tester.state<ScrollableState>(
        find.descendant(
          of: find.byType(CustomScrollView),
          matching: find.byType(Scrollable),
        ),
      );
      final offset = scroll.position.pixels;

      screens.setCatalog(
        CatalogState.content(testCatalog(models: manySofas(41))),
      );
      await settleScreens(tester);

      expect(scroll.position.pixels, offset);
      expect(find.bySemanticsLabel('Loading'), findsNothing);
      expect(find.bySemanticsLabel('Remove Room filter, kitchen'), findsOne);
    },
  );

  testWidgets(
    'modelCatalog_catalogContentComesFromLaunchData_goneCategoryReturnsToCatalog',
    (tester) async {
      final screens = CatalogScreens();
      await screens.pump(tester);
      await screens.open(tester, 'Sofas');

      screens.setCatalog(
        CatalogState.content(testCatalog(models: manySofas(0))),
      );
      await settleScreens(tester);

      expect(find.byType(CategoryScreen), findsNothing);
      expect(find.byType(CatalogScreen), findsOneWidget);
      expect(screens.downloads.closed.toSet(), hasLength(1));
    },
  );

  testWidgets(
    'modelCatalog_catalogAvailabilityStates_offlineWithoutDataKeepsRetry',
    (tester) async {
      final screens = CatalogScreens(
        state: const CatalogState.offline(),
        online: false,
      );
      await screens.pump(tester);
      expect(find.text('No internet connection'), findsOneWidget);

      await tester.tap(find.text('Retry'));
      await settleScreens(tester);
      expect(screens.retries, 1);
      expect(
        find.text(
          'Still no internet connection. Check your connection and try again.',
        ),
        findsOneWidget,
      );
      expect(find.bySemanticsLabel('Loading'), findsNothing);
      await back(tester);
      expect(find.text('EDITOR'), findsOneWidget);
    },
  );

  testWidgets('modelCatalog_catalogAvailabilityStates_serverErrorOffersRetry', (
    tester,
  ) async {
    final screens = CatalogScreens(state: const CatalogState.error());
    await screens.pump(tester);

    expect(find.text('Something went wrong'), findsOneWidget);
    await tester.tap(find.text('Retry'));
    expect(screens.retries, 1);
  });

  testWidgets('modelCatalog_catalogAvailabilityStates_validEmptyCatalog', (
    tester,
  ) async {
    final screens = CatalogScreens(state: const CatalogState.empty());
    await screens.pump(tester);

    expect(find.text('No models yet'), findsOneWidget);
    expect(find.text('Retry'), findsNothing);
  });

  testWidgets('modelCatalog_roomSelection_switchRoom', (tester) async {
    final screens = CatalogScreens();
    await screens.pump(tester);
    expect(find.text('Sofas'), findsOneWidget);

    await tester.tap(find.bySemanticsLabel('Bedroom'));
    await settleScreens(tester);

    expect(find.text('Sofas'), findsNothing);
    expect(
      tester.getSemantics(find.bySemanticsLabel('Bedroom')),
      matchesSemantics(
        label: 'Bedroom',
        isButton: true,
        hasSelectedState: true,
        isSelected: true,
        hasEnabledState: true,
        isEnabled: true,
        hasTapAction: true,
      ),
    );
  });

  testWidgets(
    'modelCatalog_unavailableRoomsAndCategoriesAreShownAsComingSoon_inactive',
    (tester) async {
      final screens = CatalogScreens();
      await screens.pump(tester);

      await tester.tap(find.text('Islands'));
      await tester.ensureVisible(find.text('Home office'));
      await tester.pump();
      await tester.tap(find.text('Home office'));
      await settleScreens(tester);

      expect(find.byType(CategoryScreen), findsNothing);
      expect(find.text('Sofas'), findsOneWidget, reason: 'still the kitchen');
      for (final name in ['Islands', 'Home office']) {
        expect(
          tester.getSemantics(find.bySemanticsLabel('$name, coming soon')),
          isSemantics(hasEnabledState: true, isEnabled: false),
        );
      }
    },
  );

  testWidgets('modelCatalog_categoryModelList_showsWhatIsNotOnTheDevice', (
    tester,
  ) async {
    final screens = CatalogScreens(
      downloads: ModelDownloadsState(onDevice: {id(201)}),
    );
    await screens.pump(tester);
    await screens.open(tester, 'Sofas');

    expect(find.text('Sofas'), findsOneWidget);
    expect(find.bySemanticsLabel('Model 201'), findsOneWidget);
    expect(
      find.bySemanticsLabel('Model 202, download required'),
      findsOneWidget,
    );
    expect(find.byIcon(Icons.download), findsNWidgets(4));
  });

  testWidgets('modelCatalog_categoryModelList_buildsOnlyVisibleCards', (
    tester,
  ) async {
    final screens = CatalogScreens(
      state: CatalogState.content(testCatalog(models: manySofas(74))),
    );
    await screens.pump(tester);
    await screens.open(tester, 'Sofas');

    final built = find.byType(ModelCard).evaluate().length;
    expect(built, greaterThan(9));
    expect(built, lessThan(30));
    expect(screens.requestedPictures.length, lessThan(40));
  });

  testWidgets(
    'modelCatalog_modelIsDownloadedOnFirstSelection_progressRebuildsOneCard',
    (tester) async {
      final screens = CatalogScreens();
      await screens.pump(tester);
      await screens.open(tester, 'Sofas');
      screens.downloads.emit(ModelDownloadsState(progress: {id(202): 10}));
      await settleScreens(tester);

      final rebuilt = <Widget>[];
      debugOnRebuildDirtyWidget = (element, _) => rebuilt.add(element.widget);
      addTearDown(() => debugOnRebuildDirtyWidget = null);
      screens.downloads.emit(ModelDownloadsState(progress: {id(202): 40}));
      await tester.pump();
      debugOnRebuildDirtyWidget = null;

      final cards = rebuilt.whereType<ModelCard>();
      expect(cards.map((c) => c.model.id), [id(202)]);
      expect(rebuilt.whereType<CategoryScreen>(), isEmpty);
      final ring = tester.widget<CircularProgressIndicator>(
        find.byType(CircularProgressIndicator),
      );
      expect(ring.value, 0.4);

      // Complete, and being checked: no number any more.
      screens.downloads.emit(ModelDownloadsState(progress: {id(202): 100}));
      await settleScreens(tester);
      expect(
        tester
            .widget<CircularProgressIndicator>(
              find.byType(CircularProgressIndicator),
            )
            .value,
        isNull,
      );
    },
  );

  testWidgets(
    'modelCatalog_modelIsDownloadedOnFirstSelection_offlineShowsAMessage',
    (tester) async {
      final screens = CatalogScreens();
      screens.downloads.outcome = SelectOutcome.offline;
      await screens.pump(tester);
      await screens.open(tester, 'Sofas');

      await tester.tap(find.text('Model 202'));
      await settleScreens(tester);

      expect(screens.downloads.selected, [id(202)]);
      expect(
        find.text('Internet connection is required to download this model'),
        findsOneWidget,
      );
    },
  );

  testWidgets(
    'modelCatalog_modelDownloadFailuresAreReported_noSpaceIsSaidOnce',
    (tester) async {
      final screens = CatalogScreens();
      await screens.pump(tester);
      await screens.open(tester, 'Sofas');
      const message = 'Not enough storage space to download this model';

      screens.downloads.emit(
        ModelDownloadsState(failed: {id(202): DownloadFailure.storageFull}),
      );
      await settleScreens(tester);
      expect(find.text(message), findsOneWidget);
      expect(find.text('Tap to retry'), findsOneWidget);
      await tester.pump(const Duration(seconds: 10));
      await settleScreens(tester);
      expect(find.text(message), findsNothing);

      screens.downloads.emit(
        ModelDownloadsState(
          onDevice: {id(201)},
          failed: {id(202): DownloadFailure.storageFull},
        ),
      );
      screens.setCatalog(CatalogState.content(testCatalog()));
      await settleScreens(tester);
      expect(find.text(message), findsNothing);
    },
  );

  for (final (name, leave) in <(String, Future<void> Function(WidgetTester))>[
    ('backButton', (t) => t.tap(find.byTooltip('Back').last)),
    ('systemBack', (t) => t.binding.handlePopRoute()),
  ]) {
    testWidgets(
      'modelCatalog_modelIsDownloadedOnFirstSelection_leaveBy_$name',
      (tester) async {
        final screens = CatalogScreens();
        await screens.pump(tester);
        await screens.open(tester, 'Sofas');

        await leave(tester);
        // At once, before the screen has slid away.
        expect(screens.downloads.closed.toSet(), hasLength(1));
        await settleScreens(tester);
        expect(find.byType(CategoryScreen), findsNothing);
      },
    );
  }

  testWidgets(
    'modelCatalog_modelIsDownloadedOnFirstSelection_leaveBy_iosSwipe',
    (tester) async {
      final screens = CatalogScreens(platform: TargetPlatform.iOS);
      await screens.pump(tester);
      await screens.open(tester, 'Sofas');

      await tester.dragFrom(const Offset(2, 400), const Offset(350, 0));
      await settleScreens(tester);

      expect(find.byType(CategoryScreen), findsNothing);
      expect(screens.downloads.closed.toSet(), hasLength(1));
    },
  );

  testWidgets('modelCatalog_catalogEntryAndExit_addAModelFromTheEditor', (
    tester,
  ) async {
    final screens = CatalogScreens(
      downloads: ModelDownloadsState(onDevice: {id(201)}),
    );
    await screens.pump(tester);
    await screens.open(tester, 'Sofas');

    await tester.tap(find.text('Model 201'));
    await settleScreens(tester);

    expect(screens.results.single!.model.id, id(201));
    expect(find.text('EDITOR'), findsOneWidget);
    expect(find.byType(CatalogScreen), findsNothing);
    expect(screens.downloads.closed.toSet(), hasLength(1));
  });

  testWidgets('modelCatalog_catalogEntryAndExit_leaveWithoutSelection', (
    tester,
  ) async {
    final screens = CatalogScreens();
    await screens.pump(tester);
    await screens.open(tester, 'Sofas');

    await back(tester);
    await back(tester);

    expect(screens.results, [null]);
    expect(find.text('EDITOR'), findsOneWidget);
  });

  testWidgets('modelCatalog_catalogScreensAreAccessible_lockedCategoryOnIos', (
    tester,
  ) async {
    final screens = CatalogScreens(platform: TargetPlatform.iOS);
    await screens.pump(tester);

    expect(
      tester.getSemantics(find.bySemanticsLabel('Islands, coming soon')),
      isSemantics(
        label: 'Islands, coming soon',
        isButton: true,
        hasEnabledState: true,
        isEnabled: false,
        hasTapAction: false,
      ),
    );
  });

  testWidgets(
    'modelCatalog_catalogScreensAreAccessible_downloadProgressOnAndroid',
    (tester) async {
      final screens = CatalogScreens(
        downloads: ModelDownloadsState(progress: {id(202): 40}),
      );
      await screens.pump(tester);
      await screens.open(tester, 'Sofas');

      expect(
        tester.getSemantics(find.bySemanticsLabel('Model 202, downloading')),
        isSemantics(value: '40 percent', isButton: true),
      );
    },
  );

  testWidgets('modelCatalog_catalogScreensAreAccessible_largestFont', (
    tester,
  ) async {
    const long = 'Extra wide three-seat corner sofa with a chaise longue';
    final screens = CatalogScreens(
      state: CatalogState.content(
        testCatalog(
          models: modelsJson(
            models: [
              modelJson(201, sofas, tags: [tKitchen], name: long),
            ],
          ),
        ),
      ),
    );
    await screens.pump(tester, textScale: 2);
    await tester.scrollUntilVisible(
      find.text('Sofas'),
      100,
      scrollable: find.byType(Scrollable).first,
    );
    await screens.open(tester, 'Sofas');

    final name = tester.renderObject<RenderParagraph>(find.text(long));
    expect(name.didExceedMaxLines, isFalse);
    expect(tester.takeException(), isNull);
    final filter = tester.getSize(
      find.widgetWithIcon(IconButton, Icons.filter_list),
    );
    expect(filter.width, greaterThanOrEqualTo(48));
    expect(filter.height, greaterThanOrEqualTo(48));
  });

  testWidgets('modelCatalog_categoryModelList_brokenPictureIsReloadedOnce', (
    tester,
  ) async {
    final directory = Directory.systemTemp.createTempSync('pictures');
    addTearDown(() => directory.deleteSync(recursive: true));
    final broken = File('${directory.path}/broken.png')
      ..writeAsBytesSync([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]);
    final screens = CatalogScreens(pictures: {'preview/201': broken});
    await screens.pump(tester);
    await screens.open(tester, 'Sofas');
    // The file is read and rejected on the real event loop: wait for that,
    // then give a loop the chance to show itself.
    var more = 3;
    for (var i = 0; i < 200 && more > 0; i++) {
      await tester.runAsync(
        () => Future<void>.delayed(const Duration(milliseconds: 20)),
      );
      await settleScreens(tester);
      if (screens.pictureStore.discarded.isNotEmpty) more--;
    }

    // Thrown away and asked for once more, then left as a placeholder.
    expect('${screens.pictureStore.discarded.single}', endsWith('preview/201'));
    expect(
      screens.requestedPictures.where((u) => '$u'.endsWith('preview/201')),
      hasLength(2),
    );
    expect(find.byIcon(Icons.image), findsWidgets);
  });
}
