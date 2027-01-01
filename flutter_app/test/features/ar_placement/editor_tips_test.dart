import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/onboarding/domain/editor_tip.dart';

import '../../support/catalog_screens.dart';
import '../../support/editor_screen.dart';
import '../../support/fake_flag.dart';
import '../../support/icon_font.dart';

const _add = 'Tap + to add a new furniture item';
const _save = 'Tap Save when your design is ready';
const _capture =
    'You can also capture photos and videos of your design. They are saved to '
    "your device's gallery.";
const _remove = 'Tap the trash icon to delete the item';
const _confirm = 'Tap the check mark to confirm the item';
const _replace = 'Tap the arrows icon to replace the item with another one';

Map<EditorTipSet, MemoryFlag> _fresh({bool failWrites = false}) => {
  for (final set in EditorTipSet.values)
    set: MemoryFlag(failWrites: failWrites),
};

void main() {
  setUpAll(loadTextFont);

  Future<void> next(WidgetTester tester, [String label = 'Next']) async {
    await tester.tap(find.text(label));
    await settleScreens(tester);
  }

  /// "Your scene is ready" goes first.
  Future<EditorScreen> open(
    WidgetTester tester,
    Map<EditorTipSet, MemoryFlag> tips, {
    double textScale = 1,
    double width = 390,
  }) async {
    final app = EditorScreen(tester, tips: tips);
    await app.open(textScale: textScale, width: width);
    return app;
  }

  testWidgets('onboarding_editorBasicsTipsAreShownOnce_completed', (
    tester,
  ) async {
    final tips = _fresh();
    final app = await open(tester, tips);
    expect(find.text(_add), findsOneWidget);
    await next(tester);
    expect(find.text(_save), findsOneWidget);
    await next(tester);
    expect(find.text(_capture), findsOneWidget);
    await next(tester, 'Start');
    expect(find.text(_capture), findsNothing);
    expect(tips[EditorTipSet.basics]!.value, isTrue);
    expect(tips[EditorTipSet.editing]!.value, isFalse);
    await app.tap('Add item');
    await app.back();
    expect(find.text(_add), findsNothing);
  });

  testWidgets('onboarding_editorBasicsTipsAreShownOnce_interruptedRestart', (
    tester,
  ) async {
    final tips = _fresh();
    final app = await open(tester, tips);
    await next(tester);
    await app.ready(ArTracking.excessiveMotion);
    expect(find.text(_save), findsNothing);
    await tester.pump(const Duration(seconds: 1));
    await app.ready();
    expect(find.text(_add), findsOneWidget);
    expect(tips[EditorTipSet.basics]!.writes, 0);
  });

  testWidgets('onboarding_editorBasicsTipsAreShownOnce_afterTheReadyCard', (
    tester,
  ) async {
    final app = EditorScreen(tester, tips: _fresh());
    await app.open(ready: false);
    app.session.emitSetup(const SetupCompleted());
    await settleScreens(tester);
    await tester.tap(find.text('OK'));
    await settleScreens(tester);
    expect(find.text('Your scene is ready'), findsOneWidget);
    expect(find.text(_add), findsNothing);
    await tester.pump(const Duration(seconds: 3));
    await settleScreens(tester);
    expect(find.text(_add), findsOneWidget);
  });

  testWidgets('onboarding_modelEditingTipsAreShownOnce_completed', (
    tester,
  ) async {
    final tips = _fresh();
    final app = await open(tester, tips);
    await app.addFromCatalog();
    expect(find.text(_add), findsNothing);
    expect(find.text(_remove), findsOneWidget);
    await next(tester);
    expect(find.text(_confirm), findsOneWidget);
    await next(tester);
    expect(find.text(_replace), findsOneWidget);
    await next(tester, 'Start');
    expect(find.text(_replace), findsNothing);
    expect(tips[EditorTipSet.editing]!.value, isTrue);
    // The basics are independent: still to be shown.
    await app.tap('Remove item');
    expect(find.text(_add), findsOneWidget);
    await app.addFromCatalog();
    expect(find.text(_remove), findsNothing);
  });

  testWidgets('onboarding_modelEditingTipsAreShownOnce_interruptedRestart', (
    tester,
  ) async {
    final app = await open(tester, _fresh());
    await app.addFromCatalog();
    await next(tester);
    app.editor.aim(surfaceFits: true);
    await settleScreens(tester);
    await app.tap('Place item');
    expect(find.text(_confirm), findsNothing);
    await app.select();
    expect(find.text(_remove), findsOneWidget);
  });

  testWidgets('onboarding_editorTipsDoNotBlockTheEditor_controlsWork', (
    tester,
  ) async {
    final app = await open(tester, _fresh());
    await next(tester);
    await app.tap('Add item');
    expect(find.text('Catalog'), findsOneWidget);
    expect(find.text(_save), findsNothing);
  });

  testWidgets('onboarding_editorTipsDoNotBlockTheEditor_dialog', (
    tester,
  ) async {
    final tips = _fresh();
    final app = await open(tester, tips);
    await app.place();
    expect(find.text(_add), findsOneWidget);
    await next(tester);
    await app.back();
    expect(find.text(_save), findsNothing);
    await app.back();
    expect(find.text(_add), findsOneWidget);
  });

  testWidgets('onboarding_editorBasicsTipsAreShownOnce_markCannotBeSaved', (
    tester,
  ) async {
    final tips = _fresh(failWrites: true);
    await open(tester, tips);
    await next(tester);
    await next(tester);
    await next(tester, 'Start');
    expect(find.text(_capture), findsNothing);
    expect(tips[EditorTipSet.basics]!.value, isFalse);
  });

  testWidgets('arPlacement_editorControlsAreAccessible_tipBeforeThePanel', (
    tester,
  ) async {
    final semantics = tester.ensureSemantics();
    await open(tester, _fresh());
    expect(
      tester.semantics
          .simulatedAccessibilityTraversal()
          .map((node) => node.label)
          .where((label) => label.isNotEmpty)
          .take(3)
          .toList(),
      [_add, 'Next', 'Cancel'],
    );
    semantics.dispose();
  });

  testWidgets('onboarding_oneTimeScreensSupportLargeText_editorTips', (
    tester,
  ) async {
    final app = await open(tester, _fresh(), textScale: 2, width: 320);
    await app.addFromCatalog();
    expect(tester.takeException(), isNull);
    final button = tester.getRect(find.text('Next'));
    expect(
      button.bottom,
      lessThan(tester.getRect(find.bySemanticsLabel('Remove item')).top),
    );
    await next(tester);
    expect(find.text(_confirm), findsOneWidget);
  });
}
