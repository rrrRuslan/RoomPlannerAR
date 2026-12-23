import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_fab.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_connectivity.dart';

class _MockRepo extends Mock implements GalleryRepository {}

class _MockBridge extends Mock implements ArBridge {}

void main() {
  const supported = DeviceCapabilityProfile(
    arSupport: ArSupport.supported,
    arServices: ArServicesState.ready,
    depth: DepthSupport.unknown,
    designs: true,
    scanMethods: {ScanMethod.guidedCorners},
    occlusion: false,
  );
  late Completer<DeviceCapabilityProfile> check;
  late int opened;

  Future<void> pump(WidgetTester tester) async {
    check = Completer();
    opened = 0;
    final repo = _MockRepo();
    for (final kind in GalleryItemKind.values) {
      when(() => repo.list(kind)).thenAnswer(
        (_) async => [
          GalleryItem(
            id: kind.name,
            name: 'My ${kind.name}',
            kind: kind,
            savedAt: DateTime.utc(2026),
          ),
        ],
      );
    }
    final bridge = _MockBridge();
    when(bridge.readCapabilityProfile).thenAnswer((_) => check.future);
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
          home: GalleryScreen(onOpenComingSoon: () => opened++),
        ),
      ),
    );
    await tester.pump();
    await tester.pump();
  }

  const name = 'deviceSupport_onDeviceArSupportDetection';

  testWidgets('${name}_androidCheckInProgress', (tester) async {
    final semantics = tester.ensureSemantics();
    await pump(tester);
    expect(find.text('My design'), findsOneWidget);
    expect(find.bySemanticsLabel('Checking AR support'), findsOneWidget);
    // The button and the design card.
    expect(find.byType(CircularProgressIndicator), findsNWidgets(2));

    await tester.tap(find.byType(GalleryFab));
    await tester.tap(find.text('My design'));
    await tester.pump();
    expect(find.text('Add new design'), findsNothing);
    expect(opened, 0);
    // The card says that it cannot be opened.
    final card = find.bySemanticsLabel(RegExp('^My design, '));
    expect(
      tester.getSemantics(card),
      isSemantics(hasEnabledState: true, isEnabled: false),
    );
    semantics.dispose();
  });

  testWidgets('${name}_scanCardsOpenWhileChecking', (tester) async {
    await pump(tester);
    await tester.tap(find.text('Scans'));
    await tester.pump();
    // Only the button still shows progress.
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
    await tester.tap(find.text('My scan'));
    expect(opened, 1);
  });

  for (final (scenario, fails) in [
    ('checkEnds', false),
    ('checkFails', true),
  ]) {
    testWidgets('${name}_$scenario', (tester) async {
      await pump(tester);
      if (fails) {
        check.completeError(const CapabilityProfileException('boom'));
      } else {
        check.complete(supported);
      }
      await tester.pumpAndSettle();
      expect(find.byType(CircularProgressIndicator), findsNothing);
      await tester.tap(find.text('My design'));
      expect(opened, 1);
    });
  }
}
