import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/ar_placement/domain/editor_state.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_view.dart';
import 'package:room_planner_ar/features/ar_session/domain/ar_screen_state.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_session_view.dart';
import 'package:room_planner_ar/features/onboarding/domain/editor_tip.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Stands for the camera: a dim room.
const editorCamera = DecoratedBox(
  decoration: BoxDecoration(
    gradient: LinearGradient(
      begin: Alignment.topCenter,
      end: Alignment.bottomCenter,
      colors: [Color(0xFF5B6470), Color(0xFF2B2620)],
    ),
  ),
);

/// The AR screen with the editor in a given state, on a 390 x 844 phone.
Future<void> pumpEditor(
  WidgetTester tester, {
  EditorMode mode = const EditorIdle(),
  EditorState? editor,
  ArTracking? hint,
  bool readyNotice = false,
  EditorTip? tip,
  Widget camera = editorCamera,
  bool dark = false,
  double textScale = 1,
  Widget Function(Widget screen)? wrap,
}) async {
  tester.view.physicalSize = const Size(390 * 2, 844 * 2);
  tester.view.devicePixelRatio = 2;
  tester.platformDispatcher.textScaleFactorTestValue = textScale;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
  final screen = ArScreenState(
    session: ArSessionRunning(
      tracking: hint ?? ArTracking.normal,
      setup: const SetupReadyForPlacement(),
    ),
    hint: hint,
    readyNotice: readyNotice,
  );
  final view = ArSessionView(
    state: screen,
    camera: camera,
    editor: EditorView(
      screen: screen,
      editor:
          editor ??
          EditorState(
            scene: ArEditorState(mode: mode),
            names: const {'m': 'Oslo chair'},
          ),
      tip: tip,
      onTipAction: () {},
      onCancel: () {},
      onAdd: () {},
      onRemove: () {},
      onConfirm: () {},
      onDelete: () {},
      onDone: () {},
    ),
    onExit: () {},
    onScan: () {},
    onSkip: () {},
    onConfirm: () {},
    onRestart: () {},
    onRetry: () {},
  );
  await tester.pumpWidget(
    ProviderScope(
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: (dark ? AppTheme.dark() : AppTheme.light()).copyWith(
          platform: defaultTargetPlatform,
        ),
        supportedLocales: AppLocalizations.supportedLocales,
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        home: wrap == null ? view : wrap(view),
      ),
    ),
  );
  // The crossfades and the entry guard of the panel.
  await tester.pump(const Duration(milliseconds: 500));
  await tester.pump(const Duration(milliseconds: 500));
}
