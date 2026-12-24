import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_card.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

class _MockRepo extends Mock implements GalleryRepository {}

void main() {
  Future<void> pump(
    WidgetTester tester, {
    double width = 390,
    double textScale = 1,
  }) async {
    tester.view.physicalSize = Size(width * 2, 844 * 2);
    tester.view.devicePixelRatio = 2;
    tester.platformDispatcher.textScaleFactorTestValue = textScale;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearAllTestValues);
    final repo = _MockRepo();
    registerFallbackValue(GalleryItemKind.design);
    when(() => repo.list(any())).thenAnswer((invocation) async {
      final kind = invocation.positionalArguments.first as GalleryItemKind;
      return [
        for (var i = 0; i < 4; i++)
          GalleryItem(
            id: '${kind.name}$i',
            name: '${kind.name} $i',
            kind: kind,
            savedAt: DateTime.utc(2026),
          ),
      ];
    });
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
          home: const GalleryScreen(),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> choose(WidgetTester tester, String item) async {
    await tester.tap(find.byTooltip('More options'));
    await tester.pumpAndSettle();
    await tester.tap(find.text(item));
    await tester.pumpAndSettle();
  }

  /// Tiles in the first row.
  int columns(WidgetTester tester) {
    final cards = find.byType(GalleryCard);
    final top = tester.getTopLeft(cards.first).dy;
    return [
      for (var i = 0; i < cards.evaluate().length; i++)
        if (tester.getTopLeft(cards.at(i)).dy == top) i,
    ].length;
  }

  testWidgets('gallery_listAndGridViews_switchToGridAndBack', (tester) async {
    await pump(tester);
    expect(columns(tester), 1);
    await choose(tester, 'View as Grid');
    expect(columns(tester), 3);
    // The same groups as in the list.
    expect(find.text('Older'), findsOneWidget);
    final tile = tester.getSize(find.byType(GalleryCard).first);
    expect(tile.width, closeTo((390 - 32 - 16) / 3, 0.01));
    expect(tile.height, greaterThanOrEqualTo(kGalleryTileMinHeight));

    await choose(tester, 'View as List');
    expect(columns(tester), 1);
  });

  testWidgets('gallery_galleryAccessibility_viewMenuItemIsButton', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await pump(tester);
    await tester.tap(find.byTooltip('More options'));
    await tester.pumpAndSettle();
    expect(
      tester.getSemantics(find.text('View as Grid')),
      isSemantics(label: 'View as Grid', isButton: true, hasTapAction: true),
    );
    semantics.dispose();
  });

  testWidgets('gallery_listAndGridViews_viewKeptAcrossTabs', (tester) async {
    await pump(tester);
    await choose(tester, 'View as Grid');
    await tester.tap(find.text('Scans'));
    await tester.pumpAndSettle();
    expect(columns(tester), 3);
  });

  for (final (width, scale, expected) in [
    (390.0, 1.3, 3),
    (390.0, 2.0, 2),
    (320.0, 1.0, 2),
  ]) {
    testWidgets('gallery_galleryAccessibility_columnsAt${width}x$scale', (
      tester,
    ) async {
      await pump(tester, width: width, textScale: scale);
      await choose(tester, 'View as Grid');
      expect(columns(tester), expected);
      expect(tester.takeException(), isNull);
    });
  }
}
