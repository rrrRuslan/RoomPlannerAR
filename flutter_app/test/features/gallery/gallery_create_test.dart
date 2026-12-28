import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/coming_soon_screen.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_card.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_fab.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

class _MockRepo extends Mock implements GalleryRepository {}

class _MockBridge extends Mock implements ArBridge {}

void main() {
  late int opened;

  Future<void> pump(WidgetTester tester) async {
    opened = 0;
    final repo = _MockRepo();
    registerFallbackValue(GalleryItemKind.design);
    when(() => repo.list(any())).thenAnswer(
      (_) async => [
        GalleryItem(
          id: '1',
          name: 'Kitchen',
          kind: GalleryItemKind.design,
          savedAt: DateTime.utc(2026),
        ),
      ],
    );
    final bridge = _MockBridge();
    when(bridge.readCapabilityProfile).thenAnswer(
      (_) async => const DeviceCapabilityProfile(
        arSupport: ArSupport.supported,
        arServices: ArServicesState.notRequired,
        depth: DepthSupport.unsupported,
        designs: true,
        scanMethods: {},
        occlusion: false,
      ),
    );
    final router = GoRouter(
      routes: [
        GoRoute(
          path: '/',
          builder: (context, state) {
            void open() {
              opened++;
              context.push('/soon');
            }

            return GalleryScreen(onOpenComingSoon: open, onOpenGuide: open);
          },
        ),
        GoRoute(
          path: '/soon',
          builder: (context, state) => const ComingSoonScreen(),
        ),
      ],
    );
    addTearDown(router.dispose);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          galleryRepositoryProvider.overrideWithValue(repo),
          arBridgeProvider.overrideWithValue(bridge),
          connectivitySourceProvider.overrideWithValue(
            FakeConnectivitySource(),
          ),
        ],
        child: MaterialApp.router(
          theme: AppTheme.light(),
          supportedLocales: AppLocalizations.supportedLocales,
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          routerConfig: router,
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> back(WidgetTester tester) async {
    await tester.tap(find.text('Back'));
    await tester.pumpAndSettle();
  }

  testWidgets('gallery_galleryAccessibility_createMenuItemsAreButtons', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await pump(tester);
    await tester.tap(find.byType(GalleryFab));
    await tester.pumpAndSettle();
    for (final item in ['Add new design', 'Add new scan']) {
      expect(
        tester.getSemantics(find.text(item)),
        isSemantics(label: item, isButton: true, hasTapAction: true),
      );
    }
    semantics.dispose();
  });

  testWidgets('gallery_galleryMainScreen_guideOpensOnceWithoutStarting', (
    tester,
  ) async {
    await pump(tester);
    await tester.tap(find.byTooltip('Open guide'));
    await tester.tap(find.byTooltip('Open guide'));
    await tester.pump();
    // The button stays as it is: nothing is being started.
    expect(find.byType(CircularProgressIndicator), findsNothing);
    await tester.pumpAndSettle();
    expect(opened, 1);

    await back(tester);
    await tester.tap(find.byTooltip('Open guide'));
    await tester.pumpAndSettle();
    expect(opened, 2);
  });

  for (final item in ['Add new design', 'Add new scan']) {
    testWidgets('gallery_createActions_menuItemOpensStub_$item', (
      tester,
    ) async {
      await pump(tester);
      await tester.tap(find.byType(GalleryFab));
      await tester.pumpAndSettle();
      expect(find.text('Add new design'), findsOneWidget);
      expect(find.text('Add new scan'), findsOneWidget);

      await tester.tap(find.text(item));
      await tester.pumpAndSettle();
      expect(find.text('Not available yet'), findsOneWidget);
      await back(tester);
      expect(find.text('Kitchen'), findsOneWidget);
      expect(find.text(item), findsNothing);
    });
  }

  testWidgets('gallery_createActions_backAndOutsideTapCloseMenu', (
    tester,
  ) async {
    await pump(tester);
    await tester.tap(find.byType(GalleryFab));
    await tester.pumpAndSettle();
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.text('Add new scan'), findsNothing);
    expect(find.text('Kitchen'), findsOneWidget);

    await tester.tap(find.byType(GalleryFab));
    await tester.pumpAndSettle();
    await tester.tapAt(const Offset(20, 20));
    await tester.pumpAndSettle();
    expect(find.text('Add new scan'), findsNothing);
    expect(opened, 0);
  });

  testWidgets('gallery_createActions_doubleTapOpensOneScreen', (tester) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    await pump(tester);
    await tester.tap(find.byType(GalleryFab));
    await tester.tap(find.byType(GalleryFab));
    await tester.pump();
    expect(find.bySemanticsLabel('Starting'), findsOneWidget);
    await tester.pumpAndSettle();
    expect(opened, 1);
    await back(tester);
    // Usual again after the return.
    expect(find.bySemanticsLabel('Add new design'), findsOneWidget);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('gallery_createActions_iPhoneWithoutLidarStartsAtOnce', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    await pump(tester);
    await tester.tap(find.byType(GalleryFab));
    await tester.pumpAndSettle();
    expect(find.text('Add new scan'), findsNothing);
    expect(opened, 1);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('gallery_galleryItemCard_tapOpensStub', (tester) async {
    await pump(tester);
    await tester.tap(find.byType(GalleryCard));
    await tester.pumpAndSettle();
    expect(find.text('Not available yet'), findsOneWidget);
    expect(opened, 1);
  });
}
