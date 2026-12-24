import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_bottom_bar.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_header.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

class _MockRepo extends Mock implements GalleryRepository {}

class _MockBridge extends Mock implements ArBridge {}

List<GalleryItem> _items(GalleryItemKind kind, int count) => [
  for (var i = 0; i < count; i++)
    GalleryItem(
      id: '${kind.name}$i',
      name: '${kind.name} $i',
      kind: kind,
      savedAt: DateTime.utc(2026),
    ),
];

DeviceCapabilityProfile _profile({required bool lidar}) =>
    DeviceCapabilityProfile(
      arSupport: ArSupport.supported,
      arServices: ArServicesState.notRequired,
      depth: lidar ? DepthSupport.supported : DepthSupport.unsupported,
      designs: true,
      scanMethods: {if (lidar) ScanMethod.automaticLidar},
      occlusion: lidar,
    );

void main() {
  late _MockRepo repo;
  late _MockBridge bridge;

  setUp(() {
    repo = _MockRepo();
    bridge = _MockBridge();
    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) async => _items(GalleryItemKind.design, 20));
    when(() => repo.list(GalleryItemKind.scan))
        .thenAnswer((_) async => _items(GalleryItemKind.scan, 1));
  });

  Future<void> pump(WidgetTester tester) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          galleryRepositoryProvider.overrideWithValue(repo),
          arBridgeProvider.overrideWithValue(bridge),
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

  Finder tab(String label) => find.descendant(
    of: find.byType(GalleryBottomBar),
    matching: find.text(label),
  );

  Finder title(String text) => find.descendant(
    of: find.byType(GalleryHeader),
    matching: find.text(text),
  );

  double offset(WidgetTester tester) => tester
      .state<ScrollableState>(
        find.descendant(
          of: find.byType(CustomScrollView),
          matching: find.byType(Scrollable),
        ),
      )
      .position
      .pixels;

  testWidgets('gallery_designsAndScansTabs_switchToScans', (tester) async {
    await pump(tester);
    expect(title('Designs'), findsOneWidget);
    expect(find.text('20 items'), findsOneWidget);

    await tester.tap(tab('Scans'));
    await tester.pumpAndSettle();
    expect(title('Scans'), findsOneWidget);
    expect(find.text('1 item'), findsOneWidget);
    expect(find.text('scan 0'), findsOneWidget);
    expect(find.textContaining('design'), findsNothing);
  });

  testWidgets('gallery_designsAndScansTabs_eachTabKeepsItsScroll', (
    tester,
  ) async {
    await pump(tester);
    await tester.drag(find.byType(CustomScrollView), const Offset(0, -600));
    await tester.pumpAndSettle();
    final left = offset(tester);
    await tester.tap(tab('Scans'));
    await tester.pumpAndSettle();
    expect(offset(tester), 0);
    await tester.tap(tab('Designs'));
    await tester.pumpAndSettle();
    expect(offset(tester), left);

    await tester.tap(tab('Designs'));
    await tester.pumpAndSettle();
    expect(offset(tester), 0);
  });

  testWidgets('gallery_designsAndScansTabs_tabKeptAfterReturning', (
    tester,
  ) async {
    await pump(tester);
    await tester.tap(tab('Scans'));
    await tester.pumpAndSettle();
    final navigator = tester.state<NavigatorState>(find.byType(Navigator))
      ..push(MaterialPageRoute<void>(builder: (_) => const Scaffold()));
    await tester.pumpAndSettle();
    navigator.pop();
    await tester.pumpAndSettle();
    expect(title('Scans'), findsOneWidget);
    verify(() => repo.list(GalleryItemKind.scan)).called(2);
  });

  testWidgets('gallery_galleryAccessibility_selectedTab', (tester) async {
    final semantics = tester.ensureSemantics();
    await pump(tester);
    expect(
      tester.getSemantics(tab('Designs')),
      isSemantics(
        label: 'Designs',
        hint: 'Tab 1 of 2',
        role: SemanticsRole.tab,
        isSelected: true,
        hasEnabledState: true,
        isEnabled: true,
      ),
    );
    expect(
      tester.getSemantics(tab('Scans')),
      isSemantics(
        label: 'Scans',
        hint: 'Tab 2 of 2',
        isSelected: false,
        hasEnabledState: true,
        isEnabled: true,
      ),
    );
    semantics.dispose();
  });

  testWidgets('deviceSupport_scansModeAvailability_iPhoneWithLidar', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    when(bridge.readCapabilityProfile)
        .thenAnswer((_) async => _profile(lidar: true));
    await pump(tester);
    expect(tab('Scans'), findsOneWidget);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('deviceSupport_scansModeAvailability_iPhoneWithoutLidar', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    when(bridge.readCapabilityProfile)
        .thenAnswer((_) async => _profile(lidar: false));
    await pump(tester);
    expect(tab('Designs'), findsNothing);
    expect(
      find.textContaining(RegExp('scan', caseSensitive: false)),
      findsNothing,
    );
    verifyNever(() => repo.list(GalleryItemKind.scan));
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('deviceSupport_consistentCapabilityRules_profileCannotBeRead', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    when(bridge.readCapabilityProfile)
        .thenAnswer((_) async => throw const CapabilityProfileException('x'));
    await pump(tester);
    expect(tab('Designs'), findsNothing);
    expect(find.text('20 items'), findsOneWidget);
    debugDefaultTargetPlatformOverride = null;
  });
}
