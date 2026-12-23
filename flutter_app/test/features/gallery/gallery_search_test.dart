import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_controller.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_header.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

class _MockRepo extends Mock implements GalleryRepository {}

List<GalleryItem> _items(GalleryItemKind kind, List<String> names) => [
  for (final name in names)
    GalleryItem(id: name, name: name, kind: kind, savedAt: DateTime.utc(2026)),
];

void main() {
  late _MockRepo repo;
  const designs = ['Kitchen', 'Old kitchen', 'Bedroom'];

  setUp(() {
    repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) async => _items(GalleryItemKind.design, designs));
    when(() => repo.list(GalleryItemKind.scan))
        .thenAnswer((_) async => _items(GalleryItemKind.scan, ['Hall']));
  });

  Future<void> pump(WidgetTester tester, {bool online = true}) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          galleryRepositoryProvider.overrideWithValue(repo),
          connectivitySourceProvider.overrideWithValue(
            FakeConnectivitySource(online: online),
          ),
        ],
        child: MaterialApp(
          theme: AppTheme.light(),
          supportedLocales: AppLocalizations.supportedLocales,
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          home: const GalleryScreen(),
        ),
      ),
    );
    await tester.pump();
  }

  Future<void> type(WidgetTester tester, String query) async {
    await tester.enterText(find.byType(TextField), query);
    await tester.pumpAndSettle();
  }

  Future<void> back(WidgetTester tester) async {
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
  }

  String query(WidgetTester tester) =>
      tester.widget<TextField>(find.byType(TextField)).controller!.text;

  FocusNode focus(WidgetTester tester) =>
      tester.widget<TextField>(find.byType(TextField)).focusNode!;

  testWidgets('gallery_searchByName_matchingItems', (tester) async {
    await pump(tester);
    await tester.pumpAndSettle();
    await type(tester, 'KITCH');
    expect(find.text('Kitchen'), findsOneWidget);
    expect(find.text('Old kitchen'), findsOneWidget);
    expect(find.text('Bedroom'), findsNothing);
    expect(find.text('2/3 items matched your search'), findsOneWidget);
    expect(find.text('Older'), findsOneWidget);
    expect(find.text('Cancel'), findsOneWidget);
  });

  testWidgets('gallery_searchByName_queryNotChangedByKeyboard', (tester) async {
    await pump(tester);
    await tester.pumpAndSettle();
    final field = tester.widget<EditableText>(find.byType(EditableText));
    expect(field.autocorrect, isFalse);
    expect(field.smartDashesType, SmartDashesType.disabled);
    expect(field.smartQuotesType, SmartQuotesType.disabled);
  });

  testWidgets('gallery_searchByName_oneItemCounter', (tester) async {
    await pump(tester);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Scans'));
    await tester.pumpAndSettle();
    await type(tester, 'hall');
    expect(find.text('1/1 item matched your search'), findsOneWidget);
  });

  testWidgets('gallery_searchByName_noResults', (tester) async {
    await pump(tester);
    await tester.pumpAndSettle();
    await type(tester, 'garage');
    expect(find.text('No designs found'), findsOneWidget);
    expect(find.text('Please enter another search query'), findsOneWidget);
    expect(find.text('0/3 items matched your search'), findsOneWidget);
    expect(find.text('There are no designs here!'), findsNothing);
  });

  testWidgets('gallery_searchByName_queryKeptAcrossTabs', (tester) async {
    await pump(tester);
    await tester.pumpAndSettle();
    await type(tester, 'room');
    await tester.tap(find.text('Scans'));
    await tester.pumpAndSettle();
    expect(query(tester), 'room');
    expect(find.text('No scans found'), findsOneWidget);
  });

  testWidgets('gallery_searchByName_emptyTargetTabShowsEmptyState', (
    tester,
  ) async {
    when(() => repo.list(GalleryItemKind.scan)).thenAnswer((_) async => []);
    await pump(tester);
    await tester.pumpAndSettle();
    await type(tester, 'room');
    await tester.tap(find.text('Scans'));
    await tester.pumpAndSettle();
    expect(find.text('There are no scans here!'), findsOneWidget);
    expect(find.text('No scans found'), findsNothing);
    expect(find.text('0 items'), findsOneWidget);
  });

  testWidgets('gallery_searchByName_cancelClearsAndHidesKeyboard', (
    tester,
  ) async {
    await pump(tester);
    await tester.pumpAndSettle();
    expect(find.text('Cancel'), findsNothing);
    await tester.tap(find.byType(TextField));
    await tester.pumpAndSettle();
    expect(find.text('Cancel'), findsOneWidget);
    await type(tester, 'bed');
    await tester.tap(find.text('Cancel'));
    await tester.pumpAndSettle();
    expect(query(tester), '');
    expect(focus(tester).hasFocus, isFalse);
    expect(find.text('3 items'), findsOneWidget);
    expect(find.text('Cancel'), findsNothing);
  });

  testWidgets('gallery_searchByName_clearButtonKeepsFocus', (tester) async {
    await pump(tester);
    await tester.pumpAndSettle();
    await tester.tap(find.byType(TextField));
    await type(tester, 'bed');
    await tester.tap(find.byTooltip('Clear search'));
    await tester.pumpAndSettle();
    expect(query(tester), '');
    expect(focus(tester).hasFocus, isTrue);
  });

  testWidgets('gallery_searchByName_backClearsAfterMenu', (tester) async {
    await pump(tester);
    await tester.pumpAndSettle();
    await type(tester, 'bed');
    focus(tester).unfocus();
    await tester.tap(find.byTooltip('More options'));
    await tester.pumpAndSettle();
    await back(tester);
    expect(find.text('View as Grid'), findsNothing);
    expect(query(tester), 'bed');
    await back(tester);
    expect(query(tester), '');
  });

  testWidgets('gallery_searchByName_scrollHidesKeyboard', (tester) async {
    await pump(tester);
    await tester.pumpAndSettle();
    await tester.tap(find.byType(TextField));
    await tester.pumpAndSettle();
    await tester.drag(find.byType(CustomScrollView), const Offset(0, -200));
    await tester.pumpAndSettle();
    expect(focus(tester).hasFocus, isFalse);
  });

  testWidgets('gallery_galleryMainScreen_queryKeptAfterReturning', (
    tester,
  ) async {
    await pump(tester);
    await tester.pumpAndSettle();
    await type(tester, 'bed');
    final navigator = tester.state<NavigatorState>(find.byType(Navigator))
      ..push(MaterialPageRoute<void>(builder: (_) => const Scaffold()));
    await tester.pumpAndSettle();
    navigator.pop();
    await tester.pumpAndSettle();
    expect(query(tester), 'bed');
    expect(find.text('1/3 items matched your search'), findsOneWidget);
  });

  testWidgets('gallery_galleryMainScreen_searchInactiveWhileLoading', (
    tester,
  ) async {
    final read = Completer<List<GalleryItem>>();
    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) => read.future);
    await pump(tester);
    expect(tester.widget<TextField>(find.byType(TextField)).enabled, isFalse);
    read.complete([]);
    await tester.pumpAndSettle();
    expect(tester.widget<TextField>(find.byType(TextField)).enabled, isTrue);
  });

  testWidgets('gallery_galleryAccessibility_counterAnnouncedAfterPause', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await pump(tester);
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), 'bed');
    await tester.pump();

    const counter = '1/3 items matched your search';
    bool announced() => tester
        .getSemantics(find.bySemanticsLabel(counter))
        .flagsCollection
        .isLiveRegion;
    // The spoken text is the shown one at once; the old one is gone.
    expect(find.text(counter), findsOneWidget);
    expect(find.bySemanticsLabel(counter), findsOneWidget);
    expect(find.bySemanticsLabel('3 items'), findsNothing);
    expect(announced(), isFalse);
    await tester.pump(const Duration(milliseconds: 499));
    expect(announced(), isFalse);
    await tester.pump(const Duration(milliseconds: 1));
    expect(announced(), isTrue);
    semantics.dispose();
  });

  testWidgets('gallery_searchByName_offline', (tester) async {
    await pump(tester, online: false);
    await tester.pumpAndSettle();
    await type(tester, 'bed');
    expect(find.text('Bedroom'), findsOneWidget);
    expect(find.text('1/3 items matched your search'), findsOneWidget);
  });

  testWidgets('gallery_emptyTabState_lastItemDeleted', (tester) async {
    await pump(tester);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Scans'));
    await tester.pumpAndSettle();
    when(() => repo.delete(GalleryItemKind.scan, {'Hall'}))
        .thenAnswer((_) async => {});
    when(() => repo.list(GalleryItemKind.scan)).thenAnswer((_) async => []);
    final container = ProviderScope.containerOf(
      tester.element(find.byType(GalleryScreen)),
    );
    await container
        .read(galleryControllerProvider(GalleryItemKind.scan).notifier)
        .delete({'Hall'});
    await tester.pumpAndSettle();
    expect(find.text('There are no scans here!'), findsOneWidget);
    expect(find.text('0 items'), findsOneWidget);
  });

  group('long list', () {
    setUp(() {
      when(() => repo.list(GalleryItemKind.design)).thenAnswer(
        (_) async => _items(GalleryItemKind.design, [
          for (var i = 0; i < 30; i++) 'Room $i',
        ]),
      );
    });

    double offset(WidgetTester tester) => tester
        .state<ScrollableState>(
          find.descendant(
            of: find.byType(CustomScrollView),
            matching: find.byType(Scrollable),
          ),
        )
        .position
        .pixels;

    Future<void> scrollDown(WidgetTester tester) async {
      await tester.drag(find.byType(CustomScrollView), const Offset(0, -900));
      await tester.pumpAndSettle();
      expect(offset(tester), greaterThan(400));
    }

    for (final (scenario, text, counter) in [
      ('manyMatches', 'room', '30/30 items matched your search'),
      ('oneMatch', 'room 7', '1/30 items matched your search'),
    ]) {
      testWidgets('gallery_searchByName_listStartsOver_$scenario', (
        tester,
      ) async {
        await pump(tester);
        await tester.pumpAndSettle();
        await scrollDown(tester);
        await type(tester, text);
        // The start of the list under the top, which stays collapsed.
        expect(offset(tester), 48);
        expect(
          tester.getTopLeft(find.text(counter)).dy,
          tester.getBottomLeft(find.byType(GalleryHeader)).dy + 16,
        );
      });
    }

    testWidgets('gallery_searchByName_listAtTheStartStays', (tester) async {
      await pump(tester);
      await tester.pumpAndSettle();
      await type(tester, 'room 7');
      expect(offset(tester), 0);
    });

    testWidgets('gallery_searchByName_scrollKeptAfterReturning', (
      tester,
    ) async {
      await pump(tester);
      await tester.pumpAndSettle();
      await type(tester, 'room');
      await scrollDown(tester);
      final before = offset(tester);
      final navigator = tester.state<NavigatorState>(find.byType(Navigator))
        ..push(MaterialPageRoute<void>(builder: (_) => const Scaffold()));
      await tester.pumpAndSettle();
      navigator.pop();
      await tester.pumpAndSettle();
      expect(offset(tester), before);
    });

    testWidgets('gallery_searchByName_otherTabStartsOverOnNewQuery', (
      tester,
    ) async {
      await pump(tester);
      await tester.pumpAndSettle();
      await scrollDown(tester);
      await tester.tap(find.text('Scans'));
      await tester.pumpAndSettle();
      await type(tester, 'room');
      await tester.tap(find.text('Designs'));
      await tester.pumpAndSettle();
      expect(offset(tester), 48);
    });
  });

  testWidgets('gallery_searchByName_backOnlyHidesOpenKeyboard', (tester) async {
    addTearDown(tester.view.reset);
    await pump(tester);
    await tester.pumpAndSettle();
    await tester.tap(find.byType(TextField));
    await type(tester, 'bed');
    tester.view.viewInsets = const FakeViewPadding(bottom: 600);
    await tester.pumpAndSettle();

    await back(tester);
    expect(focus(tester).hasFocus, isFalse);
    expect(query(tester), 'bed');

    tester.view.resetViewInsets();
    await tester.pumpAndSettle();
    await back(tester);
    expect(query(tester), '');
  });
}
