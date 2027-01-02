import 'dart:ui' show Tristate;

import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_session_screen.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/onboarding/data/editor_tip_marks.dart';
import 'package:room_planner_ar/features/onboarding/domain/editor_tip.dart';

import 'catalog_fixtures.dart';
import 'catalog_screens.dart';
import 'fake_ar_bridge.dart';
import 'fake_flag.dart';

/// The AR screen at "Ready for placement", over a catalog where "Model 201" of
/// "Sofas" is on the device.
class EditorScreen {
  EditorScreen(
    this.tester, {
    this.platform = TargetPlatform.android,
    FakeArSession? session,
    Map<EditorTipSet, MemoryFlag>? tips,
  }) : tips =
           tips ??
           {
             for (final set in EditorTipSet.values)
               set: MemoryFlag(value: true),
           },
       bridge = FakeArSessionBridge(session) {
    screens = CatalogScreens(
      platform: platform,
      downloads: ModelDownloadsState(onDevice: {id(201), id(202)}),
      overrides: [
        arBridgeProvider.overrideWithValue(bridge),
        editorTipMarkProvider.overrideWith((ref, set) => this.tips[set]!),
      ],
      home: Builder(
        builder: (context) => Scaffold(
          body: TextButton(
            onPressed: () => Navigator.of(context).push<void>(
              MaterialPageRoute(
                builder: (context) =>
                    ArSessionScreen(onExit: () => Navigator.of(context).pop()),
              ),
            ),
            child: const Text('main'),
          ),
        ),
      ),
    );
  }

  final WidgetTester tester;
  final TargetPlatform platform;
  final FakeArSessionBridge bridge;

  /// Completed unless a test says otherwise.
  final Map<EditorTipSet, MemoryFlag> tips;
  late final CatalogScreens screens;

  FakeArSession get session => bridge.sessions.single;
  FakeArEditor get editor => session.editor;

  Future<void> open({
    double textScale = 1,
    double width = 390,
    bool ready = true,
  }) async {
    await screens.pump(tester, textScale: textScale, width: width);
    await tester.tap(find.text('main'));
    await settleScreens(tester);
    if (ready) await this.ready();
  }

  Future<void> ready([ArTracking tracking = ArTracking.normal]) async {
    session.emitSetup(const SetupReadyForPlacement(), tracking: tracking);
    await settleScreens(tester);
  }

  Future<void> tap(String label) async {
    await tester.tap(find.bySemanticsLabel(label).last);
    await settleScreens(tester);
  }

  Future<void> addFromCatalog([String name = 'Model 201']) async {
    await tap('Add item');
    await screens.open(tester, 'Sofas');
    await tester.tap(find.text(name));
    await settleScreens(tester);
  }

  Future<void> place() async {
    await addFromCatalog();
    editor.aim(surfaceFits: true);
    await settleScreens(tester);
    await tap('Place item');
  }

  Future<void> select() async {
    editor.longPress(editor.state.placed.first.itemId);
    await settleScreens(tester);
  }

  Future<void> back() async {
    await tester.binding.handlePopRoute();
    await settleScreens(tester);
  }

  bool enabled(String label) =>
      tester
          .getSemantics(find.bySemanticsLabel(label).last)
          .flagsCollection
          .isEnabled ==
      Tristate.isTrue;

  bool get left => find.text('main').hitTestable().evaluate().isNotEmpty;
}
