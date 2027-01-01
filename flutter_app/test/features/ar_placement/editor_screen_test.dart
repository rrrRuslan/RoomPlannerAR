import 'dart:ui' show Tristate;

import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_session_screen.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_screens.dart';
import '../../support/fake_ar_bridge.dart';
import '../../support/icon_font.dart';

const _placeHint = 'Choose a spot, then tap the check mark';
const _floorHint =
    'Point the camera at a flat surface, such as the floor or a table';
const _addFailed = "Couldn't add this item. Please try again.";
const _returnHint = 'Return to your starting position';

/// The AR screen at "Ready for placement", over a catalog where "Model 201" of
/// "Sofas" is on the device.
class _Editor {
  _Editor(
    this.tester, {
    this.platform = TargetPlatform.android,
    FakeArSession? session,
  }) : bridge = FakeArSessionBridge(session) {
    screens = CatalogScreens(
      platform: platform,
      downloads: ModelDownloadsState(onDevice: {id(201), id(202)}),
      overrides: [arBridgeProvider.overrideWithValue(bridge)],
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
  late final CatalogScreens screens;

  FakeArSession get session => bridge.sessions.single;
  FakeArEditor get editor => session.editor;

  Future<void> open({double textScale = 1, double width = 390}) async {
    await screens.pump(tester, textScale: textScale, width: width);
    await tester.tap(find.text('main'));
    await settleScreens(tester);
    await ready();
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

void main() {
  // Whether the panel is one row depends on the width of its words.
  setUpAll(loadTextFont);

  testWidgets(
    'arPlacement_editorActionPanel_panelWithoutAPendingOrSelectedModel',
    (tester) async {
      final semantics = tester.ensureSemantics();
      final app = _Editor(tester);
      await app.open();
      expect(app.enabled('Cancel'), isTrue);
      expect(app.enabled('Add item'), isTrue);
      // Present but not built yet; "Save as Copy" is not in a new design.
      expect(app.enabled('Take photo'), isFalse);
      expect(app.enabled('Record video'), isFalse);
      expect(app.enabled('Save'), isFalse);
      expect(find.text('Save as Copy'), findsNothing);
      semantics.dispose();
    },
  );

  testWidgets('arPlacement_editorActionPanel_panelWhileAModelIsPending', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final app = _Editor(tester);
    await app.open();
    await app.addFromCatalog();
    expect(app.enabled('Remove item'), isTrue);
    expect(app.enabled('Place item'), isFalse);
    expect(app.enabled('Replace item'), isFalse);
    expect(app.enabled('Cancel'), isFalse);
    expect(app.enabled('Save'), isFalse);
    expect(find.bySemanticsLabel('Take photo'), findsNothing);
    expect(find.bySemanticsLabel('Record video'), findsNothing);
    app.editor.aim(surfaceFits: true);
    await settleScreens(tester);
    expect(app.enabled('Place item'), isTrue);
    semantics.dispose();
  });

  testWidgets('arPlacement_editorActionPanel_panelWithASelectedModel', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final app = _Editor(tester);
    await app.open();
    await app.place();
    await app.select();
    expect(app.enabled('Delete item'), isTrue);
    expect(app.enabled('Done'), isTrue);
    expect(app.enabled('Replace item'), isFalse);
    expect(app.enabled('Cancel'), isFalse);
    expect(app.enabled('Save'), isFalse);
    expect(find.bySemanticsLabel('Take photo'), findsNothing);
    semantics.dispose();
  });

  testWidgets(
    'arPlacement_addAModelFromTheCatalog_modelHandedOverFromTheCatalog',
    (tester) async {
      final app = _Editor(tester);
      await app.open();
      await app.addFromCatalog();
      final model = app.editor.addedModels.single;
      expect(model.modelId, id(201));
      expect(model.version, 1);
      expect(model.filePath, 'model');
      expect(model.surface, ModelSurface.floor);
      expect(app.editor.state.mode, isA<EditorPending>());
      expect(find.text(_placeHint), findsOneWidget);
      // The same session, not restarted.
      expect(app.bridge.sessions, hasLength(1));
      expect(app.session.commands, isEmpty);
    },
  );

  testWidgets(
    'modelCatalog_catalogEntryAndExit_leaveTheCatalogWithoutSelection',
    (tester) async {
      final app = _Editor(tester);
      await app.open();
      await app.place();
      final before = app.editor.state;
      await app.tap('Add item');
      expect(find.text('Catalog'), findsOneWidget);
      await app.back();
      expect(app.editor.state, before);
      expect(app.editor.addedModels, hasLength(1));
      expect(find.bySemanticsLabel('Add item'), findsOneWidget);
      expect(app.bridge.sessions, hasLength(1));
      expect(app.session.isClosed, isFalse);
    },
  );

  for (final error in [ModelLoadError.damaged, ModelLoadError.notSupported]) {
    testWidgets(
      'arPlacement_addAModelFromTheCatalog_modelCannotBeShown_${error.name}',
      (tester) async {
        final app = _Editor(tester);
        await app.open();
        app.editor.loadError = error;
        await app.addFromCatalog();
        expect(find.text(_addFailed), findsOneWidget);
        expect(app.editor.state, const ArEditorState());
        await tester.pump(const Duration(seconds: 4));
        await settleScreens(tester);
        expect(find.text(_addFailed), findsNothing);
      },
    );
  }

  testWidgets('arPlacement_addAModelFromTheCatalog_slowFileSaysAdding', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final app = _Editor(tester);
    await app.open();
    app.editor.holdLoading = true;
    await app.addFromCatalog();
    expect(find.text('Adding item…'), findsOneWidget);
    expect(app.enabled('Add item'), isFalse);
    expect(app.enabled('Cancel'), isTrue);
    app.editor.finishLoading();
    await settleScreens(tester);
    expect(find.text('Adding item…'), findsNothing);
    expect(find.text(_placeHint), findsOneWidget);
    semantics.dispose();
  });

  testWidgets('arPlacement_confirmPlacement_modelPlaced', (tester) async {
    final app = _Editor(tester);
    await app.open();
    await app.place();
    expect(app.editor.state.placed, hasLength(1));
    expect(app.editor.state.mode, const EditorIdle());
    expect(find.text(_placeHint), findsNothing);
  });

  testWidgets('arPlacement_confirmPlacement_unavailableConfirmationTapped', (
    tester,
  ) async {
    final app = _Editor(tester);
    await app.open();
    await app.addFromCatalog();
    await app.tap('Place item');
    expect(app.editor.state.placed, isEmpty);
    expect(find.text(_floorHint), findsOneWidget);
    expect(find.text(_placeHint), findsNothing);
    await tester.pump(const Duration(seconds: 4));
    await settleScreens(tester);
    expect(find.text(_floorHint), findsNothing);
    expect(find.text(_placeHint), findsOneWidget);
  });

  testWidgets('arPlacement_cancelAPendingModel_buttonAndAndroidBack', (
    tester,
  ) async {
    final app = _Editor(tester);
    await app.open();
    await app.place();
    await app.addFromCatalog();
    await app.tap('Remove item');
    expect(app.editor.state.mode, const EditorIdle());
    await app.addFromCatalog();
    await app.back();
    expect(app.editor.state.mode, const EditorIdle());
    expect(app.editor.state.placed, hasLength(1));
    expect(find.text('Discard Changes'), findsNothing);
    expect(app.left, isFalse);
  });

  testWidgets('arPlacement_selectAPlacedModel_modelSelectedAndReleased', (
    tester,
  ) async {
    final app = _Editor(tester);
    await app.open();
    await app.place();
    await app.select();
    await app.tap('Done');
    expect(app.editor.state.mode, const EditorIdle());
    await app.select();
    await app.back();
    expect(app.editor.state.mode, const EditorIdle());
    expect(find.bySemanticsLabel('Add item'), findsOneWidget);
  });

  testWidgets('arPlacement_deleteASelectedModel_withoutConfirmation', (
    tester,
  ) async {
    final app = _Editor(tester);
    await app.open();
    await app.place();
    await app.select();
    await app.tap('Delete item');
    expect(app.editor.state, const ArEditorState());
    expect(find.byType(AlertDialog), findsNothing);
    expect(find.bySemanticsLabel('Add item'), findsOneWidget);
  });

  testWidgets('arPlacement_leaveTheEditor_changesDiscarded', (tester) async {
    final app = _Editor(tester);
    await app.open();
    await app.place();
    await app.tap('Cancel');
    expect(find.text('Discard Changes'), findsOneWidget);
    await tester.tap(find.text('Discard'));
    await settleScreens(tester);
    expect(app.left, isTrue);
    expect(app.session.isClosed, isTrue);
  });

  testWidgets('arPlacement_leaveTheEditor_editingContinued', (tester) async {
    final app = _Editor(tester);
    await app.open();
    await app.place();
    await app.back();
    await tester.tap(find.text('Cancel').last);
    await settleScreens(tester);
    expect(find.text('Discard Changes'), findsNothing);
    // "Back" and a tap beside the dialog only close it.
    await app.back();
    await app.back();
    expect(find.text('Discard Changes'), findsNothing);
    await app.back();
    await tester.tapAt(const Offset(5, 5));
    await settleScreens(tester);
    expect(find.text('Discard Changes'), findsNothing);
    expect(app.editor.state.placed, hasLength(1));
    expect(app.left, isFalse);
  });

  testWidgets('arPlacement_leaveTheEditor_iosTapBesideTheDialog', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    final app = _Editor(tester, platform: TargetPlatform.iOS);
    await app.open();
    await app.place();
    await app.tap('Cancel');
    await tester.tapAt(const Offset(5, 5));
    await settleScreens(tester);
    expect(find.text('Discard Changes'), findsOneWidget);
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('arPlacement_leaveTheEditor_exitWithoutPlacedModels', (
    tester,
  ) async {
    final app = _Editor(tester);
    await app.open();
    await app.back();
    expect(find.text('Discard Changes'), findsNothing);
    expect(app.left, isTrue);
  });

  testWidgets('arPlacement_leaveTheEditor_androidBackWhileTheFileIsRead', (
    tester,
  ) async {
    final app = _Editor(tester);
    await app.open();
    app.editor.holdLoading = true;
    await app.addFromCatalog();
    await app.back();
    expect(app.left, isTrue);
    expect(app.session.isClosed, isTrue);
  });

  testWidgets('arPlacement_leaveTheEditor_iosBackSwipe', (tester) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    final app = _Editor(tester, platform: TargetPlatform.iOS);
    await app.open();
    await app.place();
    await tester.dragFrom(const Offset(2, 300), const Offset(350, 0));
    await settleScreens(tester);
    expect(app.left, isFalse);
    expect(find.text('Discard Changes'), findsNothing);
    expect(app.editor.state.placed, hasLength(1));
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets(
    'arPlacement_editorStateSurvivesInterruptions_pendingModelAfterLimitedTracking',
    (tester) async {
      final app = _Editor(tester);
      await app.open();
      await app.addFromCatalog();
      await app.ready(ArTracking.excessiveMotion);
      expect(find.text('Slow down'), findsOneWidget);
      expect(find.text(_placeHint), findsNothing);
      expect(find.bySemanticsLabel('Remove item'), findsNothing);
      await tester.pump(const Duration(seconds: 1));
      await app.ready();
      expect(find.text(_placeHint), findsOneWidget);
      expect(find.bySemanticsLabel('Remove item'), findsOneWidget);
    },
  );

  testWidgets(
    'arPlacement_editorStateSurvivesInterruptions_selectedModelAfterBackgrounding',
    (tester) async {
      final app = _Editor(tester);
      await app.open();
      await app.place();
      await app.select();
      for (final state in [
        AppLifecycleState.inactive,
        AppLifecycleState.hidden,
        AppLifecycleState.paused,
        AppLifecycleState.hidden,
        AppLifecycleState.inactive,
        AppLifecycleState.resumed,
      ]) {
        tester.binding.handleAppLifecycleStateChanged(state);
        await tester.pump();
      }
      await app.ready(ArTracking.initializing);
      await tester.pump(const Duration(seconds: 1));
      await app.ready();
      expect(app.editor.state.mode, isA<EditorSelected>());
      expect(find.bySemanticsLabel('Done'), findsOneWidget);
      expect(app.bridge.sessions, hasLength(1));
    },
  );

  testWidgets(
    'arPlacement_editorStateSurvivesInterruptions_exitWhileTrackingIsLost',
    (tester) async {
      final app = _Editor(tester);
      await app.open();
      await app.place();
      await app.select();
      await app.ready(ArTracking.insufficientLight);
      await app.back();
      expect(find.text('Discard Changes'), findsOneWidget);
    },
  );

  testWidgets(
    'arPlacement_editorStateSurvivesInterruptions_sessionFailureWithAPendingModel',
    (tester) async {
      final app = _Editor(tester);
      await app.open();
      await app.place();
      await app.addFromCatalog();
      app.session.emit(const ArSessionFailed(ArSessionError.runtimeFailed));
      await settleScreens(tester);
      expect(
        find.text('If you retry, the items you placed will be removed.'),
        findsOneWidget,
      );
      await tester.tap(find.text('Retry'));
      await tester.pump();
      await app.ready();
      expect(app.editor.state, const ArEditorState());
      expect(find.text(_placeHint), findsNothing);
      expect(find.bySemanticsLabel('Add item'), findsOneWidget);
    },
  );

  testWidgets(
    'arSessionSetup_limitedTrackingInTheEditor_restoreHintAfter10Seconds',
    (tester) async {
      final app = _Editor(tester);
      await app.open();
      await app.place();
      app.session.snapshot = Uint8List.fromList([1, 2, 3]);
      await app.ready(ArTracking.insufficientFeatures);
      expect(find.text(_returnHint), findsNothing);
      // Another reason does not start the time again.
      await tester.pump(const Duration(seconds: 5));
      await app.ready(ArTracking.initializing);
      await tester.pump(const Duration(seconds: 5));
      await settleScreens(tester);
      expect(find.text(_returnHint), findsOneWidget);
      expect(find.byType(Image), findsOneWidget);
      expect(find.text('Cancel'), findsOneWidget);
      expect(find.text('Restart'), findsNothing);
      expect(find.bySemanticsLabel('Add item'), findsNothing);
      await tester.pump(const Duration(seconds: 1));
      await app.ready();
      expect(find.text(_returnHint), findsNothing);
      expect(find.bySemanticsLabel('Add item'), findsOneWidget);
      expect(app.editor.state.placed, hasLength(1));
    },
  );

  testWidgets('arSessionSetup_limitedTrackingInTheEditor_cancelWithoutModels', (
    tester,
  ) async {
    final app = _Editor(tester);
    await app.open();
    await app.ready(ArTracking.excessiveMotion);
    await tester.tap(find.text('Cancel'));
    await settleScreens(tester);
    expect(app.left, isTrue);
  });

  testWidgets('arPlacement_editorControlsAreAccessible_focusOrder', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    final app = _Editor(tester);
    await app.open();
    await tester.pump(const Duration(seconds: 3));
    await settleScreens(tester);
    List<String> order() => tester.semantics
        .simulatedAccessibilityTraversal()
        .map((node) => node.label)
        .where((label) => label.isNotEmpty)
        .toList();
    expect(order(), [
      'Cancel',
      'Take photo',
      'Add item',
      'Record video',
      'Save',
    ]);
    await app.addFromCatalog();
    expect(order(), [
      'Model 201. $_placeHint',
      'Cancel',
      'Remove item',
      'Place item',
      'Replace item',
      'Save',
    ]);
    semantics.dispose();
  });

  testWidgets('arPlacement_editorControlsAreAccessible_announcements', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    List<String> said() => [
      for (final a in tester.takeAnnouncements()) a.message,
    ];
    final app = _Editor(tester);
    await app.open();
    await app.addFromCatalog();
    said();
    app.editor.aim(surfaceFits: true);
    await settleScreens(tester);
    expect(said(), ['Surface fits. You can place the item.']);
    // Not more often than every two seconds, and then the latest.
    app.editor.aim(surfaceFits: false);
    await tester.pump(const Duration(milliseconds: 100));
    await tester.pump(const Duration(milliseconds: 100));
    expect(said(), isEmpty);
    await tester.pump(const Duration(seconds: 2));
    expect(said(), ["Surface doesn't fit. $_floorHint"]);
    await tester.pump(const Duration(seconds: 2));
    app.editor.aim(surfaceFits: true);
    await settleScreens(tester);
    said();
    await app.tap('Place item');
    expect(said(), ['Model 201 placed']);
    await app.select();
    expect(said(), ['Model 201 selected']);
    await app.tap('Done');
    expect(said(), ['Selection cleared']);
    await app.select();
    said();
    await app.tap('Delete item');
    expect(said(), ['Model 201 removed']);
    semantics.dispose();
  });

  testWidgets('arPlacement_editorControlsAreAccessible_largestFont', (
    tester,
  ) async {
    final app = _Editor(tester);
    await app.open(textScale: 2, width: 320);
    Rect rect(String label) =>
        tester.getRect(find.bySemanticsLabel(label).last);
    expect(rect('Add item').bottom, lessThan(rect('Cancel').top));
    expect(rect('Cancel').center.dy, rect('Save').center.dy);
    for (final label in ['Take photo', 'Add item', 'Cancel', 'Save']) {
      expect(rect(label).height, greaterThanOrEqualTo(48));
      expect(rect(label).width, greaterThanOrEqualTo(48));
    }
    app.editor.holdLoading = true;
    await app.tap('Add item');
    expect(tester.takeException(), isNull);
  });
}
