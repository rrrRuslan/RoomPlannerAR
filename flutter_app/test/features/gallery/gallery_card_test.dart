import 'dart:io';
import 'dart:math';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_card.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

GalleryItem _item(String name, DateTime savedAt, {String? preview}) =>
    GalleryItem(
      id: name,
      kind: GalleryItemKind.design,
      name: name,
      savedAt: savedAt,
      previewPath: preview,
    );

const _date = 'Saturday, December 12, 2026 at 3:05\u202FPM';

Future<void> _pump(
  WidgetTester tester,
  List<GalleryItem> items, {
  double textScale = 1,
}) async {
  tester.view.physicalSize = const Size(390 * 2, 844 * 2);
  tester.view.devicePixelRatio = 2;
  tester.platformDispatcher.textScaleFactorTestValue = textScale;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
  await tester.pumpWidget(
    MaterialApp(
      theme: AppTheme.light(),
      supportedLocales: AppLocalizations.supportedLocales,
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      home: Scaffold(
        body: ListView(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          children: [
            for (final item in items) GalleryCard(item: item, date: _date),
          ],
        ),
      ),
    ),
  );
  await tester.pump();
}

/// Waits on the real event loop until the failed reads of the previews have
/// put [count] placeholders on screen; gives up after 5 seconds.
Future<void> _placeholders(WidgetTester tester, int count) async {
  for (var i = 0; i < 500; i++) {
    await tester.pump();
    if (find.byIcon(Icons.image).evaluate().length == count) return;
    await Future<void>.delayed(const Duration(milliseconds: 10));
  }
}

void main() {
  final kitchen = _item('Kitchen', DateTime.utc(2026, 12, 12, 15, 5));

  testWidgets('gallery_galleryItemCard_cardContent', (tester) async {
    await _pump(tester, [kitchen]);
    expect(find.text('Kitchen'), findsOneWidget);
    expect(find.text(_date), findsOneWidget);
    expect(find.bySemanticsLabel('Kitchen, $_date'), findsOneWidget);
    expect(
      tester.getSize(find.byType(GalleryCard)),
      const Size(390 - 32, kGalleryCardMinHeight),
    );
  });

  testWidgets('gallery_galleryItemCard_previewShown', (tester) async {
    await _pump(tester, [
      _item('Kitchen', kitchen.savedAt, preview: '/previews/kitchen.png'),
    ]);
    final image = tester.widget<Image>(find.byType(Image)).image;
    expect(
      ((image as ResizeImage).imageProvider as FileImage).file.path,
      '/previews/kitchen.png',
    );
    expect(image.width, (390 - 32) * 2);
  });

  testWidgets('gallery_galleryItemCard_missingPreview', (tester) async {
    // The missing file fails on the real event loop.
    await tester.runAsync(() async {
      await _pump(tester, [
        kitchen,
        _item('Gone', kitchen.savedAt, preview: '/nowhere/preview.png'),
      ]);
      await _placeholders(tester, 2);
    });
    await tester.pump();
    await tester.pump();
    expect(find.byIcon(Icons.image), findsNWidgets(2));
    expect(find.text('Gone'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('gallery_galleryItemCard_corruptedPreview', (tester) async {
    final directory = Directory.systemTemp.createTempSync('gallery_card');
    addTearDown(() => directory.deleteSync(recursive: true));
    final file = File('${directory.path}/broken.png')
      ..writeAsStringSync('not an image');
    await tester.runAsync(() async {
      await _pump(tester, [
        _item('Broken', kitchen.savedAt, preview: file.path),
      ]);
      await _placeholders(tester, 1);
    });
    await tester.pump();
    await tester.pump();
    expect(find.byIcon(Icons.image), findsOneWidget);
    expect(find.text('Broken'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  for (final scale in [1.0, 2.0, 3.0]) {
    testWidgets('gallery_galleryItemCard_placeholderAboveTextAt$scale', (
      tester,
    ) async {
      await _pump(tester, [kitchen], textScale: scale);
      final icon = tester.getRect(find.byIcon(Icons.image));
      final card = tester.getRect(find.byType(GalleryCard));
      final textTop = tester.getTopLeft(find.text('Kitchen')).dy - 16;
      expect(icon.top, greaterThanOrEqualTo(card.top + 8));
      expect(icon.bottom, lessThanOrEqualTo(textTop - 8));
      expect(icon.height, closeTo(min(48, textTop - card.top - 16), 0.5));
      expect(icon.center.dy, closeTo((card.top + textTop) / 2, 0.5));
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('gallery_galleryItemCard_longName', (tester) async {
    final name = 'A very long name of a design ' * 5;
    await _pump(tester, [_item(name, kitchen.savedAt)]);
    final text = tester.widget<Text>(find.text(name));
    expect(text.maxLines, 2);
    expect(text.overflow, TextOverflow.ellipsis);
    expect(find.bySemanticsLabel('$name, $_date'), findsOneWidget);
  });
}
