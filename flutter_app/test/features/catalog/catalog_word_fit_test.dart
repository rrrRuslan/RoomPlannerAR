import 'dart:convert';
import 'dart:io';

import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_screens.dart';

const prefix = 'modelCatalog_catalogScreensAreAccessible';

/// Names of the real catalog, the source of the upload.
List<String> sourceNames(String file, String list) {
  final json = jsonDecode(
    File('../infra/catalog/source/$file').readAsStringSync(),
  ) as Map<String, dynamic>;
  return [
    for (final item in json[list] as List<dynamic>)
      (item as Map<String, dynamic>)['name'] as String,
  ];
}

/// Words drawn on more than one line.
List<String> brokenWords(RenderParagraph paragraph) {
  final text = paragraph.text.toPlainText();
  return [
    for (final word in RegExp(r'[^\s-]+').allMatches(text))
      if (paragraph
              .getBoxesForSelection(
                TextSelection(baseOffset: word.start, extentOffset: word.end),
              )
              .map((box) => box.top.round())
              .toSet()
              .length >
          1)
        word[0]!,
  ];
}

List<RenderParagraph> paragraphsIn(WidgetTester tester, Finder finder) => [
  for (final element
      in find
          .descendant(of: finder, matching: find.byType(RichText))
          .evaluate())
    element.renderObject! as RenderParagraph,
];

/// Words that do not fit even at 80 %: their break stays.
const tooLong = {'Contemporary'};

/// Every plate: no broken word but [breaking] ones, the font between 80 % and the usual one, and
/// the width it was told is the width it has.
void checkPlates(
  WidgetTester tester, {
  required double textScale,
  Set<String> breaking = const {},
}) {
  final broken = <String>{};
  final plates = find.byType(TitlePlate);
  for (var i = 0; i < plates.evaluate().length; i++) {
    final plate = plates.at(i);
    final widget = tester.widget<TitlePlate>(plate);
    expect(
      tester.getSize(plate).width,
      moreOrLessEquals(widget.width, epsilon: 0.01),
      reason: widget.name,
    );
    for (final paragraph in paragraphsIn(tester, plate)) {
      final words = brokenWords(paragraph);
      broken.addAll(words);
      final factor = paragraph.textScaler.scale(10) / (10 * textScale);
      expect(factor, inInclusiveRange(0.8 - 1e-9, 1 + 1e-9));
      // A break is left only at the smallest font.
      if (words.isNotEmpty) expect(factor, moreOrLessEquals(0.8));
    }
  }
  expect(broken, breaking);
}

/// A view tall enough to build every card. Only after the transitions: their
/// snapshot cannot be that large.
Future<void> showEverything(WidgetTester tester, double width) async {
  tester.view.physicalSize = Size(width * 2, 40000 * 2);
  await settleScreens(tester);
}

void main() {
  setUpAll(() async {
    // The real font of Android: the test font is far wider than any.
    final fonts =
        '${Platform.environment['FLUTTER_ROOT']}'
        '/bin/cache/artifacts/material_fonts';
    final loader = FontLoader('Roboto');
    for (final weight in ['Regular', 'Medium', 'Bold']) {
      final bytes = File('$fonts/Roboto-$weight.ttf').readAsBytesSync();
      loader.addFont(Future.value(ByteData.sublistView(bytes)));
    }
    await loader.load();
  });

  final names = sourceNames('models.json', 'models');
  final categories = sourceNames('menu.json', 'categories');

  for (final width in [360.0, 390.0]) {
    for (final scale in [1.0, 1.12, 1.24, 1.3, 1.35, 1.6, 2.0, 3.1]) {
      final at = '${width.toInt()}at${(scale * 100).round()}';

      testWidgets('${prefix}_noModelNameIsBrokenInAWord$at', (tester) async {
        expect(names, hasLength(74));
        final models = modelsJson(
          models: [
            for (final (i, name) in names.indexed)
              modelJson(300 + i, sofas, tags: [tKitchen], name: name),
          ],
        );
        final screens = CatalogScreens(
          state: CatalogState.content(testCatalog(models: models)),
        );
        // Tall enough to show "Sofas" without scrolling.
        await screens.pump(
          tester,
          textScale: scale,
          width: width,
          height: 3000,
        );
        await screens.open(tester, 'Sofas');
        await showEverything(tester, width);

        expect(find.byType(TitlePlate), findsNWidgets(74));
        // With Roboto only the list at the largest font is too narrow even
        // for 80 %.
        checkPlates(
          tester,
          textScale: scale,
          breaking: scale == 3.1 ? tooLong : const {},
        );
      });

      testWidgets('${prefix}_noCategoryNameIsBrokenInAWord$at', (tester) async {
        final ids = [for (var i = 0; i < categories.length; i++) id(500 + i)];
        final menu = menuJson(
          rooms: [roomJson(kitchen, 'Kitchen', tag: tKitchen, categories: ids)],
        );
        menu['categories'] = [
          for (final (i, name) in categories.indexed)
            {'id': ids[i], 'name': name, 'active': i.isEven},
        ];
        final screens = CatalogScreens(
          state: CatalogState.content(testCatalog(menu: menu)),
        );
        await screens.pump(tester, textScale: scale, width: width);
        await showEverything(tester, width);

        expect(find.byType(TitlePlate), findsNWidgets(categories.length));
        checkPlates(tester, textScale: scale);
      });

      testWidgets('${prefix}_noFilterTypeIsBrokenInAWord$at', (tester) async {
        final screens = CatalogScreens();
        // Tall enough to show "Sofas" without scrolling.
        await screens.pump(
          tester,
          textScale: scale,
          width: width,
          height: 3000,
        );
        await screens.open(tester, 'Sofas');
        await tester.tap(find.byTooltip('Filter'));
        await settleScreens(tester);

        for (final type in ['Material', 'Color']) {
          final name = find.text(type);
          await tester.ensureVisible(name);
          await tester.pump();
          expect(
            brokenWords(
              tester.renderObject<RenderParagraph>(
                find.descendant(of: name, matching: find.byType(RichText)),
              ),
            ),
            isEmpty,
          );
        }
        final name = tester.getRect(find.text('Material'));
        // The room type has a tag chosen: the first "Any" is of "Material".
        final below =
            tester.getRect(find.text('Any').first).top >= name.bottom - 0.5;
        // Beside the name while both fit, under it otherwise.
        expect(below, scale == 3.1 && width == 360);
      });
    }

    testWidgets('${prefix}_filterValueGoesUnderALongTypeName${width.toInt()}', (
      tester,
    ) async {
      final tags = tagsJson();
      final types = tags['tagTypes'] as List<Map<String, dynamic>>;
      tags['tagTypes'] = [
        for (final type in types)
          {...type, if (type['name'] == 'Material') 'name': 'Upholstery'},
      ];
      final screens = CatalogScreens(
        state: CatalogState.content(testCatalog(tags: tags)),
      );
      await screens.pump(tester, textScale: 3.1, width: width, height: 3000);
      await screens.open(tester, 'Sofas');
      await tester.tap(find.byTooltip('Filter'));
      await settleScreens(tester);

      final name = find.text('Upholstery');
      expect(
        brokenWords(
          tester.renderObject<RenderParagraph>(
            find.descendant(of: name, matching: find.byType(RichText)),
          ),
        ),
        isEmpty,
      );
      expect(
        tester.getRect(find.text('Any').first).top,
        greaterThanOrEqualTo(tester.getRect(name).bottom - 0.5),
      );
    });
  }

  // With Roboto both still fit at 360; they do not at 320. The wider font of
  // an iPhone needs the second line at 360 already.
  for (final (width, under) in [(360.0, false), (320.0, true)]) {
    testWidgets('${prefix}_filterTitleAndClearAllAt${width.toInt()}', (
      tester,
    ) async {
      final semantics = tester.ensureSemantics();
      final screens = CatalogScreens();
      await screens.pump(tester, textScale: 3.1, width: width, height: 3000);
      await screens.open(tester, 'Sofas');
      await tester.tap(find.byTooltip('Filter'));
      await settleScreens(tester);

      // "Filter" is also the tooltip of the button under the sheet.
      final title = find.text('Filter').last;
      expect(
        brokenWords(
          tester.renderObject<RenderParagraph>(
            find.descendant(of: title, matching: find.byType(RichText)),
          ),
        ),
        isEmpty,
      );
      final clear = find.widgetWithText(TextButton, 'Clear All');
      expect(tester.getRect(clear).top >= tester.getRect(title).bottom, under);
      expect(tester.getSize(clear).height, greaterThanOrEqualTo(48));
      final read = [
        for (final node in tester.semantics.simulatedAccessibilityTraversal())
          node.label,
      ];
      expect(read.indexOf('Clear All'), read.indexOf('Filter') + 1);
      semantics.dispose();
    });
  }

  testWidgets('${prefix}_clearAllStaysBesideTheFilterTitle', (tester) async {
    final screens = CatalogScreens();
    await screens.pump(tester);
    await screens.open(tester, 'Sofas');
    await tester.tap(find.byTooltip('Filter'));
    await settleScreens(tester);

    final title = tester.getRect(find.text('Filter').last);
    final clear = tester.getRect(find.widgetWithText(TextButton, 'Clear All'));
    expect(clear.left, greaterThan(title.right));
    expect(clear.center.dy, moreOrLessEquals(title.center.dy, epsilon: 1));
    expect(clear.right, 390 - 16);
  });

  for (final (scale, columns) in [(1.19, 3), (1.2, 2)]) {
    testWidgets('${prefix}_columnsAt${(scale * 100).round()}', (tester) async {
      late int found;
      await tester.pumpWidget(
        MediaQuery(
          data: MediaQueryData(textScaler: TextScaler.linear(scale)),
          child: Builder(
            builder: (context) {
              found = catalogColumns(context, 390);
              return const SizedBox.shrink();
            },
          ),
        ),
      );
      expect(found, columns);
    });
  }

  for (final (width, factor) in [
    (1.0, 1.0),
    (0.92, 0.9),
    (0.81, 0.8),
    (0.5, 0.8),
  ]) {
    testWidgets('${prefix}_titleFontForARoomOf${(width * 100).round()}', (
      tester,
    ) async {
      const word = 'Contemporary';
      late double needed;
      await tester.pumpWidget(
        MaterialApp(
          theme: ThemeData(platform: TargetPlatform.android),
          home: Material(
            child: Builder(
              builder: (context) {
                needed = textWidths(
                  context,
                  word,
                  Theme.of(context).textTheme.titleSmall,
                ).word;
                return const SizedBox.shrink();
              },
            ),
          ),
        ),
      );
      final plate = needed * width + 16.5;
      await tester.pumpWidget(
        MaterialApp(
          theme: ThemeData(platform: TargetPlatform.android),
          home: Material(
            child: Center(
              child: SizedBox(
                width: plate,
                child: TitlePlate(name: word, width: plate),
              ),
            ),
          ),
        ),
      );

      final paragraph = paragraphsIn(tester, find.byType(TitlePlate)).single;
      expect(
        paragraph.textScaler.scale(10) / 10,
        moreOrLessEquals(factor, epsilon: 1e-9),
      );
      // Too long even for the smallest font: the break stays.
      expect(brokenWords(paragraph), width < 0.8 ? [word] : isEmpty);
    });
  }
}
