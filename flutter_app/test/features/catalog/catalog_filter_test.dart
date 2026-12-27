import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_screens.dart';

Future<CatalogScreens> openSofas(
  WidgetTester tester, {
  TargetPlatform platform = TargetPlatform.android,
}) async {
  final screens = CatalogScreens(platform: platform);
  await screens.pump(tester);
  await screens.open(tester, 'Sofas');
  return screens;
}

Future<void> tap(WidgetTester tester, Finder finder) async {
  await tester.tap(finder);
  await settleScreens(tester);
}

Future<void> openFilter(WidgetTester tester) =>
    tap(tester, find.byTooltip('Filter'));

/// Both colours of the second level.
Future<void> pickBlackAndWhite(WidgetTester tester) async {
  await tap(tester, find.text('Color'));
  await tap(tester, find.text('black'));
  await tap(tester, find.text('white'));
}

int cards(WidgetTester tester) =>
    find.textContaining('Model ').evaluate().length;

void main() {
  testWidgets('modelCatalog_tagFiltering_applyTagsOfOneType', (tester) async {
    await openSofas(tester);
    expect(cards(tester), 5);
    await openFilter(tester);
    await pickBlackAndWhite(tester);
    await tap(tester, find.text('Save'));

    expect(cards(tester), 5, reason: 'the grid waits for "Show"');
    await tap(tester, find.text('Show (3)'));

    expect(cards(tester), 3);
    expect(find.bySemanticsLabel('Remove Color filter, 2 tags'), findsOne);
  });

  testWidgets('modelCatalog_tagFiltering_noModelMatches', (tester) async {
    await openSofas(tester);
    await openFilter(tester);
    await tap(tester, find.text('Material'));
    await tap(tester, find.text('leather'));
    await tap(tester, find.text('Save'));
    await tap(tester, find.text('Color'));
    await tap(tester, find.text('grey'));
    await tap(tester, find.text('Save'));
    await tap(tester, find.text('Show (0)'));

    expect(find.text('There are no items here!'), findsOneWidget);
    expect(find.byTooltip('Filter'), findsOneWidget);

    await tap(tester, find.text('Clear All'));
    expect(cards(tester), 5);
    expect(find.bySemanticsLabel(RegExp('^Remove ')), findsNothing);
  });

  for (final (name, close) in <(String, Future<void> Function(WidgetTester))>[
    ('back', (t) => t.tap(find.text('Back').last)),
    ('scrim', (t) => t.tapAt(const Offset(195, 20))),
    ('systemBack', (t) => t.binding.handlePopRoute()),
    (
      'swipeDown',
      (t) => t.fling(find.text('Clear All'), const Offset(0, 300), 1000),
    ),
  ]) {
    testWidgets('modelCatalog_tagFiltering_closeWithoutApplying_$name', (
      tester,
    ) async {
      await openSofas(tester);
      await openFilter(tester);
      await pickBlackAndWhite(tester);
      await tap(tester, find.text('Save'));

      await close(tester);
      await settleScreens(tester);

      expect(find.text('Save'), findsNothing);
      expect(find.text('Clear All'), findsNothing);
      expect(cards(tester), 5);
      await openFilter(tester);
      expect(find.text('Show (5)'), findsOneWidget, reason: 'no draft left');
    });
  }

  testWidgets('modelCatalog_catalogEntryAndExit_insertionClosesTheFilterToo', (
    tester,
  ) async {
    final screens = await openSofas(tester);
    await openFilter(tester);

    screens.downloads.lists.values.single.insert((
      model: testCatalog().modelsOf(sofas).first,
      file: File('model'),
      version: 1,
    ));
    await settleScreens(tester);

    expect(find.text('EDITOR'), findsOneWidget);
    expect(screens.results.single, isNotNull);
    expect(tester.takeException(), isNull);
  });

  testWidgets('modelCatalog_tagFiltering_systemBackLeavesOneLevel', (
    tester,
  ) async {
    await openSofas(tester);
    await openFilter(tester);
    await pickBlackAndWhite(tester);

    await tester.binding.handlePopRoute();
    await settleScreens(tester);

    expect(find.text('Clear All'), findsOneWidget);
    expect(find.text('Show (5)'), findsOneWidget);
  });

  testWidgets('modelCatalog_tagFiltering_roomTagOfAnInactiveRoomIsLocked', (
    tester,
  ) async {
    await openSofas(tester);
    await openFilter(tester);
    await tap(tester, find.text('Room'));

    expect(
      tester.getSemantics(find.bySemanticsLabel('home office, coming soon')),
      isSemantics(
        hasCheckedState: true,
        isChecked: false,
        hasEnabledState: true,
        isEnabled: false,
      ),
    );
    expect(find.byIcon(Icons.lock), findsOneWidget);
  });

  testWidgets('modelCatalog_appliedTagsAreShownAboveTheModelGrid_removeGroup', (
    tester,
  ) async {
    await openSofas(tester);
    final chip = find.bySemanticsLabel('Remove Room filter, kitchen');
    expect(tester.getSize(chip).height, greaterThanOrEqualTo(48));

    await tap(tester, find.byIcon(Icons.close));

    expect(chip, findsNothing);
  });

  testWidgets(
    'modelCatalog_appliedTagsAreShownAboveTheModelGrid_resetOnReopen',
    (tester) async {
      final screens = await openSofas(tester);
      await tap(tester, find.byIcon(Icons.close));
      await tester.binding.handlePopRoute();
      await settleScreens(tester);

      await screens.open(tester, 'Sofas');

      expect(find.bySemanticsLabel('Remove Room filter, kitchen'), findsOne);
    },
  );

  testWidgets(
    'modelCatalog_catalogContentComesFromLaunchData_newDataKeepsTheDraft',
    (tester) async {
      final screens = await openSofas(tester);
      await openFilter(tester);
      await pickBlackAndWhite(tester);

      screens.setCatalog(CatalogState.content(testCatalog()));
      await settleScreens(tester);

      expect(
        tester.getSemantics(find.bySemanticsLabel('black')),
        isSemantics(isChecked: true),
      );
    },
  );

  testWidgets('modelCatalog_catalogScreensAreAccessible_filterRowsAndButtons', (
    tester,
  ) async {
    await openSofas(tester, platform: TargetPlatform.iOS);
    await openFilter(tester);

    expect(find.bySemanticsLabel('Room, 1 selected'), findsOneWidget);
    expect(find.bySemanticsLabel('Color, any'), findsOneWidget);
    for (final finder in [
      find.bySemanticsLabel('Color, any'),
      find.widgetWithText(TextButton, 'Clear All'),
      find.widgetWithText(FilledButton, 'Back'),
      find.widgetWithText(FilledButton, 'Show (5)'),
    ]) {
      expect(tester.getSize(finder).height, greaterThanOrEqualTo(48));
    }
  });

  testWidgets('modelCatalog_catalogScreensAreAccessible_filterLargestFont', (
    tester,
  ) async {
    final screens = CatalogScreens();
    await screens.pump(tester, textScale: 2);
    await tester.scrollUntilVisible(
      find.text('Sofas'),
      100,
      scrollable: find.byType(Scrollable).first,
    );
    await screens.open(tester, 'Sofas');
    await openFilter(tester);

    final show = tester.getTopLeft(find.text('Show (5)'));
    final dismiss = tester.getTopLeft(find.text('Back').last);
    expect(show.dy, lessThan(dismiss.dy), reason: 'main button on top');
    await tester.scrollUntilVisible(
      find.text('Color'),
      80,
      scrollable: find.byType(Scrollable).last,
    );
    expect(tester.takeException(), isNull);
  });
}
