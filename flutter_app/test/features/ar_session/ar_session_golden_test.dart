import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lottie/lottie.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/ar_session/domain/ar_screen_state.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_hint_card.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_session_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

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

ArScreenState _at(SceneSetup setup) => ArScreenState(
  session: ArSessionRunning(tracking: ArTracking.normal, setup: setup),
);

Future<void> _golden(
  WidgetTester tester,
  ArScreenState state,
  String name, {
  TargetPlatform platform = TargetPlatform.android,
  bool dark = false,
  double textScale = 1,
}) async {
  debugDefaultTargetPlatformOverride = platform;
  tester.view.physicalSize = const Size(390 * 2, 844 * 2);
  tester.view.devicePixelRatio = 2;
  tester.platformDispatcher.textScaleFactorTestValue = textScale;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
  Widget screen() => ProviderScope(
    child: MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: dark ? AppTheme.dark() : AppTheme.light(),
      supportedLocales: AppLocalizations.supportedLocales,
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      home: ArSessionView(
        state: state,
        camera: _camera,
        onExit: () {},
        onScan: () {},
        onSkip: () {},
        onConfirm: () {},
        onRestart: () {},
        onRetry: () {},
      ),
    ),
  );
  // Loaded before the card asks for it.
  await tester.runAsync(() => AssetLottie(arInstructionAsset).load());
  await tester.pumpWidget(screen());
  // Images are decoded outside the fake time of the test.
  await tester.runAsync(() async {
    await Future<void>.delayed(const Duration(milliseconds: 100));
    for (final element in find.byType(Image).evaluate()) {
      await precacheImage((element.widget as Image).image, element);
    }
  });
  // The spinner of "Starting" never settles.
  // Twice the time of the animation: every golden shows the same frame.
  await tester.pump(const Duration(milliseconds: 500));
  await tester.pump(const Duration(milliseconds: 500));
  expect(tester.takeException(), isNull);
  await expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('goldens/$name.png'),
  );
  debugDefaultTargetPlatformOverride = null;
}

void main() {
  const position = SetupStartPosition(actionsEnabled: true);
  for (final (name, state, platform, dark, scale) in [
    (
      'starting',
      const ArScreenState(session: ArSessionStarting()),
      TargetPlatform.android,
      false,
      1.0,
    ),
    (
      'starting_ios_dark',
      const ArScreenState(session: ArSessionStarting()),
      TargetPlatform.iOS,
      true,
      1.0,
    ),
    (
      'startFailed',
      const ArScreenState(
        session: ArSessionFailed(ArSessionError.cameraUnavailable),
      ),
      TargetPlatform.android,
      false,
      1.0,
    ),
    (
      'stopped_dark',
      const ArScreenState(
        session: ArSessionFailed(ArSessionError.runtimeFailed),
      ),
      TargetPlatform.iOS,
      true,
      1.0,
    ),
    (
      'stopped_largestFont',
      const ArScreenState(
        session: ArSessionFailed(ArSessionError.runtimeFailed),
      ),
      TargetPlatform.android,
      false,
      2.0,
    ),
    ('startPosition', _at(position), TargetPlatform.android, false, 1.0),
    ('startPosition_dark', _at(position), TargetPlatform.iOS, true, 1.0),
    (
      'startPosition_largestFont',
      _at(position),
      TargetPlatform.iOS,
      false,
      2.0,
    ),
    (
      'waitingForTracking',
      _at(const SetupStartPosition(actionsEnabled: false)),
      TargetPlatform.android,
      false,
      1.0,
    ),
    (
      'scanning',
      _at(const SetupScanning(progressPercent: 40)),
      TargetPlatform.android,
      false,
      1.0,
    ),
    (
      'restart',
      _at(
        const SetupScanning(
          progressPercent: 40,
          gridHint: GridHint.offerRestart,
        ),
      ),
      TargetPlatform.android,
      false,
      1.0,
    ),
    (
      'success',
      _at(const SetupCompleted()),
      TargetPlatform.android,
      false,
      1.0,
    ),
    for (final (name, tracking) in [
      ('slowDown', ArTracking.excessiveMotion),
      ('lowLight', ArTracking.insufficientLight),
      ('lowDetail', ArTracking.insufficientFeatures),
      ('moveSlowly', ArTracking.initializing),
    ])
      (
        name,
        ArScreenState(
          session: ArSessionRunning(
            tracking: tracking,
            setup: const SetupScanning(progressPercent: 40),
          ),
          hint: tracking,
        ),
        TargetPlatform.android,
        false,
        1.0,
      ),
    (
      'instruction',
      _at(const SetupInstruction()),
      TargetPlatform.android,
      false,
      1.0,
    ),
    (
      'instruction_dark',
      _at(const SetupInstruction()),
      TargetPlatform.iOS,
      true,
      1.0,
    ),
    (
      'lookAtScannedArea',
      _at(
        const SetupScanning(
          progressPercent: 40,
          gridHint: GridHint.lookAtScannedArea,
        ),
      ),
      TargetPlatform.android,
      false,
      1.0,
    ),
    (
      'success_dark',
      _at(const SetupCompleted()),
      TargetPlatform.iOS,
      true,
      1.0,
    ),
    (
      'success_largestFont',
      _at(const SetupCompleted()),
      TargetPlatform.android,
      false,
      2.0,
    ),
    (
      'sceneReady',
      _at(const SetupReadyForPlacement()).copyWith(readyNotice: true),
      TargetPlatform.android,
      false,
      1.0,
    ),
    (
      'ready',
      _at(const SetupReadyForPlacement()),
      TargetPlatform.android,
      false,
      1.0,
    ),
  ]) {
    final requirement = switch (state.session) {
      ArSessionStarting() => 'arSessionStartStates',
      ArSessionFailed() => 'arSessionFailure',
      ArSessionRunning(setup: SetupStartPosition()) => 'startPositionStep',
      ArSessionRunning(setup: SetupReadyForPlacement()) =>
        'readyForPlacementState',
      _ => 'surroundingsScanProgress',
    };
    testWidgets('arSessionSetup_${requirement}_${name}Golden', (tester) async {
      await _golden(
        tester,
        state,
        name,
        platform: platform,
        dark: dark,
        textScale: scale,
      );
    });
  }
}
