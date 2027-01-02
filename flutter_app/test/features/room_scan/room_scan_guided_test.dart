import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/app/router.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_entry_controller.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/permissions/data/camera_permission_service.dart';
import 'package:room_planner_ar/features/permissions/domain/camera_status.dart';
import 'package:room_planner_ar/features/room_scan/data/scan_store.dart';
import 'package:room_planner_ar/features/room_scan/data/scan_thumbnail.dart';
import 'package:room_planner_ar/features/room_scan/domain/length_input.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/fake_camera.dart';
import '../../support/fake_connectivity.dart';
import '../../support/fake_scan.dart';

const _door = ScanOpening(
  id: 'door',
  wallIndex: 0,
  type: OpeningType.door,
  offset: 0.5,
  width: 0.9,
  height: 2.1,
);

const _window = ScanOpening(
  id: 'window',
  wallIndex: 1,
  type: OpeningType.window,
  offset: 1,
  width: 1.2,
  height: 1.1,
  sillHeight: 0.9,
);

GuidedCapture _corners(int count, [CornerReticle reticle = .ready]) =>
    GuidedCapture(
      step: CornersStep(reticle),
      cornerCount: count,
      wallLengths: [for (var i = 1; i < count; i++) 3.0 + i],
    );

GuidedCapture _outline({
  WallHeight wallHeight = const WallHeight(2.5),
  List<ScanOpening> openings = const [],
}) => GuidedCapture(
  step: const OutlineStep(),
  cornerCount: 4,
  wallLengths: const [4, 3, 4, 3],
  wallHeight: wallHeight,
  openings: openings,
);

void main() {
  late FakeScanBridge bridge;
  late FakeCameraGateway camera;
  late MemoryScanStore store;

  setUp(() {
    bridge = FakeScanBridge([
      const DeviceCapabilityProfile(
        arSupport: ArSupport.supported,
        arServices: ArServicesState.ready,
        depth: DepthSupport.unsupported,
        designs: true,
        scanMethods: {ScanMethod.guidedCorners},
        occlusion: false,
      ),
    ])..guided = true;
    camera = FakeCameraGateway()..now = const CameraFacts(granted: true);
    store = MemoryScanStore();
  });

  /// The app on its main screen, as on an Android phone.
  Future<void> pump(
    WidgetTester tester, {
    String region = 'DE',
    bool acknowledged = true,
  }) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.android;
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
            platform: AppPlatform.android,
            deniedMark: MemoryFlag(),
            refusedMark: MemoryFlag(),
          ),
        ),
        lowerAccuracyAcknowledgedProvider.overrideWithValue(
          MemoryFlag(acknowledged),
        ),
        deviceFormattingProvider.overrideWithValue(
          DeviceFormats(region: region),
        ),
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

  Future<void> emit(WidgetTester tester, GuidedCapture capture) async {
    bridge.scan.emitGuided(capture);
    await wait(tester);
  }

  Future<void> scanning(
    WidgetTester tester,
    GuidedCapture capture, {
    String region = 'DE',
  }) async {
    await pump(tester, region: region);
    await addScan(tester);
    await emit(tester, capture);
  }

  Future<void> tapOn(WidgetTester tester, Finder finder) async {
    await tester.tap(finder);
    await wait(tester);
  }

  Future<void> tap(WidgetTester tester, String text) =>
      tapOn(tester, find.text(text));

  Future<void> back(WidgetTester tester) async {
    await tester.binding.handlePopRoute();
    await wait(tester);
  }

  /// The binding asks for it before the test ends.
  void done() => debugDefaultTargetPlatformOverride = null;

  /// On the main screen, on Scans, with the scan closed.
  void expectLeft(WidgetTester tester) {
    expect(bridge.scan.isClosed, isTrue);
    expect(find.text('Scans'), findsWidgets);
    done();
  }

  Finder field(String label) => find.descendant(
    of: find.bySemanticsLabel(label),
    matching: find.byType(TextField),
  );

  bool enabled(WidgetTester tester, String button) =>
      tester
          .widget<TextButton>(find.widgetWithText(TextButton, button))
          .onPressed !=
      null;

  testWidgets('roomScan_startANewScan_scanStartsOnAndroidWithoutDepthApi', (
    tester,
  ) async {
    await pump(tester, acknowledged: false);
    await addScan(tester);
    expect(find.text('Lower accuracy on this device'), findsOneWidget);
    expect(bridge.scans, isEmpty);
    await tap(tester, 'Got it');
    expect(bridge.units, ScanUnits.metric);

    bridge.scan.emit(const RoomScanReady());
    await wait(tester);
    expect(find.text('Walk to each corner of the room.'), findsOneWidget);
    expect(find.text('Aim where the floor meets the walls.'), findsOneWidget);
    await tap(tester, 'Start');
    expect(bridge.scan.commands, ['start']);
    expect(find.text('Aim at a corner on the floor, then tap +'), findsNothing);
    expect(find.text('Move your phone slowly over the floor'), findsOneWidget);

    // The lengths over the camera are drawn with the texts of the app.
    final labels = bridge.scan.guided.labels!;
    expect(labels.decimalSeparator, ',');
    expect(labels.meters, '{value} m');
    expect(labels.feetAndInches, '{feet} ft {inches} in');
    done();
  });

  testWidgets('roomScan_startANewScan_cameraDeniedOffersSettings', (
    tester,
  ) async {
    camera
      ..now = const CameraFacts()
      ..after = const CameraFacts(denied: true);
    await pump(tester);
    await addScan(tester);
    await tap(tester, 'Continue');

    expect(
      find.text('To scan a room, allow camera access in Settings.'),
      findsOneWidget,
    );
    expect(bridge.scans, isEmpty);
    done();
  });

  testWidgets('roomScan_guidedCornerCapture_closedOutline', (tester) async {
    final haptics = <Object?>[];
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      SystemChannels.platform,
      (call) async {
        if (call.method == 'HapticFeedback.vibrate') haptics.add(call);
        return null;
      },
    );
    await scanning(tester, _corners(3));
    await tapOn(tester, find.byIcon(Icons.add));
    expect(bridge.scan.commands, ['mark']);

    await emit(tester, _corners(4, CornerReticle.closesOutline));
    expect(find.text('Tap to close the room'), findsOneWidget);
    expect(haptics, hasLength(1));
    await tapOn(tester, find.byIcon(Icons.check));

    await emit(tester, _outline());
    expect(find.text('Room outline ready'), findsOneWidget);
    expect(find.byIcon(Icons.add), findsNothing);
    expect(find.text('2,50'), findsOneWidget);
    done();
  });

  testWidgets('roomScan_guidedCornerCapture_floorNotDetected', (tester) async {
    await scanning(tester, const GuidedCapture());
    bridge.scan.guided.markProblem = MarkProblem.floorNotFound;
    await tapOn(tester, find.byIcon(Icons.add));

    expect(find.text('Move your phone slowly over the floor'), findsOneWidget);
    expect(find.text('Undo'), findsNothing);
    done();
  });

  testWidgets('roomScan_guidedCornerCapture_undoLastCorner', (tester) async {
    await scanning(tester, _corners(4));
    await tap(tester, 'Undo');
    expect(bridge.scan.commands, ['undo']);

    await emit(tester, _corners(0));
    expect(find.text('Undo'), findsNothing);
    done();
  });

  testWidgets('roomScan_guidedCornerCapture_tooFewCorners', (tester) async {
    await scanning(tester, _corners(2));
    bridge.scan.guided.markProblem = MarkProblem.tooFewCorners;
    await tapOn(tester, find.byIcon(Icons.add));
    expect(find.text('You need at least 3 corners'), findsOneWidget);

    await tester.pump(const Duration(seconds: 4));
    await tester.pump();
    expect(find.text('You need at least 3 corners'), findsNothing);
    expect(
      find.text('Aim at a corner on the floor, then tap +'),
      findsOneWidget,
    );
    done();
  });

  for (final (name, problem) in [
    ('crossingWalls', MarkProblem.wallsCross),
    ('wallTooShort', MarkProblem.wallTooShort),
  ]) {
    testWidgets('roomScan_guidedCornerCapture_$name', (tester) async {
      await scanning(tester, _corners(3));
      bridge.scan.guided.markProblem = problem;
      await tapOn(tester, find.byIcon(Icons.add));

      expect(find.text("Walls can't cross or be too short"), findsOneWidget);
      done();
    });
  }

  testWidgets(
    'roomScan_guidedCornerCapture_finishUnavailableBeforeOutlineIsClosed',
    (tester) async {
      await scanning(tester, _corners(3));
      expect(find.text('Finish'), findsNothing);
      expect(find.text('Add opening'), findsNothing);
      done();
    },
  );

  testWidgets(
    'roomScan_guidedCornerCapture_finishUnavailableWithInvalidHeight',
    (tester) async {
      await scanning(tester, _outline());
      await tester.enterText(field('Wall height, meters'), '1.2');
      await wait(tester);
      expect(bridge.scan.guided.wallHeight, 1.2);

      await emit(
        tester,
        _outline(
          wallHeight: const WallHeight(null, problem: HeightProblem.outOfRange),
        ),
      );
      expect(find.text('Enter a height from 1,50 to 6,00 m'), findsOneWidget);
      // What was typed stays.
      expect(find.text('1.2'), findsOneWidget);
      expect(enabled(tester, 'Finish'), isFalse);
      await tap(tester, 'Finish');
      expect(bridge.scan.commands, isNot(contains('finish')));
      done();
    },
  );

  testWidgets('roomScan_guidedCornerCapture_finishOpensPreview', (
    tester,
  ) async {
    await scanning(tester, _outline());
    await tester.tap(find.text('Finish'));
    await tester.pump();
    expect(find.text('Processing scan'), findsOneWidget);
    // The result of Android is there at once, and is not shown yet.
    bridge.scan.emit(RoomScanCompleted(sampleRoomModel));
    await tester.pump(const Duration(milliseconds: 900));
    expect(find.text('Processing scan'), findsOneWidget);
    await back(tester);
    expect(bridge.scan.isClosed, isFalse);

    await wait(tester);
    expect(find.text('Scan preview'), findsOneWidget);
    done();
  });

  testWidgets('roomScan_wallHeightInGuidedCapture_defaultHeightAccepted', (
    tester,
  ) async {
    await scanning(
      tester,
      _outline(wallHeight: const WallHeight(96 * metersPerInch)),
      region: 'US',
    );
    expect(bridge.units, ScanUnits.imperial);
    expect(find.text('8'), findsOneWidget);
    expect(find.text('0'), findsOneWidget);
    await tap(tester, 'Finish');
    expect(bridge.scan.commands, ['finish']);
    done();
  });

  testWidgets('roomScan_wallHeightInGuidedCapture_metricHeightBoundaries', (
    tester,
  ) async {
    await scanning(tester, _outline());
    // A point and a comma both separate decimals, in any region.
    for (final (text, meters) in [('1,5', 1.5), ('6.00', 6.0), ('', null)]) {
      await tester.enterText(field('Wall height, meters'), text);
      await wait(tester);
      expect(bridge.scan.guided.wallHeight, meters, reason: text);
    }
    await tester.enterText(field('Wall height, meters'), '2,4');
    await tester.enterText(field('Wall height, meters'), '2,4,');
    await tester.enterText(field('Wall height, meters'), '2x');
    await wait(tester);
    expect(find.text('2,4'), findsOneWidget);
    done();
  });

  testWidgets('roomScan_wallHeightInGuidedCapture_imperialHeightBoundaries', (
    tester,
  ) async {
    await scanning(tester, _outline(), region: 'US');
    await tester.enterText(field('Wall height, feet'), '19');
    await tester.enterText(field('Wall height, inches'), '8');
    await wait(tester);
    expect(bridge.scan.guided.wallHeight, closeTo(236 * metersPerInch, 1e-9));
    await tester.enterText(field('Wall height, inches'), '12');
    await wait(tester);
    expect(bridge.scan.guided.wallHeight, isNull);

    await emit(
      tester,
      _outline(
        wallHeight: const WallHeight(null, problem: HeightProblem.outOfRange),
      ),
    );
    expect(
      find.text('Enter a height from 4 ft 11 in to 19 ft 8 in'),
      findsOneWidget,
    );
    expect(enabled(tester, 'Finish'), isFalse);
    done();
  });

  testWidgets('roomScan_wallHeightInGuidedCapture_heightLowerThanAnOpening', (
    tester,
  ) async {
    await scanning(
      tester,
      _outline(
        wallHeight: const WallHeight(
          2,
          problem: HeightProblem.lowerThanOpening,
        ),
        openings: [_door],
      ),
    );
    expect(
      find.text('The walls must be at least as high as the openings'),
      findsOneWidget,
    );
    expect(enabled(tester, 'Finish'), isFalse);
    done();
  });

  testWidgets('roomScan_openingsInGuidedCapture_doorAdded', (tester) async {
    await scanning(tester, _outline());
    await tap(tester, 'Add opening');
    expect(find.text('Window'), findsOneWidget);
    await tap(tester, 'Door');
    expect(bridge.scan.commands, ['addOpening']);
    expect(find.text('Room outline ready'), findsNothing);
    expect(
      find.text('Aim at one corner of the door, then tap +'),
      findsOneWidget,
    );

    await emit(
      tester,
      _outline().copyWith(
        step: const MarkingOpeningStep(
          type: OpeningType.door,
          isFirstCornerMarked: true,
          isOnWall: true,
        ),
      ),
    );
    expect(find.text('Aim at the opposite corner, then tap +'), findsOneWidget);
    await emit(
      tester,
      _outline().copyWith(
        step: const EditingOpeningStep(opening: _door, isNew: true),
      ),
    );
    expect(find.text('0,90'), findsOneWidget);
    expect(find.text('2,10'), findsOneWidget);
    expect(find.text('Sill height'), findsNothing);
    expect(find.text('Delete'), findsNothing);
    await tester.enterText(field('Width, meters'), '0.8');
    await tap(tester, 'Save');
    expect(bridge.scan.commands.last, 'saveOpening');

    await emit(tester, _outline(openings: [_door]));
    expect(find.text('Door · 0,90 × 2,10 m'), findsOneWidget);
    done();
  });

  testWidgets('roomScan_openingsInGuidedCapture_openingDeleted', (
    tester,
  ) async {
    await scanning(tester, _outline(openings: [_window]), region: 'US');
    await tap(tester, 'Window · 3 ft 11 in × 3 ft 7 in');
    expect(bridge.scan.commands, ['editOpening']);
    expect(find.text('Sill height'), findsOneWidget);
    await tap(tester, 'Delete');
    expect(bridge.scan.commands, ['editOpening', 'deleteOpening']);
    expect(find.text('Sill height'), findsNothing);
    done();
  });

  for (final (name, problem, message) in [
    (
      'openingDoesNotFitTheWall',
      OpeningProblem.doesNotFitWall,
      'The opening must fit on the wall',
    ),
    ('overlappingOpenings', OpeningProblem.overlaps, "Openings can't overlap"),
  ]) {
    testWidgets('roomScan_openingsInGuidedCapture_$name', (tester) async {
      await scanning(tester, _outline(openings: [_window]));
      await tap(tester, 'Window · 1,20 × 1,10 m');
      bridge.scan.guided.openingProblem = problem;
      await tap(tester, 'Save');
      expect(find.text(message), findsOneWidget);

      // A change takes the reason away.
      await tester.enterText(field('Width, meters'), '0.5');
      await wait(tester);
      expect(find.text(message), findsNothing);
      // "Back" closes the sheet only.
      await back(tester);
      expect(bridge.scan.commands.last, 'cancelOpening');
      expect(find.text('Room outline ready'), findsOneWidget);
      done();
    });
  }

  testWidgets('roomScan_openingsInGuidedCapture_openingCancelledWhileMarking', (
    tester,
  ) async {
    await scanning(tester, _outline());
    await tap(tester, 'Add opening');
    await back(tester);
    expect(find.text('Door'), findsNothing);
    await tap(tester, 'Add opening');
    await tap(tester, 'Opening');
    await tapOn(tester, find.byIcon(Icons.close));

    expect(bridge.scan.commands, ['addOpening', 'cancelOpening']);
    expect(find.text('Room outline ready'), findsOneWidget);
    expect(bridge.scan.isClosed, isFalse);
    done();
  });

  testWidgets('roomScan_openingsInGuidedCapture_cornerUndoneRemovesThem', (
    tester,
  ) async {
    await scanning(tester, _outline(openings: [_door]));
    bridge.scan.guided.removedOpenings = 1;
    await tap(tester, 'Undo');
    await emit(tester, _corners(4, CornerReticle.closesOutline));

    expect(find.text('Openings on that wall were removed'), findsOneWidget);
    await tester.pump(const Duration(seconds: 4));
    done();
  });

  testWidgets('roomScan_scanningGuidanceHints_conditionResolved', (
    tester,
  ) async {
    await scanning(tester, _corners(1));
    bridge.scan.emitGuided(_corners(1), hint: RoomScanHint.fastMotion);
    await wait(tester);
    // One message at a time: the hint is instead of the step.
    expect(find.text('Slow down'), findsOneWidget);
    expect(find.text('Aim at a corner on the floor, then tap +'), findsNothing);

    await emit(tester, _corners(1));
    expect(find.text('Slow down'), findsNothing);
    expect(find.text('Undo'), findsOneWidget);
    done();
  });

  testWidgets('roomScan_cancelScanning_androidExitWithCornersConfirmed', (
    tester,
  ) async {
    await scanning(tester, _corners(1));
    await tapOn(tester, find.byIcon(Icons.close));
    expect(find.text('The corners you marked will be lost.'), findsOneWidget);
    await tap(tester, 'Discard');

    expect(store.saves, 0);
    expectLeft(tester);
  });

  testWidgets('roomScan_cancelScanning_androidExitDeclined', (tester) async {
    await scanning(tester, _corners(2));
    await back(tester);
    await tap(tester, 'Keep scanning');

    expect(bridge.scan.isClosed, isFalse);
    expect(find.text('Undo'), findsOneWidget);
    done();
  });

  testWidgets('roomScan_cancelScanning_androidExitWithoutCorners', (
    tester,
  ) async {
    await scanning(tester, _corners(0));
    await back(tester);
    expectLeft(tester);
  });

  testWidgets('roomScan_scanInterruption_appSentToBackground', (tester) async {
    await scanning(tester, _corners(3));
    await back(tester);
    expect(find.text('Discard scan?'), findsOneWidget);
    bridge.scan.emit(const RoomScanInterrupted());
    await wait(tester);

    // The dialog goes with the scan.
    expect(find.text('Discard scan?'), findsNothing);
    expect(find.text('Scan interrupted'), findsOneWidget);
    await tap(tester, 'Restart');
    expect(bridge.scan.commands, ['restart']);
    done();
  });

  testWidgets('roomScan_restartScan_emptyResultAfterInterruption', (
    tester,
  ) async {
    await scanning(tester, _outline());
    await tester.enterText(field('Wall height, meters'), '3');
    bridge.scan.emit(const RoomScanInterrupted());
    await wait(tester);
    await tap(tester, 'Restart');
    await emit(tester, _outline());

    // Nothing of the lost scan is left.
    expect(find.text('2,50'), findsOneWidget);
    done();
  });

  testWidgets('roomScan_guidedCornerCapture_screenReaderHearsCornersAndWalls', (
    tester,
  ) async {
    final handle = tester.ensureSemantics();
    await scanning(tester, const GuidedCapture());
    expect(
      tester.getSemantics(find.bySemanticsLabel('Mark corner')),
      isSemantics(isButton: true, isEnabled: false, hasTapAction: true),
    );
    await emit(tester, _corners(0));
    expect(find.bySemanticsLabel('Floor found'), findsOneWidget);
    await emit(tester, _corners(2));
    expect(
      find.bySemanticsLabel('Corner 2 marked. Wall length 4,00 m'),
      findsOneWidget,
    );
    await emit(tester, _corners(3, CornerReticle.closesOutline));
    expect(
      find.bySemanticsLabel(
        'Corner 3 marked. Wall length 5,00 m. Ready to close the room',
      ),
      findsOneWidget,
    );
    expect(find.bySemanticsLabel('Close room'), findsOneWidget);
    expect(find.bySemanticsLabel('Undo last corner'), findsOneWidget);
    expect(find.bySemanticsLabel('Cancel scan'), findsOneWidget);
    handle.dispose();
    done();
  });

  testWidgets('roomScan_guidedCornerCapture_largeFontWithTheKeyboard', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(640, 1280);
    tester.view.devicePixelRatio = 2;
    tester.platformDispatcher.textScaleFactorTestValue = 2;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearAllTestValues);
    await pump(tester);
    await tester.tap(find.byIcon(Icons.add));
    await tester.pumpAndSettle();
    await tester.ensureVisible(find.text('Add new scan'));
    await tester.tap(find.text('Add new scan'));
    await wait(tester);
    await emit(tester, _corners(2));
    await emit(tester, _outline(openings: [_door]));
    tester.view.viewInsets = const FakeViewPadding(bottom: 600);
    await wait(tester);
    expect(tester.takeException(), isNull);
    expect(field('Wall height, meters'), findsOneWidget);

    await emit(
      tester,
      _outline().copyWith(
        step: const EditingOpeningStep(opening: _window, isNew: false),
      ),
    );
    expect(tester.takeException(), isNull);
    done();
  });
}
