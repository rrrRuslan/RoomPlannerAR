import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_card.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_header.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';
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
          home: GalleryScreen(onOpenGuide: () => guide++),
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

  testWidgets('gallery_galleryMainScreen_guideButtonAsksForTheGuide', (
    tester,
  ) async {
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

  testWidgets('gallery_galleryMainScreen_scrollingRebuildsTheTopOnly', (
    tester,
  ) async {
    await pump(tester);
    final scroll = tester.state<ScrollableState>(
      find.descendant(
        of: find.byType(CustomScrollView),
        matching: find.byType(Scrollable),
      ),
    );
    // Of the widgets already there: a card coming into sight is built anew.
    var rebuilt = <Type>[];
    Future<void> to(double offset) async {
      final there = find.byType(GalleryView).evaluate().toSet()
        ..addAll(find.byType(GalleryHeader).evaluate())
        ..addAll(find.byType(GalleryCard).evaluate());
      rebuilt = [];
      debugOnRebuildDirtyWidget = (element, _) {
        if (there.contains(element)) rebuilt.add(element.widget.runtimeType);
      };
      scroll.position.jumpTo(offset);
      await tester.pumpAndSettle();
      debugOnRebuildDirtyWidget = null;
    }

    await to(20);
    expect(rebuilt, [GalleryHeader]);

    // The last step of the collapse, then past it.
    await to(300);
    expect(rebuilt, [GalleryHeader]);
    await to(340);
    expect(rebuilt, isEmpty);
  });

  testWidgets('gallery_designsAndScansTabs_topIsOfTheShownTabAtOnce', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(390 * 2, 844 * 2);
    tester.view.devicePixelRatio = 2;
    addTearDown(tester.view.reset);
    final controllers = {
      for (final kind in GalleryItemKind.values) kind: ScrollController(),
    };
    Widget tab(GalleryItemKind kind) => MaterialApp(
      theme: AppTheme.light(),
      supportedLocales: AppLocalizations.supportedLocales,
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      home: GalleryView(
        kind: kind,
        state: GalleryState.content([
          for (var i = 0; i < 20; i++)
            GalleryItem(
              id: '${kind.name}$i',
              name: 'Item $i',
              kind: kind,
              savedAt: DateTime.utc(2026),
            ),
        ]),
        scrollController: controllers[kind],
        now: DateTime.utc(2026),
        formats: DeviceFormats(region: 'US'),
      ),
    );

    await tester.pumpWidget(tab(GalleryItemKind.design));
    controllers[GalleryItemKind.design]!.jumpTo(300);
    await tester.pumpAndSettle();
    expect(height(tester), 113);

    // One frame each.
    await tester.pumpWidget(tab(GalleryItemKind.scan));
    expect(height(tester), 161);
    await tester.pumpAndSettle();
    await tester.pumpWidget(tab(GalleryItemKind.design));
    expect(height(tester), 113);
    await tester.pumpAndSettle();
    expect(height(tester), 113);

    await tester.pumpWidget(const SizedBox());
    for (final controller in controllers.values) {
      controller.dispose();
    }
  });
}
