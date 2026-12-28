import 'dart:io';

import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../../support/guide_screens.dart';
import '../catalog/catalog_word_fit_test.dart' show brokenWords;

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

  const titles = [
    'Creating the First Session',
    'Save, Manage & Export PDF',
    'Model Categories Menu Operations',
  ];

  for (final (platform, scale) in [
    (TargetPlatform.android, 2.0),
    (TargetPlatform.iOS, 3.1),
  ]) {
    for (final width in [360.0, 320.0]) {
      testWidgets('userGuide_guideScreensAreAccessible_largestFontInTheMenu_'
          '${platform.name}${width.toInt()}', (tester) async {
        await GuideScreens(platform: platform)
            .pump(tester, textScale: scale, width: width, height: 3000);

        for (final text in [...titles, 'Designs', 'Scans', 'User Guide']) {
          final paragraph = tester.renderObject<RenderParagraph>(
            find.descendant(
              of: find.text(text),
              matching: find.byType(RichText),
            ),
          );
          expect(brokenWords(paragraph), isEmpty, reason: text);
          expect(paragraph.didExceedMaxLines, isFalse, reason: text);
        }
        // The icon goes over the title and there is no chevron.
        expect(find.byIcon(Icons.chevron_right), findsNothing);
      });
    }
  }
}
