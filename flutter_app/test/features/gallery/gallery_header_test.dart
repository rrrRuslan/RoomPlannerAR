import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_header.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

class _MockRepo extends Mock implements GalleryRepository {}

void main() {
  late int guide;

  Future<void> pump(WidgetTester tester, {int items = 20}) async {
    tester.view.physicalSize = const Size(390 * 2, 844 * 2);
    tester.view.devicePixelRatio = 2;
    addTearDown(tester.view.reset);
    guide = 0;
    final repo = _MockRepo();
    registerFallbackValue(GalleryItemKind.design);
    when(() => repo.list(any())).thenAnswer(
      (_) async => [
        for (var i = 0; i < items; i++)
          GalleryItem(
            id: '$i',
            name: 'Design $i',
            kind: GalleryItemKind.design,
            savedAt: DateTime.utc(2026),
          ),
      ],
    );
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
          home: GalleryScreen(onOpenComingSoon: () => guide++),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  double height(WidgetTester tester) =>
      tester.getSize(find.byType(GalleryHeader)).height;

  double bannerExtent(WidgetTester tester) =>
      ProviderScope.containerOf(tester.element(find.byType(GalleryScreen)))
          .read(bannerInsetStackProvider)
          .last
          .$2
          .extent;

  Text title(WidgetTester tester) => tester.widget<Text>(
    find.descendant(
      of: find.byType(GalleryHeader),
      matching: find.text('Designs'),
    ),
  );

  for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
    testWidgets('gallery_galleryMainScreen_titleCollapses_${platform.name}', (
      tester,
    ) async {
      debugDefaultTargetPlatformOverride = platform;
      await pump(tester);
      expect(height(tester), 161);
      expect(title(tester).style?.fontSize, 34);
      expect(bannerExtent(tester), 161);

      // Pixel for pixel with the list.
      final scroll = tester.state<ScrollableState>(
        find.descendant(
          of: find.byType(CustomScrollView),
          matching: find.byType(Scrollable),
        ),
      );
      scroll.position.jumpTo(20);
      await tester.pumpAndSettle();
      expect(height(tester), 141);

      scroll.position.jumpTo(300);
      await tester.pumpAndSettle();
      expect(height(tester), 113);
      expect(title(tester).style?.fontSize, 17);
      expect(bannerExtent(tester), 113);
      final left = tester
          .getTopLeft(
            find.descendant(
              of: find.byType(GalleryHeader),
              matching: find.text('Designs'),
            ),
          )
          .dx;
      expect(left, platform == TargetPlatform.iOS ? greaterThan(100) : 16);

      // Opens again only at the start of the list.
      scroll.position.jumpTo(100);
      await tester.pumpAndSettle();
      expect(height(tester), 113);
      scroll.position.jumpTo(0);
      await tester.pumpAndSettle();
      expect(height(tester), 161);
      debugDefaultTargetPlatformOverride = null;
    });
  }

  testWidgets('gallery_galleryMainScreen_guideButtonOpensStub', (tester) async {
    await pump(tester);
    await tester.tap(find.byTooltip('Open guide'));
    await tester.pump();
    expect(guide, 1);
  });

  testWidgets('gallery_emptyTabState_topStaysOpen', (tester) async {
    await pump(tester, items: 0);
    expect(height(tester), 161);
    expect(
      tester.getTopLeft(find.text('0 items')).dy,
      greaterThanOrEqualTo(161),
    );
  });
}
