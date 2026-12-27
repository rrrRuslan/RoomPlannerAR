import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_screens.dart';

late Map<String, File> pictures;

/// A 64x64 picture: a brown box on a clear background.
const _box =
    'iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAYAAACqaXHeAAAATklEQVR42u3QQQ0AMAgAMYShBCVzPz6YILTJGbgIAAAAAACA8Sr/5gwwwAADDDDAAAMMMMAAAwwwwAADDDDAAAMMMMAAAwwwwAAAAOCwBk59xNdwXjOwAAAAAElFTkSuQmCC';

/// "Sofas" with one card of every state.
ModelDownloadsState cardStates() => ModelDownloadsState(
  onDevice: {id(201)},
  progress: {id(203): 40},
  failed: {id(204): DownloadFailure.serverError},
);

/// Pictures are files: they are read and decoded on the real event loop.
Future<void> loadPictures(WidgetTester tester) async {
  for (var i = 0; i < 6; i++) {
    await tester.runAsync(
      () => Future<void>.delayed(const Duration(milliseconds: 30)),
    );
    await tester.pump(const Duration(milliseconds: 100));
  }
}

Future<void> golden(
  WidgetTester tester,
  CatalogScreens screens,
  String name, {
  double textScale = 1,
  Future<void> Function(CatalogScreens screens)? then,
}) async {
  await screens.pump(tester, textScale: textScale);
  await then?.call(screens);
  await loadPictures(tester);
  await expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('goldens/$name.png'),
  );
}

Future<void> tap(WidgetTester tester, Finder finder) async {
  await tester.tap(finder);
  await settleScreens(tester);
}

void main() {
  setUpAll(() {
    final directory = Directory.systemTemp.createTempSync('golden-pictures');
    final picture = File('${directory.path}/p.png')
      ..writeAsBytesSync(base64Decode(_box));
    pictures = {
      for (final path in ['preview/201', 'preview/202', 'preview/203'])
        path: picture,
    };
  });

  for (final (suffix, mode) in [
    ('', ThemeMode.light),
    ('_dark', ThemeMode.dark),
  ]) {
    testWidgets('modelCatalog_golden_catalog$suffix', (tester) async {
      await golden(tester, CatalogScreens(themeMode: mode), 'catalog$suffix');
    });

    testWidgets('modelCatalog_golden_category$suffix', (tester) async {
      final screens = CatalogScreens(
        themeMode: mode,
        downloads: cardStates(),
        pictures: pictures,
      );
      await golden(
        tester,
        screens,
        'category_cardStates$suffix',
        then: (s) => s.open(tester, 'Sofas'),
      );
    });

    testWidgets('modelCatalog_golden_filter$suffix', (tester) async {
      await golden(
        tester,
        CatalogScreens(themeMode: mode),
        'filter_types$suffix',
        then: (s) async {
          await s.open(tester, 'Sofas');
          await tap(tester, find.byTooltip('Filter'));
        },
      );
    });
  }

  testWidgets('modelCatalog_golden_filterTags', (tester) async {
    await golden(
      tester,
      CatalogScreens(platform: TargetPlatform.iOS),
      'filter_roomTags_ios',
      then: (s) async {
        await s.open(tester, 'Sofas');
        await tap(tester, find.byTooltip('Filter'));
        await tap(tester, find.text('Room'));
      },
    );
  });

  testWidgets('modelCatalog_golden_categoryIos', (tester) async {
    await golden(
      tester,
      CatalogScreens(platform: TargetPlatform.iOS, online: false),
      'category_offline_ios',
      then: (s) => s.open(tester, 'Sofas'),
    );
  });

  testWidgets('modelCatalog_golden_catalogLargestFont', (tester) async {
    await golden(tester, CatalogScreens(), 'catalog_largestFont', textScale: 2);
  });

  testWidgets('modelCatalog_golden_categoryLargestFont', (tester) async {
    await golden(
      tester,
      CatalogScreens(downloads: cardStates(), pictures: pictures),
      'category_largestFont',
      textScale: 2,
      then: (s) async {
        await tester.scrollUntilVisible(
          find.text('Sofas'),
          100,
          scrollable: find.byType(Scrollable).first,
        );
        await s.open(tester, 'Sofas');
      },
    );
  });

  testWidgets('modelCatalog_golden_filterLargestFont', (tester) async {
    await golden(
      tester,
      CatalogScreens(),
      'filter_largestFont',
      textScale: 2,
      then: (s) async {
        await tester.scrollUntilVisible(
          find.text('Sofas'),
          100,
          scrollable: find.byType(Scrollable).first,
        );
        await s.open(tester, 'Sofas');
        await tap(tester, find.byTooltip('Filter'));
      },
    );
  });

  for (final (name, state) in <(String, CatalogState)>[
    ('loading', const CatalogState.loading()),
    ('empty', const CatalogState.empty()),
    ('error', const CatalogState.error()),
    ('offline', const CatalogState.offline()),
  ]) {
    testWidgets('modelCatalog_golden_state_$name', (tester) async {
      await golden(
        tester,
        CatalogScreens(state: state, online: name != 'offline'),
        'catalog_$name',
      );
    });
  }

  testWidgets('modelCatalog_golden_emptyByFilter', (tester) async {
    await golden(
      tester,
      CatalogScreens(
        state: CatalogState.content(
          testCatalog(
            models: modelsJson(
              models: [
                modelJson(201, sofas, tags: [tBedroom]),
              ],
            ),
          ),
        ),
      ),
      'category_emptyByFilter',
      then: (s) => s.open(tester, 'Sofas'),
    );
  });

  testWidgets('modelCatalog_golden_noReplacements', (tester) async {
    await golden(
      tester,
      CatalogScreens(
        replacement: (
          surface: PlacementSurface.ceiling,
          holdsItems: false,
          standsOnItem: false,
        ),
        replacedCategory: sofas,
      ),
      'replacement_unavailable',
    );
  });

  testWidgets('modelCatalog_golden_noCategories', (tester) async {
    final menu = menuJson(rooms: [roomJson(kitchen, 'Kitchen')]);
    await golden(
      tester,
      CatalogScreens(state: CatalogState.content(testCatalog(menu: menu))),
      'catalog_noCategories',
    );
  });

  for (final (suffix, mode) in [
    ('', ThemeMode.light),
    ('_dark', ThemeMode.dark),
  ]) {
    testWidgets('modelCatalog_golden_tagIcons$suffix', (tester) async {
      final tags = tagsJson();
      for (final tag in (tags['tags'] as List).cast<Map<String, dynamic>>()) {
        tag['iconUrl'] = 'https://files.example/icon/${tag['id']}';
      }
      await golden(
        tester,
        CatalogScreens(
          themeMode: mode,
          state: CatalogState.content(testCatalog(tags: tags)),
          pictures: {
            for (final id in [tKitchen, tBedroom, tOffice])
              'icon/$id': pictures.values.first,
          },
        ),
        'filter_tagIcons$suffix',
        then: (s) async {
          await s.open(tester, 'Sofas');
          await tap(tester, find.byTooltip('Filter'));
          await tap(tester, find.text('Room'));
        },
      );
    });
  }

  testWidgets('modelCatalog_golden_errorDark', (tester) async {
    await golden(
      tester,
      CatalogScreens(
        state: const CatalogState.error(),
        themeMode: ThemeMode.dark,
      ),
      'catalog_error_dark',
    );
  });

  testWidgets('modelCatalog_golden_longTitleIos', (tester) async {
    await golden(
      tester,
      CatalogScreens(platform: TargetPlatform.iOS),
      'catalog_longTitle_ios',
      textScale: 3,
    );
  });
}
