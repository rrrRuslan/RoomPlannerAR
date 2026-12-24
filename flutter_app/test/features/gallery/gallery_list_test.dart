import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

GalleryItem _item(String name, DateTime savedAt) => GalleryItem(
  id: name,
  kind: GalleryItemKind.design,
  name: name,
  savedAt: savedAt,
);

Future<void> _pump(
  WidgetTester tester,
  GalleryState state, {
  GalleryItemKind kind = GalleryItemKind.design,
}) async {
  tester.view.physicalSize = const Size(390 * 2, 844 * 2);
  tester.view.devicePixelRatio = 2;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(
    MaterialApp(
      theme: AppTheme.light(),
      supportedLocales: AppLocalizations.supportedLocales,
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      home: GalleryView(
        state: state,
        kind: kind,
        now: DateTime.utc(2026, 12, 14, 12),
        formats: DeviceFormats(region: 'US', toLocal: (time) => time),
      ),
    ),
  );
  await tester.pump();
}

void main() {
  testWidgets('gallery_groupingByDate_threeGroupsWithHeaders', (tester) async {
    await _pump(
      tester,
      GalleryState.content([
        _item('March', DateTime.utc(2026, 3)),
        _item('December', DateTime.utc(2026, 12, 10)),
        _item('November', DateTime.utc(2026, 11, 20)),
      ]),
    );
    double top(String text) => tester.getTopLeft(find.text(text)).dy;
    final order = [
      'Previous 7 Days',
      'December',
      'Previous 30 Days',
      'November',
    ];
    for (var i = 1; i < order.length; i++) {
      expect(top(order[i]), greaterThan(top(order[i - 1])));
    }
    await tester.scrollUntilVisible(
      find.text('March'),
      100,
      scrollable: find.descendant(
        of: find.byType(CustomScrollView),
        matching: find.byType(Scrollable),
      ),
    );
    expect(find.text('Older'), findsOneWidget);
  });

  for (final (kind, scenario, title, hint, error) in [
    (
      GalleryItemKind.design,
      'noDesigns',
      'There are no designs here!',
      'Press the + button and create your new design',
      'Could not load your designs.',
    ),
    (
      GalleryItemKind.scan,
      'noScans',
      'There are no scans here!',
      'Press the + button and create your new scan',
      'Could not load your scans.',
    ),
  ]) {
    testWidgets('gallery_emptyTabState_$scenario', (tester) async {
      await _pump(tester, const GalleryState.empty(), kind: kind);
      expect(find.text('0 items'), findsOneWidget);
      expect(find.text(title), findsOneWidget);
      expect(find.text(hint), findsOneWidget);
    });

    testWidgets('gallery_galleryContentLoading_errorText_${kind.name}', (
      tester,
    ) async {
      await _pump(tester, const GalleryState.error(), kind: kind);
      expect(find.text('Something went wrong'), findsOneWidget);
      expect(find.text(error), findsOneWidget);
      expect(find.text('Retry'), findsOneWidget);
      expect(find.textContaining('item'), findsNothing);
    });
  }

  testWidgets('gallery_galleryContentLoading_skeletonIsOneLoadingNode', (
    tester,
  ) async {
    await _pump(tester, const GalleryState.loading());
    expect(find.bySemanticsLabel('Loading'), findsOneWidget);
    expect(find.textContaining('item'), findsNothing);
    expect(tester.binding.hasScheduledFrame, isTrue);
  });

  testWidgets('gallery_galleryAccessibility_reducedMotionStillSkeleton', (
    tester,
  ) async {
    tester.platformDispatcher.accessibilityFeaturesTestValue =
        const FakeAccessibilityFeatures(disableAnimations: true);
    addTearDown(tester.platformDispatcher.clearAccessibilityFeaturesTestValue);
    await _pump(tester, const GalleryState.loading());
    await tester.pumpAndSettle();
    expect(find.bySemanticsLabel('Loading'), findsOneWidget);
  });
}
