import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_screen.dart';
import 'package:room_planner_ar/features/catalog/presentation/model_card.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_screens.dart';

/// Doubles small text and hardly grows large text, like Android 14 at 200 %.
class _NonLinear extends TextScaler {
  const _NonLinear();

  @override
  double scale(double fontSize) => max(fontSize, min(fontSize * 2, 36));

  @override
  double get textScaleFactor => 2;
}

/// A 64x64 picture: a brown box on a clear background.
const _picture =
    'iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAYAAACqaXHeAAAATklEQVR42u3QQQ0AMAgAMYShBCVzPz6YILTJGbgIAAAAAACA8Sr/5gwwwAADDDDAAAMMMMAAAwwwwAADDDDAAAMMMMAAAwwwwAAAAOCwBk59xNdwXjOwAAAAAElFTkSuQmCC';

Future<void> tap(WidgetTester tester, Finder finder) async {
  await tester.tap(finder);
  await settleScreens(tester);
}

Future<CatalogScreens> openSofas(
  WidgetTester tester,
  CatalogScreens screens, {
  double textScale = 1,
}) async {
  await screens.pump(tester, textScale: textScale);
  await screens.open(tester, 'Sofas');
  return screens;
}

Future<void> openFilter(WidgetTester tester) =>
    tap(tester, find.byTooltip('Filter'));

/// What the screens say to a screen reader and where they move it.
({List<String> said, List<int> focused}) accessibility(WidgetTester tester) {
  final said = <String>[];
  final focused = <int>[];
  final messenger = tester.binding.defaultBinaryMessenger;
  messenger.setMockDecodedMessageHandler<Object?>(
    SystemChannels.accessibility,
    (message) async {
      if (message case {'type': 'focus', 'nodeId': final int node}) {
        focused.add(node);
      }
      if (message case {
        'type': 'announce',
        'data': {'message': final String text},
      }) {
        said.add(text);
      }
      return null;
    },
  );
  addTearDown(
    () => messenger.setMockDecodedMessageHandler<Object?>(
      SystemChannels.accessibility,
      null,
    ),
  );
  return (said: said, focused: focused);
}

Catalog manySofas() => testCatalog(
  models: modelsJson(
    models: [
      for (var i = 0; i < 40; i++) modelJson(300 + i, sofas, tags: [tKitchen]),
    ],
  ),
);

void main() {
  testWidgets('modelCatalog_catalogScreensAreAccessible_nonLinearFont', (
    tester,
  ) async {
    final screens = CatalogScreens(textScaler: const _NonLinear());
    await screens.pump(tester);

    // One column: the categories are rows as wide as the screen.
    expect(
      tester.getSize(find.bySemanticsLabel('Chairs')).width,
      greaterThan(300),
    );
    expect(tester.getSize(find.bySemanticsLabel('Kitchen')).width, 200);
    await tester.scrollUntilVisible(
      find.text('Sofas'),
      100,
      scrollable: find.byType(Scrollable).first,
    );
    await screens.open(tester, 'Sofas');
    await openFilter(tester);
    expect(
      tester.getTopLeft(find.text('Show (5)')).dy,
      lessThan(tester.getTopLeft(find.text('Back').last).dy),
    );
  });

  testWidgets('modelCatalog_tagFiltering_sheetFollowsTheTheme', (tester) async {
    addTearDown(tester.platformDispatcher.clearPlatformBrightnessTestValue);
    await openSofas(tester, CatalogScreens(themeMode: ThemeMode.system));
    await openFilter(tester);
    Color surface() => tester
        .widget<Material>(
          find
              .ancestor(
                of: find.text('Clear All'),
                matching: find.byType(Material),
              )
              .at(1),
        )
        .color!;
    expect(surface().computeLuminance(), greaterThan(0.5));

    tester.platformDispatcher.platformBrightnessTestValue = Brightness.dark;
    await settleScreens(tester);

    expect(surface().computeLuminance(), lessThan(0.1));
  });

  testWidgets(
    'modelCatalog_modelDownloadFailuresAreReported_hiddenByTheFilter',
    (tester) async {
      final events = accessibility(tester);
      // 101 is of the kitchen, 102 of the bedroom: hidden here.
      final screens = CatalogScreens();
      await screens.pump(tester);
      await screens.open(tester, 'Chairs');
      expect(find.text('Model 102'), findsNothing);

      screens.downloads.emit(
        ModelDownloadsState(failed: {id(102): DownloadFailure.serverError}),
      );
      await settleScreens(tester);
      expect(events.said, contains('Model 102, download failed'));

      screens.downloads.emit(
        ModelDownloadsState(failed: {id(102): DownloadFailure.storageFull}),
      );
      await settleScreens(tester);
      expect(
        find.text('Not enough storage space to download this model'),
        findsOneWidget,
      );
    },
  );

  testWidgets(
    'modelCatalog_modelDownloadFailuresAreReported_noSpaceWaitsForTheSheet',
    (tester) async {
      const message = 'Not enough storage space to download this model';
      final screens = await openSofas(tester, CatalogScreens());
      await openFilter(tester);

      screens.downloads.emit(
        ModelDownloadsState(failed: {id(201): DownloadFailure.storageFull}),
      );
      await settleScreens(tester);
      expect(find.text(message), findsNothing);

      await tap(tester, find.text('Back').last);
      expect(find.text(message), findsOneWidget);
    },
  );

  testWidgets('modelCatalog_catalogScreensAreAccessible_focusAfterTheSheet', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final events = accessibility(tester);
    await openSofas(tester, CatalogScreens());
    await openFilter(tester);
    events.focused.clear();
    events.said.clear();

    await tester.tap(find.text('Show (5)'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 50));
    // The sheet is still leaving: the screen below is not yet there for a
    // screen reader.
    expect(events.focused, isEmpty);
    expect(events.said, isEmpty);
    await settleScreens(tester);

    expect(
      events.focused.last,
      tester.getSemantics(find.byTooltip('Filter')).id,
    );
    expect(events.said, ['5 models shown']);
    semantics.dispose();
  });

  testWidgets(
    'modelCatalog_catalogScreensAreAccessible_focusAfterTheCategory',
    (tester) async {
      final semantics = tester.ensureSemantics();
      final events = accessibility(tester);
      await openSofas(tester, CatalogScreens());
      events.focused.clear();

      await tester.binding.handlePopRoute();
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));
      expect(events.focused, isEmpty);
      await settleScreens(tester);

      expect(
        events.focused.last,
        tester.getSemantics(find.bySemanticsLabel('Sofas')).id,
      );
      semantics.dispose();
    },
  );

  for (final (level, open) in [
    ('types', <String>[]),
    ('tags', ['Color']),
  ]) {
    testWidgets('modelCatalog_tagFiltering_swipeDownOnARow_$level', (
      tester,
    ) async {
      await openSofas(tester, CatalogScreens());
      await openFilter(tester);
      for (final name in open) {
        await tap(tester, find.text(name));
      }

      await tester.fling(
        find.text(level == 'types' ? 'Material' : 'white'),
        const Offset(0, 300),
        1000,
      );
      await settleScreens(tester);

      // From the types the sheet closes, from the tags it goes one level up.
      expect(find.text('Save'), findsNothing);
      expect(
        find.text('Clear All'),
        level == 'types' ? findsNothing : findsOneWidget,
      );
    });
  }

  testWidgets('modelCatalog_tagFiltering_scrimClosesFromTheTagLevel', (
    tester,
  ) async {
    await openSofas(tester, CatalogScreens());
    await openFilter(tester);
    await tap(tester, find.text('Color'));
    await tap(tester, find.text('black'));

    await tester.tapAt(const Offset(195, 20));
    await settleScreens(tester);

    expect(find.text('Save'), findsNothing);
    expect(find.text('Clear All'), findsNothing);
    await openFilter(tester);
    expect(find.text('Show (5)'), findsOneWidget, reason: 'the draft is gone');
  });

  for (final (name, change) in <(String, Future<void> Function(WidgetTester))>[
    ('removeAChip', (t) => tap(t, find.byIcon(Icons.close))),
    (
      'show',
      (t) async {
        await openFilter(t);
        await tap(t, find.textContaining('Show ('));
      },
    ),
  ]) {
    testWidgets('modelCatalog_tagFiltering_listStartsAtTheTop_$name', (
      tester,
    ) async {
      await openSofas(
        tester,
        CatalogScreens(state: CatalogState.content(manySofas())),
      );
      await tester.drag(find.byType(CustomScrollView), const Offset(0, -600));
      await settleScreens(tester);
      final position = tester
          .state<ScrollableState>(
            find.descendant(
              of: find.byType(CustomScrollView),
              matching: find.byType(Scrollable),
            ),
          )
          .position;
      expect(position.pixels, greaterThan(0));

      await change(tester);

      expect(position.pixels, 0);
    });
  }

  testWidgets('modelCatalog_categoryModelList_reloadedPictureIsShown', (
    tester,
  ) async {
    final directory = Directory.systemTemp.createTempSync('pictures');
    addTearDown(() => directory.deleteSync(recursive: true));
    // Starts like a PNG and cannot be decoded.
    final file = File('${directory.path}/p.png')
      ..writeAsBytesSync([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]);
    final screens = CatalogScreens(pictures: {'preview/201': file});
    screens.pictureStore.onDiscard = () =>
        file.writeAsBytesSync(base64Decode(_picture));
    await openSofas(tester, screens);

    final shown = find.byWidgetPredicate(
      (w) => w is RawImage && w.image != null,
    );
    for (var i = 0; i < 100 && shown.evaluate().isEmpty; i++) {
      await tester.runAsync(
        () => Future<void>.delayed(const Duration(milliseconds: 20)),
      );
      await settleScreens(tester);
    }

    expect(screens.pictureStore.discarded, hasLength(1));
    expect(shown, findsOneWidget);
  });

  testWidgets('connectivity_offlineBanner_staysUnderTheChipsAfterFontChange', (
    tester,
  ) async {
    final screens = await openSofas(tester, CatalogScreens());
    tester.platformDispatcher.textScaleFactorTestValue = 2.0;
    await settleScreens(tester);
    screens.source.set(online: false);
    // The banner waits out short losses.
    await tester.pump(const Duration(seconds: 2));
    await settleScreens(tester);
    double banner() =>
        tester.getTopLeft(find.text('Internet connection lost')).dy;
    double chips() =>
        tester.getBottomLeft(find.bySemanticsLabel(RegExp('^Remove '))).dy;
    expect(banner(), greaterThan(chips()));
  });

  testWidgets('modelCatalog_catalogScreensAreAccessible_longTitleOnIos', (
    tester,
  ) async {
    final screens = CatalogScreens(platform: TargetPlatform.iOS);
    await screens.pump(tester, textScale: 3);

    final title = tester.renderObject<RenderParagraph>(find.text('Catalog'));
    // One line: the word is whole.
    expect(
      title.getBoxesForSelection(
        const TextSelection(baseOffset: 0, extentOffset: 7),
      ),
      hasLength(1),
    );
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'modelCatalog_catalogContentComesFromLaunchData_goneCategoryKeepsItsLook',
    (tester) async {
      final screens = await openSofas(tester, CatalogScreens());

      screens.setCatalog(
        CatalogState.content(
          testCatalog(
            models: modelsJson(
              models: [
                modelJson(101, chairs, tags: [tKitchen]),
              ],
            ),
          ),
        ),
      );
      await tester.pump();
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 100));

      // Sliding away, not empty.
      expect(find.byType(CategoryScreen), findsOneWidget);
      expect(
        find.descendant(
          of: find.byType(CategoryScreen),
          matching: find.byType(ModelCard),
        ),
        findsWidgets,
      );
      await settleScreens(tester);
      expect(find.byType(CategoryScreen), findsNothing);
    },
  );

  testWidgets(
    'modelCatalog_modelReplacementSelection_sheetClosesWithTheCategory',
    (tester) async {
      final screens = CatalogScreens(
        replacement: (
          surface: PlacementSurface.floor,
          holdsItems: false,
          standsOnItem: false,
        ),
        replacedCategory: sofas,
      );
      await screens.pump(tester);
      await openFilter(tester);

      screens.setCatalog(
        CatalogState.content(
          testCatalog(models: modelsJson(models: [modelJson(101, chairs)])),
        ),
      );
      await settleScreens(tester);

      expect(find.text('Clear All'), findsNothing);
      expect(find.text('No replacements'), findsOneWidget);
    },
  );

  testWidgets('modelCatalog_catalogScreensAreAccessible_pressIsOverThePoster', (
    tester,
  ) async {
    final screens = CatalogScreens();
    await screens.pump(tester);
    final card = find.ancestor(
      of: find.text('Bedroom'),
      matching: find.byType(Stack),
    );
    final ink = find.descendant(of: card.first, matching: find.byType(InkWell));

    // What the ink is painted on does not contain the poster: it lies above.
    final surface = find.ancestor(of: ink, matching: find.byType(Material));
    expect(
      find.descendant(of: surface.first, matching: find.byType(AspectRatio)),
      findsNothing,
    );
    expect(
      tester.getSize(ink).height,
      greaterThan(tester.getSize(find.byType(AspectRatio).at(1)).height),
    );
  });

  testWidgets('modelCatalog_tagFiltering_roomTagsWithIcons', (tester) async {
    final tags = tagsJson();
    for (final tag in (tags['tags'] as List).cast<Map<String, dynamic>>()) {
      tag['iconUrl'] = 'https://files.example/icon/${tag['id']}';
    }
    await openSofas(
      tester,
      CatalogScreens(state: CatalogState.content(testCatalog(tags: tags))),
    );
    await openFilter(tester);

    await tap(tester, find.text('Room'));

    expect(tester.takeException(), isNull);
    expect(find.text('kitchen'), findsOneWidget);
  });

  for (final (scale, width) in [(2.0, 200.0), (3.0, 390.0 - 64)]) {
    testWidgets('modelCatalog_catalogScreensAreAccessible_roomWidthAt$scale', (
      tester,
    ) async {
      final screens = CatalogScreens();
      await screens.pump(tester, textScale: scale);

      expect(tester.getSize(find.bySemanticsLabel('Kitchen')).width, width);
    });
  }

  testWidgets('modelCatalog_modelReplacementSelection_titleAndWayBack', (
    tester,
  ) async {
    Future<CatalogScreens> replace(String category) async {
      final screens = CatalogScreens(
        replacement: (
          surface: PlacementSurface.ceiling,
          holdsItems: false,
          standsOnItem: false,
        ),
        replacedCategory: category,
      );
      await screens.pump(tester);
      return screens;
    }

    await replace(sofas);
    expect(find.text('Sofas'), findsOneWidget);
    expect(find.widgetWithText(FilledButton, 'Back'), findsOneWidget);
    await tap(tester, find.widgetWithText(FilledButton, 'Back'));
    await tester.pumpWidget(const SizedBox.shrink());

    await replace(id(999));
    expect(find.text('Catalog'), findsOneWidget);
  });
}
