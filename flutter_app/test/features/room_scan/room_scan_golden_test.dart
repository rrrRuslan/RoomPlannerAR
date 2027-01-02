import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_alert_dialog.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/room_scan/domain/name_state.dart';
import 'package:room_planner_ar/features/room_scan/presentation/room_scan_view.dart';
import 'package:room_planner_ar/features/room_scan/presentation/scan_name_dialog.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/icon_font.dart';

/// Stands for the camera: a dim room.
const _camera = DecoratedBox(
  decoration: BoxDecoration(
    gradient: LinearGradient(
      begin: Alignment.topCenter,
      end: Alignment.bottomCenter,
      colors: [Color(0xFF5B6470), Color(0xFF2B2620)],
    ),
  ),
);

/// The invented room of the fake, as a guided scan would give it.
final _guided = RoomModel(
  scanMode: ScanMode.guided,
  walls: sampleRoomModel.walls,
  openings: sampleRoomModel.openings,
);

Widget _view(RoomScanState state, DeviceFormats formats) => RoomScanView(
  state: state,
  camera: _camera,
  formats: formats,
  onExit: () {},
  onStart: () {},
  onFinish: () {},
  onRestart: () {},
  onClosePreview: () {},
  onDone: () {},
);

RoomScanState _running({required bool hasWall, RoomScanHint? hint}) =>
    RoomScanRunning(
      capture: AutomaticCapture(hasWall: hasWall),
      hint: hint,
    );

/// A dialog over the preview.
Widget _over(Widget dialog, DeviceFormats formats) => Stack(
  fit: StackFit.expand,
  children: [
    _view(RoomScanCompleted(sampleRoomModel), formats),
    const ModalBarrier(color: Colors.black54, dismissible: false),
    dialog,
  ],
);

Widget _naming(NameState state, String text, DeviceFormats formats) {
  final focus = FocusNode();
  addTearDown(focus.dispose);
  final controller = TextEditingController(text: text);
  addTearDown(controller.dispose);
  return _over(
    ScanNameDialog(
      state: state,
      controller: controller,
      focusNode: focus,
      onChanged: () {},
      onSave: () {},
      onCancel: () {},
    ),
    formats,
  );
}

void main() {
  setUpAll(() async {
    await loadIconFont();
    await loadTextFont();
  });

  final metric = DeviceFormats(region: 'DE');
  final screens = <String, Widget Function()>{
    'starting': () => _view(const RoomScanStarting(), metric),
    'startFailed': () => _view(
      const RoomScanStartFailed(RoomScanStartError.cameraUnavailable),
      metric,
    ),
    'tips': () => _view(const RoomScanReady(), metric),
    'firstWall': () => _view(_running(hasWall: false), metric),
    'scanning': () => _view(_running(hasWall: true), metric),
    'hint': () =>
        _view(_running(hasWall: true, hint: RoomScanHint.lowTexture), metric),
    'processing': () => _view(const RoomScanProcessing(), metric),
    'preview': () => _view(RoomScanCompleted(sampleRoomModel), metric),
    'preview_guidedImperial': () =>
        _view(RoomScanCompleted(_guided), DeviceFormats(region: 'US')),
    'processingFailed': () => _view(const RoomScanProcessingFailed(), metric),
    'interrupted': () => _view(const RoomScanInterrupted(), metric),
    'discard': () => _over(
      AppAlertDialog(
        title: 'Discard scan?',
        message: 'This scan will be lost.',
        actions: [
          AppDialogAction('Cancel', () {}),
          AppDialogAction('Discard', () {}, isDestructive: true),
        ],
      ),
      metric,
    ),
    'name': () => _naming(const NameState.editing(), '', metric),
    'name_tooShort': () =>
        _naming(const NameState.editing(error: NameError.length), 'ab', metric),
    'name_saving': () => _naming(const NameState.saving(), 'Kitchen', metric),
    'name_noSpace': () => _naming(
      const NameState.editing(error: NameError.noSpace),
      'Kitchen',
      metric,
    ),
    'name_saveFailed': () => _naming(
      const NameState.editing(error: NameError.saveFailed),
      'Kitchen',
      metric,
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
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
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
    // Spinners never settle; the same frame every time.
    await tester.pump(const Duration(milliseconds: 500));
    await tester.pump(const Duration(milliseconds: 500));
    expect(tester.takeException(), isNull);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('goldens/$name.png'),
    );
    debugDefaultTargetPlatformOverride = null;
  }

  // The requirement of `room-scan` that each screen shows.
  String requirement(String name) => switch (name.split('_').first) {
    'starting' || 'startFailed' => 'scanSessionStartStates',
    'tips' => 'preScanTips',
    'firstWall' || 'scanning' => 'automaticRoomCaptureOnIPhoneWithLidar',
    'hint' => 'scanningGuidanceHints',
    'interrupted' => 'scanInterruption',
    'name' =>
      name == 'name' || name == 'name_tooShort'
          ? 'scanName'
          : 'saveScanOnDevice',
    _ => 'scanResultPreview',
  };

  for (final MapEntry(key: name, value: screen) in screens.entries) {
    for (final dark in [false, true]) {
      final file = dark ? '${name}_dark' : name;
      testWidgets('roomScan_${requirement(name)}_golden_$file', (tester) async {
        await golden(tester, screen, file, dark: dark);
      });
    }
  }

  // Large font and a narrow screen: the buttons stand one under another.
  for (final name in ['tips', 'preview', 'interrupted', 'name_noSpace']) {
    testWidgets('roomScan_${requirement(name)}_golden_${name}_largeFont', (
      tester,
    ) async {
      await golden(
        tester,
        screens[name]!,
        '${name}_largeFont',
        textScale: 2,
        size: const Size(320, 640),
      );
    });
  }
}
