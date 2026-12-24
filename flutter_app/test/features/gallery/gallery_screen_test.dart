import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_controller.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

class _MockRepo extends Mock implements GalleryRepository {}

GalleryItem _design(int i) => GalleryItem(
  id: '$i',
  name: 'Design $i',
  kind: GalleryItemKind.design,
  savedAt: DateTime.utc(2026),
);

Future<void> _pump(WidgetTester tester, _MockRepo repo) async {
  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        galleryRepositoryProvider.overrideWithValue(repo),
        connectivitySourceProvider.overrideWithValue(FakeConnectivitySource()),
      ],
      child: MaterialApp(
        locale: const Locale('en'),
        supportedLocales: AppLocalizations.supportedLocales,
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        home: const GalleryScreen(),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('gallery_galleryMainScreen_oneItemCounter', (tester) async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) async => [_design(1)]);
    await _pump(tester, repo);
    expect(find.text('1 item'), findsOneWidget);
  });

  testWidgets('gallery_galleryMainScreen_twoItemsCounter', (tester) async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) async => [_design(1), _design(2)]);
    await _pump(tester, repo);
    expect(find.text('2 items'), findsOneWidget);
  });

  testWidgets('gallery_emptyTabState_counterShowsZero', (tester) async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design)).thenAnswer((_) async => []);
    await _pump(tester, repo);
    expect(find.text('0 items'), findsOneWidget);
  });

  testWidgets('gallery_galleryContentLoading_retryButtonRereads', (
    tester,
  ) async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design)).thenThrow(Exception('boom'));
    await _pump(tester, repo);
    expect(find.text('Retry'), findsOneWidget);

    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) async => [_design(1)]);
    await tester.tap(find.text('Retry'));
    await tester.pumpAndSettle();

    expect(find.text('Design 1'), findsOneWidget);
    verify(() => repo.list(GalleryItemKind.design)).called(2);
  });

  testWidgets(
    'gallery_galleryContentLoading_refreshFailsShowsSnackbarWithRetry',
    (tester) async {
      final repo = _MockRepo();
      when(() => repo.list(GalleryItemKind.design))
          .thenAnswer((_) async => [_design(1)]);
      await _pump(tester, repo);
      final container = ProviderScope.containerOf(
        tester.element(find.byType(GalleryScreen)),
      );

      when(() => repo.list(GalleryItemKind.design))
          .thenThrow(Exception('boom'));
      await container
          .read(galleryControllerProvider(GalleryItemKind.design).notifier)
          .reload();
      await tester.pumpAndSettle();

      expect(find.text('Design 1'), findsOneWidget);
      expect(find.text('Could not refresh your designs.'), findsOneWidget);
      expect(find.text('Retry'), findsOneWidget);
    },
  );

  testWidgets(
    'gallery_galleryContentLoading_secondRefreshFailureShowsSnackbarAgain',
    (tester) async {
      final repo = _MockRepo();
      when(() => repo.list(GalleryItemKind.design))
          .thenAnswer((_) async => [_design(1)]);
      await _pump(tester, repo);
      final container = ProviderScope.containerOf(
        tester.element(find.byType(GalleryScreen)),
      );
      when(() => repo.list(GalleryItemKind.design))
          .thenThrow(Exception('boom'));
      await container
          .read(galleryControllerProvider(GalleryItemKind.design).notifier)
          .reload();
      await tester.pumpAndSettle();

      await tester.tap(find.text('Retry'));
      await tester.pump(); // snackbar hidden, retry started
      await tester.pumpAndSettle();

      expect(find.text('Design 1'), findsOneWidget);
      expect(find.text('Could not refresh your designs.'), findsOneWidget);
      verify(() => repo.list(GalleryItemKind.design)).called(3);
    },
  );

  testWidgets(
    'gallery_galleryContentLoading_readErrorThrownAsErrorGivesErrorState',
    (tester) async {
      final repo = _MockRepo();
      when(() => repo.list(GalleryItemKind.design))
          .thenThrow(Exception('boom'));
      await _pump(tester, repo);
      when(() => repo.list(GalleryItemKind.design))
          .thenThrow(StateError('bug'));
      await tester.tap(find.text('Retry'));
      await tester.pumpAndSettle();
      expect(find.text('Retry'), findsOneWidget);
    },
  );

  testWidgets('gallery_galleryContentLoading_retryShowsLoadingAgain', (
    tester,
  ) async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design)).thenThrow(Exception('boom'));
    await _pump(tester, repo);
    final read = Completer<List<GalleryItem>>();
    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) => read.future);

    await tester.tap(find.text('Retry'));
    await tester.pump();
    expect(find.bySemanticsLabel('Loading'), findsOneWidget);
    expect(find.text('Something went wrong'), findsNothing);

    read.complete([]);
    await tester.pumpAndSettle();
    expect(find.text('0 items'), findsOneWidget);
  });

  testWidgets('localization_localeAwareNumberFormatting_itemCounter', (
    tester,
  ) async {
    tester.platformDispatcher.localesTestValue = const [Locale('de', 'DE')];
    addTearDown(tester.platformDispatcher.clearLocalesTestValue);
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) async => [for (var i = 0; i < 1000; i++) _design(i)]);
    await _pump(tester, repo);
    expect(find.text('1.000 items'), findsOneWidget);
  });
}
