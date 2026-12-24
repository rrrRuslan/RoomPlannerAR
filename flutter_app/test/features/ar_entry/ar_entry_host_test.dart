import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_entry_controller.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_entry_host.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_screen.dart';
import 'package:room_planner_ar/features/permissions/data/camera_permission_service.dart';
import 'package:room_planner_ar/features/permissions/domain/camera_status.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_ar_bridge.dart';
import '../../support/fake_camera.dart';
import '../../support/fake_connectivity.dart';

class _EmptyRepo extends Fake implements GalleryRepository {
  @override
  Future<List<GalleryItem>> list(GalleryItemKind kind) async => [];
}

void main() {
  late FakeArBridge bridge;
  late FakeCameraGateway camera;
  late List<GalleryItemKind> opened;
  late Completer<void> left;

  setUp(() {
    bridge = FakeArBridge();
    camera = FakeCameraGateway();
    opened = [];
  });

  Future<void> pump(WidgetTester tester) async {
    // In the zone of the test, or the pumps would not run what waits on them.
    bridge.installation = Completer();
    left = Completer();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          galleryRepositoryProvider.overrideWithValue(_EmptyRepo()),
          connectivitySourceProvider.overrideWithValue(
            FakeConnectivitySource(),
          ),
          arBridgeProvider.overrideWithValue(bridge),
          cameraGatewayProvider.overrideWithValue(camera),
          cameraPermissionProvider.overrideWith(
            (ref) => CameraPermissionService(
              gateway: camera,
              platform: defaultTargetPlatform == TargetPlatform.iOS
                  ? AppPlatform.ios
                  : AppPlatform.android,
              deniedMark: MemoryFlag(),
              refusedMark: MemoryFlag(),
            ),
          ),
          lowerAccuracyAcknowledgedProvider.overrideWithValue(MemoryFlag()),
        ],
        child: MaterialApp(
          theme: AppTheme.light(),
          supportedLocales: AppLocalizations.supportedLocales,
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          home: ArEntryHost(
            onOpenAr: (kind) {
              opened.add(kind);
              return left.future;
            },
            builder: (context, creating, create) =>
                GalleryScreen(creating: creating, onCreate: create),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> addDesign(WidgetTester tester) async {
    await tester.tap(find.byIcon(Icons.add));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Add new design'));
    // Not settled: the progress of the button spins while a step runs.
    for (var i = 0; i < 4; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
  }

  Future<void> back(WidgetTester tester) async {
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
  }

  testWidgets('permissions_explanationPrecedesTheFirstSystemRequest_grant', (
    tester,
  ) async {
    await pump(tester);
    await addDesign(tester);
    expect(find.text('Camera access'), findsOneWidget);
    expect(camera.requests, 0);

    await tester.tap(find.text('Continue'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 200));
    expect(camera.requests, 1);
    expect(opened, [GalleryItemKind.design]);
    expect(find.text('Camera access'), findsNothing);
  });

  testWidgets('permissions_explanationPrecedesTheFirstSystemRequest_back', (
    tester,
  ) async {
    await pump(tester);
    await addDesign(tester);
    await back(tester);
    expect(find.text('Camera access'), findsNothing);
    expect(camera.requests, 0);
    expect(opened, isEmpty);
  });

  testWidgets('permissions_explanationPrecedesTheFirstSystemRequest_iosHeld', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    bridge.profiles = [arProfile(services: ArServicesState.notRequired)];
    await pump(tester);
    await addDesign(tester);
    await back(tester);
    await tester.dragFrom(const Offset(2, 300), const Offset(600, 0));
    await tester.pumpAndSettle();
    expect(find.text('Camera access'), findsOneWidget);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('onboarding_lowerAccuracyWarningBeforeTheFirstArSession_exits', (
    tester,
  ) async {
    camera.now = const CameraFacts(granted: true);
    bridge.profiles = [arProfile(depth: DepthSupport.unsupported)];
    await pump(tester);
    await addDesign(tester);
    expect(find.text('Lower accuracy on this device'), findsOneWidget);
    // A tap beside it does nothing.
    await tester.tapAt(const Offset(5, 5));
    await tester.pumpAndSettle();
    expect(find.text('Got it'), findsOneWidget);
    await back(tester);
    expect(find.text('Got it'), findsNothing);
    expect(opened, isEmpty);
  });

  testWidgets('permissions_deniedPermissionOffersAWayToSettings_outsideTap', (
    tester,
  ) async {
    camera.now = const CameraFacts(restricted: true);
    await pump(tester);
    await addDesign(tester);
    expect(find.text('Camera is blocked'), findsOneWidget);
    await tester.tapAt(const Offset(5, 5));
    await tester.pumpAndSettle();
    expect(find.text('Camera is blocked'), findsNothing);
  });

  testWidgets('deviceSupport_unsupportedDeviceState_okGoesBack', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    bridge.profiles = [arProfile(support: ArSupport.unsupported)];
    await pump(tester);
    await addDesign(tester);
    expect(find.text('AR is not available'), findsOneWidget);
    // The main screen under it is out of reach of a screen reader.
    expect(find.semantics.byLabel('Add new design or scan'), findsNothing);
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    expect(find.text('AR is not available'), findsNothing);
    expect(find.text('There are no designs here!'), findsOneWidget);
    semantics.dispose();
  });

  testWidgets('gallery_createActions_progressWhileTheStepsRun', (tester) async {
    bridge.profiles = [arProfile(services: ArServicesState.notInstalled)];
    await pump(tester);
    await addDesign(tester);
    expect(find.bySemanticsLabel('Checking AR support'), findsOneWidget);
    await tester.tap(find.bySemanticsLabel('Checking AR support'));
    await tester.pump();
    expect(find.text('Add new design'), findsNothing);
    expect(bridge.installs, 1);

    bridge.installation.complete(ArServicesInstallResult.declined);
    await tester.pumpAndSettle();
    expect(find.text('AR services needed'), findsOneWidget);
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    expect(find.byIcon(Icons.add), findsOneWidget);
  });

  testWidgets('gallery_createActions_arScreenLeftAllowsTheNextAction', (
    tester,
  ) async {
    camera.now = const CameraFacts(granted: true);
    await pump(tester);
    await addDesign(tester);
    expect(opened, hasLength(1));
    left.complete();
    await tester.pumpAndSettle();
    left = Completer();
    await addDesign(tester);
    expect(opened, hasLength(2));
  });
}
