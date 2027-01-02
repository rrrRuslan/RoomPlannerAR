import 'dart:io';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/ar_placement/domain/editor_state.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_dialogs.dart';

import 'package:room_planner_ar/features/onboarding/domain/editor_tip.dart';

import '../../support/editor_app.dart';
import '../../support/icon_font.dart';

EditorPending _pending({bool canConfirm = false}) => EditorPending(
  modelId: 'm',
  surface: ModelSurface.floor,
  surfaceFits: canConfirm,
  canConfirm: canConfirm,
);

const _selected = EditorSelected(itemId: 'item-1');

Future<void> _match(WidgetTester tester, String name) async {
  expect(tester.takeException(), isNull);
  await expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('goldens/$name.png'),
  );
}

void main() {
  setUpAll(() async {
    await loadIconFont();
    await loadTextFont();
  });

  for (final dark in [false, true]) {
    final theme = dark ? '_dark' : '';
    final platform = dark ? TargetPlatform.iOS : TargetPlatform.android;

    void golden(String name, Future<void> Function(WidgetTester tester) body) {
      testWidgets('arPlacement_${name}Golden$theme', (tester) async {
        debugDefaultTargetPlatformOverride = platform;
        await body(tester);
        debugDefaultTargetPlatformOverride = null;
      });
    }

    for (final (name, mode) in [
      ('editorActionPanel_idle', const EditorIdle() as EditorMode),
      ('editorActionPanel_pendingUnavailable', _pending()),
      ('editorActionPanel_pendingAvailable', _pending(canConfirm: true)),
      ('editorActionPanel_selected', _selected),
    ]) {
      golden(name, (tester) async {
        await pumpEditor(tester, mode: mode, dark: dark);
        await _match(tester, '${name.split('_').last}$theme');
      });
    }

    golden('editorActionPanel_sceneReady', (tester) async {
      await pumpEditor(tester, dark: dark, readyNotice: true);
      await _match(tester, 'sceneReady$theme');
    });

    for (final (name, mode, tip) in [
      (
        'editorBasicsTipsAreShownOnce',
        const EditorIdle() as EditorMode,
        (set: EditorTipSet.basics, step: 2),
      ),
      (
        'modelEditingTipsAreShownOnce',
        _pending(),
        (set: EditorTipSet.editing, step: 0),
      ),
    ]) {
      testWidgets('onboarding_${name}_tipGolden$theme', (tester) async {
        debugDefaultTargetPlatformOverride = platform;
        await pumpEditor(tester, mode: mode, tip: tip, dark: dark);
        await _match(tester, '${tip.set.name}Tip$theme');
        debugDefaultTargetPlatformOverride = null;
      });
    }

    golden('editorControlsAreAccessible_twoRows', (tester) async {
      await pumpEditor(tester, mode: _pending(), dark: dark, textScale: 2);
      await _match(tester, 'twoRows$theme');
    });

    golden('addAModelFromTheCatalog_failed', (tester) async {
      await pumpEditor(
        tester,
        dark: dark,
        editor: const EditorState(
          scene: ArEditorState(),
          notice: EditorNotice.addFailed(),
        ),
      );
      await _match(tester, 'addFailed$theme');
    });

    golden('editorStateSurvivesInterruptions_restorePosition', (tester) async {
      final editor = EditorState(
        scene: const ArEditorState(),
        restoreHint: true,
        snapshot: File('assets/images/ar/center_point.png').readAsBytesSync(),
      );
      await pumpEditor(
        tester,
        dark: dark,
        editor: editor,
        hint: ArTracking.initializing,
      );
      // Decoded outside the fake time of the test.
      await tester.runAsync(() async {
        for (final element in find.byType(Image).evaluate()) {
          await precacheImage((element.widget as Image).image, element);
        }
      });
      await tester.pump();
      await _match(tester, 'restorePosition$theme');
    });

    for (final (name, dialog) in [
      ('leaveTheEditor_discard', const DiscardChangesDialog() as Widget),
      ('deleteASelectedModel_base', const DeleteBaseDialog(count: 2)),
    ]) {
      golden(name, (tester) async {
        await pumpEditor(
          tester,
          dark: dark,
          mode: _selected,
          wrap: (screen) => Stack(
            children: [
              screen,
              const ModalBarrier(color: Colors.black54),
              dialog,
            ],
          ),
        );
        await _match(tester, '${name.split('_').last}Dialog$theme');
      });
    }
  }
}
