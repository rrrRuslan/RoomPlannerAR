import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/app/router.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_entry_controller.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/permissions/data/camera_permission_service.dart';
import 'package:room_planner_ar/features/permissions/domain/camera_status.dart';
import 'package:room_planner_ar/features/room_scan/data/scan_store.dart';
import 'package:room_planner_ar/features/room_scan/data/scan_thumbnail.dart';
import 'package:room_planner_ar/features/room_scan/domain/saved_scan.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_camera.dart';
import '../../support/fake_connectivity.dart';
import '../../support/fake_scan.dart';

void main() {
  late FakeScanBridge bridge;
  late FakeCameraGateway camera;
  late MemoryScanStore store;

  setUp(() {
    bridge = FakeScanBridge();
    camera = FakeCameraGateway()..now = const CameraFacts(granted: true);
    store = MemoryScanStore();
  });

  /// The app on its main screen, as on an iPhone.
  Future<void> pump(WidgetTester tester) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    final container = ProviderContainer(
      overrides: [
        galleryRepositoryProvider.overrideWithValue(
          SavedScansGalleryRepository(store, const EmptyGalleryRepository()),
        ),
        scanStoreProvider.overrideWithValue(store),
        scanThumbnailProvider.overrideWithValue((_) async => null),
        connectivitySourceProvider.overrideWithValue(FakeConnectivitySource()),
        arBridgeProvider.overrideWithValue(bridge),
        cameraGatewayProvider.overrideWithValue(camera),
        cameraPermissionProvider.overrideWith(
          (ref) => CameraPermissionService(
            gateway: camera,
            platform: AppPlatform.ios,
            deniedMark: MemoryFlag(),
            refusedMark: MemoryFlag(),
          ),
        ),
        lowerAccuracyAcknowledgedProvider.overrideWithValue(MemoryFlag()),
      ],
    );
    addTearDown(container.dispose);
    final router = container.read(appRouterProvider)..go(AppRoutes.gallery);
    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: container,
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

  /// Not settled: spinners never stop.
  Future<void> wait(WidgetTester tester) async {
    for (var i = 0; i < 8; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
  }

  Future<void> addScan(WidgetTester tester) async {
    await tester.tap(find.byIcon(Icons.add));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Add new scan'));
    await wait(tester);
  }

  Future<void> emit(WidgetTester tester, RoomScanState state) async {
    bridge.scan.emit(state);
    await wait(tester);
  }

  Future<void> tap(WidgetTester tester, String text) async {
    await tester.tap(find.text(text));
    await wait(tester);
  }

  Future<void> back(WidgetTester tester) async {
    await tester.binding.handlePopRoute();
    await wait(tester);
  }

  Future<void> preview(WidgetTester tester) async {
    await addScan(tester);
    await emit(tester, RoomScanCompleted(sampleRoomModel));
  }

  /// On the main screen, on Scans, with the scan closed.
  void expectLeft(WidgetTester tester) {
    expect(bridge.scan.isClosed, isTrue);
    expect(find.text('Scans'), findsWidgets);
    expect(find.text('Scan preview'), findsNothing);
    debugDefaultTargetPlatformOverride = null;
  }

  testWidgets('roomScan_startANewScan_scanStartsOnIPhoneWithLidar', (
    tester,
  ) async {
    await pump(tester);
    await addScan(tester);
    expect(find.text('Starting'), findsOneWidget);

    await emit(tester, const RoomScanReady());
    expect(find.text('For the best results…'), findsOneWidget);
    expect(bridge.scan.commands, isEmpty);
    await tap(tester, 'Cancel');
    expectLeft(tester);
    expect(store.saves, 0);
  });

  testWidgets('roomScan_startANewScan_cameraDenied', (tester) async {
    camera
      ..now = const CameraFacts()
      ..after = const CameraFacts(denied: true);
    await pump(tester);
    await addScan(tester);
    await tap(tester, 'Continue');

    // On iOS the dialog comes with the next attempt, not at once.
    camera.now = const CameraFacts(denied: true);
    await addScan(tester);
    expect(
      find.text('To scan a room, allow camera access in Settings.'),
      findsOneWidget,
    );
    expect(bridge.scans, isEmpty);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('roomScan_scanSessionStartStates_cameraIsBusy', (tester) async {
    await pump(tester);
    await addScan(tester);
    await emit(
      tester,
      const RoomScanStartFailed(RoomScanStartError.cameraUnavailable),
    );
    expect(find.text('Could not start scanning'), findsOneWidget);

    await tap(tester, 'Retry');
    expect(bridge.scan.commands, ['restart']);
    expect(find.text('Starting'), findsOneWidget);

    await emit(
      tester,
      const RoomScanStartFailed(RoomScanStartError.cameraUnavailable),
    );
    await tap(tester, 'Close');
    expectLeft(tester);
  });

  testWidgets(
    'roomScan_automaticRoomCaptureOnIPhoneWithLidar_finishAfterFirstWall',
    (tester) async {
      await pump(tester);
      await addScan(tester);
      await emit(tester, const RoomScanReady());
      await tap(tester, 'Start');
      expect(bridge.scan.commands, ['start']);
      expect(find.text('Get Scan'), findsNothing);
      expect(find.text('Cancel'), findsOneWidget);
      expect(
        find.text('Point the camera at the top edge of a wall'),
        findsOneWidget,
      );

      bridge.scan.emitAutomatic(hasWall: true);
      await wait(tester);
      expect(
        find.text('Point the camera at the top edge of a wall'),
        findsNothing,
      );
      await tap(tester, 'Get Scan');
      expect(bridge.scan.commands, ['start', 'finish']);
      expect(find.text('Processing scan'), findsOneWidget);
      // Nothing to go back to while it runs.
      await back(tester);
      expect(find.text('Processing scan'), findsOneWidget);
      expect(bridge.scan.isClosed, isFalse);
      debugDefaultTargetPlatformOverride = null;
    },
  );

  testWidgets('roomScan_scanningGuidanceHints_conditionResolved', (
    tester,
  ) async {
    await pump(tester);
    await addScan(tester);
    for (final (hint, text) in [
      (RoomScanHint.lowLight, 'Turn on the lights'),
      (RoomScanHint.fastMotion, 'Slow down'),
      (
        RoomScanHint.lowTexture,
        'Point the camera at a surface with more detail',
      ),
      (RoomScanHint.tooClose, 'Move farther away'),
      (RoomScanHint.tooFar, 'Move closer to the wall'),
      (RoomScanHint.recoveringTracking, 'Move your phone slowly'),
    ]) {
      bridge.scan.emitAutomatic(hasWall: true, hint: hint);
      await wait(tester);
      expect(find.text(text), findsOneWidget);
      bridge.scan.emitAutomatic(hasWall: true);
      await wait(tester);
      expect(find.text(text), findsNothing);
      expect(find.text('Get Scan'), findsOneWidget);
    }
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('roomScan_cancelScanning_cancelOnIos', (tester) async {
    await pump(tester);
    await addScan(tester);
    bridge.scan.emitAutomatic(hasWall: true);
    await wait(tester);
    await tap(tester, 'Cancel');

    expectLeft(tester);
    expect(store.saves, 0);
  });

  testWidgets('roomScan_scanInterruption_restartStartsFromNothing', (
    tester,
  ) async {
    await pump(tester);
    await addScan(tester);
    await emit(tester, const RoomScanInterrupted(trackingLost: true));
    expect(find.text('Scan interrupted'), findsOneWidget);
    expect(find.text('Your scan was not saved. Start again.'), findsOneWidget);

    await tap(tester, 'Restart');
    expect(bridge.scan.commands, ['restart']);
    await emit(tester, const RoomScanInterrupted());
    await tap(tester, 'Close');
    expectLeft(tester);
  });

  testWidgets('roomScan_scanResultPreview_previewShownAndCloseAsks', (
    tester,
  ) async {
    await pump(tester);
    await preview(tester);
    for (final text in ['Scan preview', 'Restart', 'Done', 'Close']) {
      expect(find.text(text), findsOneWidget);
    }
    expect(
      find.bySemanticsLabel('Room plan, 4 walls, 1 door, 1 window'),
      findsOneWidget,
    );

    await tap(tester, 'Close');
    expect(find.text('Discard scan?'), findsOneWidget);
    await tap(tester, 'Cancel');
    expect(find.text('Scan preview'), findsOneWidget);
    await tap(tester, 'Close');
    await tap(tester, 'Discard');
    expectLeft(tester);
    expect(store.saves, 0);
  });

  testWidgets('roomScan_scanResultPreview_iosBackGestureInPreview', (
    tester,
  ) async {
    await pump(tester);
    await preview(tester);
    await tester.dragFrom(const Offset(2, 300), const Offset(600, 0));
    await wait(tester);

    expect(find.text('Scan preview'), findsOneWidget);
    expect(find.text('Discard scan?'), findsNothing);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('roomScan_scanResultPreview_closeAfterProcessingError', (
    tester,
  ) async {
    await pump(tester);
    await addScan(tester);
    await emit(tester, const RoomScanProcessingFailed());
    expect(find.text('Could not process the scan'), findsOneWidget);
    expect(find.text('Restart'), findsOneWidget);

    await tap(tester, 'Close');
    expect(find.text('Discard scan?'), findsNothing);
    expectLeft(tester);
  });

  testWidgets('roomScan_restartScan_restartFromPreview', (tester) async {
    await pump(tester);
    await preview(tester);
    await tap(tester, 'Restart');

    expect(bridge.scan.commands, ['restart']);
    expect(find.text('Discard scan?'), findsNothing);
    expect(find.text('Starting'), findsOneWidget);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('roomScan_scanName_nameTooShort', (tester) async {
    await pump(tester);
    await preview(tester);
    await tap(tester, 'Done');
    expect(find.text('Name of scan'), findsOneWidget);

    await tester.enterText(find.byType(TextField), '  ab ');
    await tap(tester, 'Save');
    const error = 'The field must contain from 3 to 30 characters';
    expect(find.text(error), findsOneWidget);
    expect(
      tester.widget<EditableText>(find.byType(EditableText)).focusNode.hasFocus,
      isTrue,
    );
    expect(store.saves, 0);
    await tester.enterText(find.byType(TextField), 'abc');
    await wait(tester);
    expect(find.text(error), findsNothing);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('roomScan_scanName_pastedTextTooLongAndClear', (tester) async {
    await pump(tester);
    await preview(tester);
    await tap(tester, 'Done');

    await tester.enterText(find.byType(TextField), '0123456789' * 4);
    await wait(tester);
    final field = tester.widget<TextField>(find.byType(TextField));
    expect(field.controller!.text, '0123456789' * 3);
    await tester.tap(find.byTooltip('Clear name'));
    await wait(tester);
    expect(field.controller!.text, isEmpty);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('roomScan_scanName_cancelNaming', (tester) async {
    await pump(tester);
    await preview(tester);
    await tap(tester, 'Done');
    await tap(tester, 'Cancel');

    expect(find.text('Name of scan'), findsNothing);
    expect(find.text('Scan preview'), findsOneWidget);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('roomScan_saveScanOnDevice_scanSaved', (tester) async {
    await pump(tester);
    await preview(tester);
    await tap(tester, 'Done');
    await tester.enterText(find.byType(TextField), '  Kitchen  ');
    await tap(tester, 'Save');
    await tester.pumpAndSettle();

    expect(store.saved.values.single.scan.name, 'Kitchen');
    expect(find.text('Kitchen'), findsOneWidget);
    expect(find.text('1 item'), findsOneWidget);
    expectLeft(tester);
  });

  testWidgets('roomScan_saveScanOnDevice_doubleTapOnSave', (tester) async {
    store.hold = Completer();
    await pump(tester);
    await preview(tester);
    await tap(tester, 'Done');
    await tester.enterText(find.byType(TextField), 'Kitchen');
    await tap(tester, 'Save');

    // "Save" shows progress now; nothing closes the dialog.
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.tap(find.byType(TextButton).last, warnIfMissed: false);
    await back(tester);
    expect(find.text('Name of scan'), findsOneWidget);
    expect(store.saves, 1);

    store.hold!.complete();
    await wait(tester);
    await tester.pumpAndSettle();
    expect(store.saved, hasLength(1));
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('roomScan_unsavedResultAcrossBackgrounding_previewOrNaming', (
    tester,
  ) async {
    await pump(tester);
    await preview(tester);
    await tap(tester, 'Done');
    await tester.enterText(find.byType(TextField), 'Kitchen');

    for (final state in [
      AppLifecycleState.inactive,
      AppLifecycleState.hidden,
      AppLifecycleState.paused,
      AppLifecycleState.hidden,
      AppLifecycleState.inactive,
      AppLifecycleState.resumed,
    ]) {
      tester.binding.handleAppLifecycleStateChanged(state);
    }
    await wait(tester);

    expect(find.text('Name of scan'), findsOneWidget);
    expect(find.text('Kitchen'), findsOneWidget);
    await tap(tester, 'Cancel');
    expect(find.text('Scan preview'), findsOneWidget);
    debugDefaultTargetPlatformOverride = null;
  });

  for (final (failure, message) in [
    (
      ScanSaveFailure.noSpace,
      'Not enough storage space. Free up space and try again.',
    ),
    (ScanSaveFailure.other, 'Could not save the scan. Please try again.'),
  ]) {
    testWidgets('roomScan_saveScanOnDevice_retryAfter_${failure.name}', (
      tester,
    ) async {
      store.failure = failure;
      await pump(tester);
      await preview(tester);
      await tap(tester, 'Done');
      await tester.enterText(find.byType(TextField), 'Kitchen');
      await tap(tester, 'Save');
      expect(find.text(message), findsOneWidget);
      expect(find.text('Kitchen'), findsOneWidget);
      expect(store.saved, isEmpty);

      store.failure = null;
      await tap(tester, 'Save');
      await tester.pumpAndSettle();
      expect(store.saved, hasLength(1));
      expectLeft(tester);
    });
  }
}
