import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_alert_dialog.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/room_scan/domain/guided_form.dart';
import 'package:room_planner_ar/features/room_scan/domain/length_input.dart';
import 'package:room_planner_ar/features/room_scan/presentation/guided_actions.dart';
import 'package:room_planner_ar/features/room_scan/presentation/room_scan_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/icon_font.dart';

/// Stands for the camera: a dim room. The reticle and the walls are native.
const _camera = DecoratedBox(
  decoration: BoxDecoration(
    gradient: LinearGradient(
      begin: Alignment.topCenter,
      end: Alignment.bottomCenter,
      colors: [Color(0xFF5B6470), Color(0xFF2B2620)],
    ),
  ),
);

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

class _NoActions implements GuidedActions {
  @override
  dynamic noSuchMethod(Invocation invocation) => Future<void>.value();
}

const _metric = GuidedForm(imperial: false);
const _imperial = GuidedForm(imperial: true);

LengthInput _length(double meters, {bool imperial = false}) => LengthInput.of(
  meters,
  imperial: imperial,
  formats: DeviceFormats(region: imperial ? 'US' : 'DE'),
);

Widget _view(RoomScanState state, {GuidedForm form = _metric}) => RoomScanView(
  state: state,
  camera: _camera,
  formats: DeviceFormats(region: form.imperial ? 'US' : 'DE'),
  guided: form,
  actions: _NoActions(),
  onClose: () {},
  onExit: () {},
  onStart: () {},
  onFinish: () {},
  onRestart: () {},
  onClosePreview: () {},
  onDone: () {},
);

Widget _scanning(
  GuidedCapture capture, {
  GuidedForm form = _metric,
  RoomScanHint? hint,
}) => _view(
  RoomScanRunning(capture: capture, hint: hint),
  form: form,
);

GuidedCapture _corners(int count, CornerReticle reticle) => GuidedCapture(
  step: CornersStep(reticle),
  cornerCount: count,
  wallLengths: [for (var i = 1; i < count; i++) 3.0 + i],
);

GuidedCapture _outline({
  WallHeight wallHeight = const WallHeight(2.5),
  List<ScanOpening> openings = const [],
  ScanStep step = const OutlineStep(),
}) => GuidedCapture(
  step: step,
  cornerCount: 4,
  wallLengths: const [4, 3, 4, 3],
  wallHeight: wallHeight,
  openings: openings,
);

void main() {
  setUpAll(() async {
    await loadIconFont();
    await loadTextFont();
  });

  // Keys are `<requirement>__<screen>`.
  final screens = <String, Widget Function()>{
    'preScanTips__tips': () => _view(const RoomScanReady()),
    'scanResultPreview__processing': () => _view(const RoomScanProcessing()),
    'scanResultPreview__preview': () => _view(
      RoomScanCompleted(
        RoomModel(
          scanMode: ScanMode.guided,
          walls: sampleRoomModel.walls,
          openings: sampleRoomModel.openings,
        ),
      ),
    ),
    'scanInterruption__interrupted': () => _view(const RoomScanInterrupted()),
    'guidedCornerCapture__findFloor': () => _scanning(const GuidedCapture()),
    'guidedCornerCapture__corner': () =>
        _scanning(_corners(2, CornerReticle.ready)),
    'guidedCornerCapture__closing': () =>
        _scanning(_corners(4, CornerReticle.closesOutline)),
    'guidedCornerCapture__refused': () => _scanning(
      _corners(3, CornerReticle.ready),
      form: _metric.copyWith(notice: ScanNoticeKind.wallsCrossOrShort),
    ),
    'scanningGuidanceHints__lowLight': () => _scanning(
      _corners(1, CornerReticle.offFloor),
      hint: RoomScanHint.lowLight,
    ),
    'openingsInGuidedCapture__marking': () => _scanning(
      _outline(
        step: const MarkingOpeningStep(
          type: OpeningType.door,
          isFirstCornerMarked: true,
          isOnWall: true,
        ),
      ),
    ),
    'wallHeightInGuidedCapture__outline': () => _scanning(_outline()),
    'openingsInGuidedCapture__outlineOpenings': () => _scanning(
      _outline(
        wallHeight: const WallHeight(96 * metersPerInch),
        openings: [_door, _window],
      ),
      form: _imperial,
    ),
    'wallHeightInGuidedCapture__heightError': () => _scanning(
      _outline(
        wallHeight: const WallHeight(null, problem: HeightProblem.outOfRange),
      ),
      form: _metric.copyWith(
        height: const LengthInput(imperial: false, main: '1,2'),
      ),
    ),
    'openingsInGuidedCapture__type': () =>
        _scanning(_outline(), form: _metric.copyWith(choosingOpening: true)),
    'openingsInGuidedCapture__size': () => _scanning(
      _outline(
        step: const EditingOpeningStep(opening: _window, isNew: false),
        openings: [_window],
      ),
      form: _imperial.copyWith(
        opening: OpeningForm(
          id: 'window',
          type: OpeningType.window,
          isNew: false,
          width: _length(1.2, imperial: true),
          height: _length(1.1, imperial: true),
          sill: _length(0.9, imperial: true),
        ),
      ),
    ),
    'openingsInGuidedCapture__sizeError': () => _scanning(
      _outline(step: const EditingOpeningStep(opening: _door, isNew: true)),
      form: _metric.copyWith(
        opening: OpeningForm(
          id: 'door',
          type: OpeningType.door,
          isNew: true,
          width: _length(0.9),
          height: _length(2.1),
          problem: OpeningProblem.overlaps,
        ),
      ),
    ),
    'cancelScanning__discardCorners': () => Stack(
      fit: StackFit.expand,
      children: [
        _scanning(_corners(2, CornerReticle.ready)),
        const ModalBarrier(color: Colors.black54, dismissible: false),
        AppAlertDialog(
          title: 'Discard scan?',
          message: 'The corners you marked will be lost.',
          actions: [
            AppDialogAction('Keep scanning', () {}),
            AppDialogAction('Discard', () {}, isDestructive: true),
          ],
        ),
      ],
    ),
  };

  Future<void> golden(
    WidgetTester tester,
    Widget Function() screen,
    String name, {
    bool dark = false,
    double textScale = 1,
    Size size = const Size(390, 844),
  }) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.android;
    tester.view.physicalSize = size * 2;
    tester.view.devicePixelRatio = 2;
    tester.platformDispatcher.textScaleFactorTestValue = textScale;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearAllTestValues);
    await tester.pumpWidget(
      MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: dark ? AppTheme.dark() : AppTheme.light(),
        supportedLocales: AppLocalizations.supportedLocales,
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        home: screen(),
      ),
    );
    await tester.pump(const Duration(milliseconds: 500));
    await tester.pump(const Duration(milliseconds: 500));
    expect(tester.takeException(), isNull);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('goldens/$name.png'),
    );
    debugDefaultTargetPlatformOverride = null;
  }

  for (final MapEntry(:key, value: screen) in screens.entries) {
    final [requirement, name] = key.split('__');
    for (final dark in [false, true]) {
      final file = 'android_$name${dark ? '_dark' : ''}';
      testWidgets('roomScan_${requirement}_golden_$file', (tester) async {
        await golden(tester, screen, file, dark: dark);
      });
    }
  }

  // Large font and a narrow screen: what stands side by side goes one under
  // another.
  for (final key in [
    'preScanTips__tips',
    'guidedCornerCapture__closing',
    'openingsInGuidedCapture__outlineOpenings',
    'openingsInGuidedCapture__size',
  ]) {
    final [requirement, name] = key.split('__');
    testWidgets('roomScan_${requirement}_golden_android_${name}_largeFont', (
      tester,
    ) async {
      await golden(
        tester,
        screens[key]!,
        'android_${name}_largeFont',
        textScale: 2,
        size: const Size(320, 640),
      );
    });
  }
}
