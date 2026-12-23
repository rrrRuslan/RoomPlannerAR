import 'package:flutter/semantics.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/wall_clock.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_bottom_bar.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

class _MockRepo extends Mock implements GalleryRepository {}

const _failed = 'Could not refresh your designs.';

GalleryItem _design(int i, [DateTime? savedAt]) => GalleryItem(
  id: '$i',
  name: 'Design $i',
  kind: GalleryItemKind.design,
  savedAt: savedAt ?? DateTime.utc(2026, 12, i),
);

void main() {
  late _MockRepo repo;
  var now = DateTime(2026, 12, 14, 12);

  void stored(List<GalleryItem> items) =>
      when(() => repo.list(GalleryItemKind.design))
          .thenAnswer((_) async => items);
  void broken() =>
      when(() => repo.list(GalleryItemKind.design))
          .thenThrow(Exception('boom'));
  int reads() => verify(() => repo.list(GalleryItemKind.design)).callCount;

  setUp(() {
    repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.scan)).thenAnswer((_) async => []);
    now = DateTime(2026, 12, 14, 12);
  });

  Future<void> pump(WidgetTester tester) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          galleryRepositoryProvider.overrideWithValue(repo),
          connectivitySourceProvider.overrideWithValue(
            FakeConnectivitySource(),
          ),
          wallClockProvider.overrideWithValue(() => now),
        ],
        child: MaterialApp(
          theme: AppTheme.light(),
          supportedLocales: AppLocalizations.supportedLocales,
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          home: GalleryScreen(),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  NavigatorState navigator(WidgetTester tester) =>
      tester.state<NavigatorState>(find.byType(Navigator));

  Future<void> leave(WidgetTester tester) async {
    navigator(tester)
        .push(MaterialPageRoute<void>(builder: (_) => const Scaffold()));
    await tester.pumpAndSettle();
  }

  Future<void> comeBack(WidgetTester tester) async {
    navigator(tester).pop();
    await tester.pumpAndSettle();
  }

  Future<void> resume(WidgetTester tester) async {
    for (final state in [
      AppLifecycleState.inactive,
      AppLifecycleState.resumed,
    ]) {
      tester.binding.handleAppLifecycleStateChanged(state);
      await tester.pump();
    }
    await tester.pumpAndSettle();
  }

  testWidgets('gallery_galleryContentLoading_newItemAfterSaving', (
    tester,
  ) async {
    stored([_design(1)]);
    await pump(tester);
    await leave(tester);
    stored([_design(1), _design(13)]);
    await comeBack(tester);

    expect(find.text('2 items'), findsOneWidget);
    expect(
      tester.getTopLeft(find.text('Design 13')).dy,
      lessThan(tester.getTopLeft(find.text('Design 1')).dy),
    );
    expect(reads(), 2);
  });

  testWidgets('gallery_galleryContentLoading_refreshFailsAfterContentShown', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(800, 3000);
    addTearDown(tester.view.reset);
    stored([for (var i = 1; i <= 5; i++) _design(i)]);
    await pump(tester);
    await leave(tester);
    broken();
    await comeBack(tester);

    for (var i = 1; i <= 5; i++) {
      expect(find.text('Design $i'), findsOneWidget);
    }
    expect(find.text(_failed), findsOneWidget);
    expect(find.text('Retry'), findsOneWidget);
    expect(find.text('Something went wrong'), findsNothing);
    // It stays; nothing takes it away by time.
    await tester.pump(const Duration(seconds: 30));
    expect(find.text(_failed), findsOneWidget);
    expect(tester.widget<Text>(find.text(_failed)).style?.fontSize, 15);
    expect(
      tester.widget<SnackBar>(find.byType(SnackBar)).clipBehavior,
      Clip.none,
    );
  });

  testWidgets('gallery_galleryContentLoading_successfulReadTakesMessageAway', (
    tester,
  ) async {
    stored([_design(1)]);
    await pump(tester);
    broken();
    await resume(tester);
    expect(find.text(_failed), findsOneWidget);

    stored([_design(1)]);
    await resume(tester);
    expect(find.text(_failed), findsNothing);
  });

  testWidgets('gallery_galleryContentLoading_retryFailingShowsMessageAgain', (
    tester,
  ) async {
    stored([]);
    await pump(tester);
    broken();
    await resume(tester);
    expect(find.text('There are no designs here!'), findsOneWidget);
    expect(find.text(_failed), findsOneWidget);
    reads();

    await tester.tap(find.text('Retry'));
    await tester.pumpAndSettle();
    expect(reads(), 1);
    expect(find.text(_failed), findsOneWidget);
    expect(find.text('There are no designs here!'), findsOneWidget);
  });

  testWidgets('gallery_galleryContentLoading_swipeDismissesMessage', (
    tester,
  ) async {
    stored([_design(1)]);
    await pump(tester);
    broken();
    await resume(tester);
    await tester.drag(find.text(_failed), const Offset(700, 0));
    await tester.pumpAndSettle();
    expect(find.text(_failed), findsNothing);
  });

  testWidgets('gallery_galleryAccessibility_messageHasDismissAction', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    stored([_design(1)]);
    await pump(tester);
    broken();
    await resume(tester);

    final node = tester.semantics.find(
      find.ancestor(
        of: find.byType(Dismissible),
        matching: find.byWidgetPredicate(
          (widget) =>
              widget is Semantics && widget.properties.onDismiss != null,
        ),
      ),
    );
    expect(node.getSemanticsData().hasAction(SemanticsAction.dismiss), isTrue);
    tester.semantics.dismiss(find.semantics.byAction(SemanticsAction.dismiss));
    await tester.pumpAndSettle();
    expect(find.text(_failed), findsNothing);
    semantics.dispose();
  });

  testWidgets('gallery_galleryContentLoading_coveredScreenIsNotReread', (
    tester,
  ) async {
    stored([_design(1)]);
    await pump(tester);
    await leave(tester);
    await resume(tester);
    expect(reads(), 1);
  });

  testWidgets('gallery_groupingByDate_regroupedWhenSeenAfterMidnight', (
    tester,
  ) async {
    stored([_design(1, DateTime(2026, 12, 7, 12))]);
    await pump(tester);
    expect(find.text('Previous 7 Days'), findsOneWidget);
    await leave(tester);
    now = DateTime(2026, 12, 15, 0, 1);
    await comeBack(tester);
    expect(find.text('Previous 30 Days'), findsOneWidget);
    expect(find.text('Previous 7 Days'), findsNothing);
  });

  group('Scans tab', () {
    const failedScans = 'Could not refresh your scans.';
    final scan = GalleryItem(
      id: 'scan',
      name: 'Hall scan',
      kind: GalleryItemKind.scan,
      savedAt: DateTime.utc(2026, 12),
    );

    void storedScans(List<GalleryItem> items) =>
        when(() => repo.list(GalleryItemKind.scan))
            .thenAnswer((_) async => items);

    Future<void> tab(WidgetTester tester, String label) async {
      await tester.tap(
        find.descendant(
          of: find.byType(GalleryBottomBar),
          matching: find.text(label),
        ),
      );
      await tester.pumpAndSettle();
    }

    /// The Scans tab, shown with [items], after a failed re-read.
    Future<void> failOnScans(
      WidgetTester tester,
      List<GalleryItem> items,
    ) async {
      stored([_design(1)]);
      storedScans(items);
      await pump(tester);
      await tab(tester, 'Scans');
      when(() => repo.list(GalleryItemKind.scan)).thenThrow(Exception('boom'));
      await resume(tester);
      expect(find.text(failedScans), findsOneWidget);
    }

    for (final (name, items, shown) in [
      ('content', [scan], 'Hall scan'),
      ('emptyTab', <GalleryItem>[], 'There are no scans here!'),
    ]) {
      testWidgets(
        'gallery_galleryContentLoading_scansMessageBelongsToItsTab_$name',
        (tester) async {
          await failOnScans(tester, items);

          await tab(tester, 'Designs');
          expect(find.text(failedScans), findsNothing);
          expect(find.text(_failed), findsNothing);

          await tab(tester, 'Scans');
          expect(find.text(failedScans), findsOneWidget);
          expect(find.text(shown), findsOneWidget);
        },
      );

      testWidgets(
        'gallery_galleryContentLoading_scansMessageSwipedStaysAway_$name',
        (tester) async {
          await failOnScans(tester, items);
          await tester.drag(find.text(failedScans), const Offset(700, 0));
          await tester.pumpAndSettle();
          expect(find.text(failedScans), findsNothing);

          await tab(tester, 'Designs');
          await tab(tester, 'Scans');
          expect(find.text(failedScans), findsNothing);
          expect(find.text(shown), findsOneWidget);

          // The next failure tells again.
          await resume(tester);
          expect(find.text(failedScans), findsOneWidget);
        },
      );
    }
  });
}
