import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_fab.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

class _MockRepo extends Mock implements GalleryRepository {}

void main() {
  late int opened;

  Future<void> pump(
    WidgetTester tester, {
    List<String> names = const ['Kitchen', 'Bedroom', 'Hall'],
  }) async {
    opened = 0;
    // Tall enough for three cards above the bottom bar.
    tester.view.physicalSize = const Size(390 * 2, 1200 * 2);
    tester.view.devicePixelRatio = 2;
    addTearDown(tester.view.reset);
    final repo = _MockRepo();
    for (final kind in GalleryItemKind.values) {
      when(() => repo.list(kind)).thenAnswer(
        (_) async => [
          for (final name in names)
            GalleryItem(
              id: name,
              name: name,
              kind: kind,
              savedAt: DateTime.utc(2026),
            ),
        ],
      );
    }
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          galleryRepositoryProvider.overrideWithValue(repo),
          connectivitySourceProvider.overrideWithValue(
            FakeConnectivitySource(),
          ),
        ],
        child: MaterialApp(
          theme: AppTheme.light(),
          supportedLocales: AppLocalizations.supportedLocales,
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          home: GalleryScreen(onOpenComingSoon: () => opened++),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> select(WidgetTester tester) async {
    await tester.tap(find.byTooltip('More options'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Select Items'));
    await tester.pumpAndSettle();
  }

  Future<void> tap(WidgetTester tester, String text) async {
    await tester.tap(find.text(text));
    await tester.pumpAndSettle();
  }

  bool searchEnabled(WidgetTester tester) =>
      tester.widget<TextField>(find.byType(TextField)).enabled!;

  testWidgets('gallery_selectionMode_enterAndPick', (tester) async {
    await pump(tester);
    await select(tester);
    expect(find.text('Done'), findsOneWidget);
    expect(find.byTooltip('More options'), findsNothing);
    expect(find.byTooltip('Open guide'), findsNothing);
    expect(find.byType(GalleryFab), findsNothing);
    expect(find.text('Scans'), findsNothing);
    expect(searchEnabled(tester), isFalse);
    expect(find.text('Delete All'), findsOneWidget);

    await tap(tester, 'Kitchen');
    expect(find.text('1 item selected'), findsOneWidget);
    expect(find.text('Delete'), findsOneWidget);
    await tap(tester, 'Hall');
    expect(find.text('2 items selected'), findsOneWidget);
    await tap(tester, 'Hall');
    await tap(tester, 'Kitchen');
    expect(find.text('Delete All'), findsOneWidget);
    expect(opened, 0);
  });

  for (final leave in ['done', 'back']) {
    testWidgets('gallery_selectionMode_leftBy_$leave', (tester) async {
      await pump(tester);
      await select(tester);
      await tap(tester, 'Kitchen');
      if (leave == 'done') {
        await tap(tester, 'Done');
      } else {
        await tester.binding.handlePopRoute();
        await tester.pumpAndSettle();
      }
      expect(find.byType(GalleryFab), findsOneWidget);
      expect(searchEnabled(tester), isTrue);
      // The picks are gone.
      await select(tester);
      expect(find.text('Delete All'), findsOneWidget);
    });
  }

  testWidgets('gallery_selectionMode_searchQueryKept', (tester) async {
    await pump(tester);
    await tester.enterText(find.byType(TextField), 'kit');
    await tester.pumpAndSettle();
    await select(tester);
    expect(find.text('Cancel'), findsNothing);
    expect(find.text('Bedroom'), findsNothing);
    expect(find.text('1/3 items matched your search'), findsOneWidget);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    // The first "back" only left the selection.
    expect(find.text('Cancel'), findsOneWidget);
    expect(find.text('Bedroom'), findsNothing);
  });

  for (final (scenario, names, query) in [
    ('emptyTab', <String>[], ''),
    ('noResults', ['Kitchen'], 'zzz'),
  ]) {
    testWidgets('gallery_selectionMode_unavailableIn_$scenario', (
      tester,
    ) async {
      await pump(tester, names: names);
      await tester.enterText(find.byType(TextField), query);
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip('More options'));
      await tester.pumpAndSettle();
      await tap(tester, 'Select Items');
      expect(find.text('Done'), findsNothing);
    });
  }

  testWidgets('gallery_galleryAccessibility_cardInSelection', (tester) async {
    final semantics = tester.ensureSemantics();
    await pump(tester, names: ['Kitchen']);
    final card = find.bySemanticsLabel(RegExp('^Kitchen, '));
    final label = tester.getSemantics(card).label;
    await select(tester);
    // The system reads the state of a checkbox itself: no text of it here.
    expect(
      tester.getSemantics(card),
      isSemantics(
        label: label,
        value: '',
        hasCheckedState: true,
        isChecked: false,
        hasEnabledState: true,
        isEnabled: true,
        hasTapAction: true,
      ),
    );
    await tap(tester, 'Kitchen');
    expect(
      tester.getSemantics(card),
      isSemantics(
        label: label,
        value: '',
        hasCheckedState: true,
        isChecked: true,
        hasEnabledState: true,
        isEnabled: true,
      ),
    );

    semantics.dispose();
  });
}
