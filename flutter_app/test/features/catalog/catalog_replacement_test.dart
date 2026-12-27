import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_screen.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_screens.dart';

/// Sofas of the kitchen that differ only by where they can be placed.
Catalog placementCatalog() => testCatalog(
  models: modelsJson(
    models: [
      for (final (n, surface, holds, stands) in [
        (401, 'floor', false, false),
        (402, 'wall', false, false),
        (403, 'floor', true, false),
        (404, 'floor', false, true),
      ])
        {
          ...modelJson(n, sofas, tags: [tBedroom]),
          'placement': {
            'surface': surface,
            'canHoldItems': holds,
            'canBePlacedOnItem': stands,
          },
        },
    ],
  ),
);

Future<CatalogScreens> replace(
  WidgetTester tester, {
  PlacementSurface surface = PlacementSurface.floor,
  bool holds = false,
  bool stands = false,
  String? category,
  ModelDownloadsState downloads = const ModelDownloadsState(),
}) async {
  final screens = CatalogScreens(
    state: CatalogState.content(placementCatalog()),
    downloads: downloads,
    replacement: (surface: surface, holdsItems: holds, standsOnItem: stands),
    replacedCategory: category ?? sofas,
  );
  await screens.pump(tester);
  return screens;
}

void shows(Iterable<int> models) {
  for (var n = 401; n <= 404; n++) {
    expect(
      find.text('Model $n'),
      models.contains(n) ? findsOneWidget : findsNothing,
      reason: 'Model $n',
    );
  }
}

void main() {
  testWidgets('modelCatalog_modelReplacementSelection_wallModel', (
    tester,
  ) async {
    await replace(tester, surface: PlacementSurface.wall);

    shows([402]);
    expect(find.text('Sofas'), findsOneWidget);
    expect(find.byType(CatalogScreen), findsNothing);
    expect(find.bySemanticsLabel(RegExp('^Remove ')), findsNothing);
  });

  testWidgets('modelCatalog_modelReplacementSelection_modelThatHoldsOthers', (
    tester,
  ) async {
    await replace(tester, holds: true);

    shows([403]);
  });

  testWidgets(
    'modelCatalog_modelReplacementSelection_modelThatStandsOnAnother',
    (tester) async {
      await replace(tester, stands: true);

      shows([404]);
    },
  );

  testWidgets('modelCatalog_modelReplacementSelection_needsADownload', (
    tester,
  ) async {
    final screens = await replace(tester);
    shows([401, 403, 404]);

    await tester.tap(find.text('Model 401'));
    await settleScreens(tester);
    expect(screens.downloads.selected, [id(401)]);
    final insertion = screens.downloads.lists.values.single;
    screens.downloads.emit(ModelDownloadsState(progress: {id(401): 30}));
    await settleScreens(tester);
    expect(
      tester.getSemantics(find.bySemanticsLabel('Model 401, downloading')),
      isSemantics(value: '30 percent'),
    );

    screens.downloads.emit(ModelDownloadsState(onDevice: {id(401)}));
    insertion.insert((
      model: placementCatalog().modelsOf(sofas).first,
      file: File('model'),
      version: 1,
    ));
    await settleScreens(tester);
    expect(screens.results.single!.model.id, id(401));
    expect(find.text('EDITOR'), findsOneWidget);
  });

  testWidgets('modelCatalog_modelReplacementSelection_categoryIsGone', (
    tester,
  ) async {
    final screens = await replace(tester, category: id(999));

    expect(find.text('No replacements'), findsOneWidget);
    expect(
      find.text('Replacement models for this item are not available.'),
      findsOneWidget,
    );
    await tester.tap(find.text('Back').last);
    await settleScreens(tester);
    expect(screens.results, [null]);
    expect(find.text('EDITOR'), findsOneWidget);
  });
}
