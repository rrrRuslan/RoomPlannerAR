import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/design_summary.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

class _MockRepo extends Mock implements GalleryRepository {}

DesignSummary _design(int i) =>
    DesignSummary(id: '$i', name: 'Design $i', updatedAt: DateTime.utc(2026));

Future<void> _pump(WidgetTester tester, _MockRepo repo) async {
  await tester.pumpWidget(
    ProviderScope(
      overrides: [galleryRepositoryProvider.overrideWithValue(repo)],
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
    when(repo.listDesigns).thenAnswer((_) async => [_design(1)]);
    await _pump(tester, repo);
    expect(find.text('1 item'), findsOneWidget);
  });

  testWidgets('gallery_galleryMainScreen_twoItemsCounter', (tester) async {
    final repo = _MockRepo();
    when(repo.listDesigns).thenAnswer((_) async => [_design(1), _design(2)]);
    await _pump(tester, repo);
    expect(find.text('2 items'), findsOneWidget);
  });

  testWidgets('gallery_emptyTabState_counterShowsZero', (tester) async {
    final repo = _MockRepo();
    when(repo.listDesigns).thenAnswer((_) async => []);
    await _pump(tester, repo);
    expect(find.text('0 items'), findsOneWidget);
  });

  testWidgets('gallery_galleryContentLoading_retryButtonRereads', (
    tester,
  ) async {
    final repo = _MockRepo();
    when(repo.listDesigns).thenThrow(Exception('boom'));
    await _pump(tester, repo);
    expect(find.text('Retry'), findsOneWidget);

    when(repo.listDesigns).thenAnswer((_) async => [_design(1)]);
    await tester.tap(find.text('Retry'));
    await tester.pumpAndSettle();

    expect(find.text('Design 1'), findsOneWidget);
    verify(repo.listDesigns).called(2);
  });
}
