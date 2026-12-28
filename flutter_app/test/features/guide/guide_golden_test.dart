import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';

import '../../support/guide_screens.dart';

/// A 24x24 black circle on a clear background, as the icons of the guide are.
const _circle =
    'iVBORw0KGgoAAAANSUhEUgAAABgAAAAYCAYAAADgdz34AAAAP0lEQVR42mNgGCngPw5MM4Mptug/mZimhhNtCU0t+E8lPDAW/KcyHrVgJFow9PPB8CiL6FJc06XCoVuVOfgBALfdOtRcKHGAAAAAAElFTkSuQmCC';

late Map<String, File> pictures;

Future<void> golden(
  WidgetTester tester,
  GuideScreens screens,
  String name, {
  double textScale = 1,
  double width = 390,
}) async {
  await screens.pump(tester, textScale: textScale, width: width);
  // The icons are files: decoded on the real event loop.
  for (var i = 0; i < 10; i++) {
    await tester.runAsync(
      () => Future<void>.delayed(const Duration(milliseconds: 30)),
    );
    await tester.pump(const Duration(milliseconds: 100));
  }
  await expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('goldens/$name.png'),
  );
}

void main() {
  setUpAll(() {
    final directory = Directory.systemTemp.createTempSync('guide-golden');
    pictures = {
      'icon1': File('${directory.path}/i.png')
        ..writeAsBytesSync(base64Decode(_circle)),
    };
  });

  final states = {
    'content': () => guideSnapshot(someTopics()),
    'loading': () => guideSnapshot(null, attempt: AttemptStatus.running),
    'empty': () => guideSnapshot([]),
    'offline': () => guideSnapshot(null, failure: PartFailure.offline),
    'error': () => guideSnapshot(null, failure: PartFailure.server),
  };
  for (final (suffix, mode) in [
    ('', ThemeMode.light),
    ('_dark', ThemeMode.dark),
  ]) {
    for (final MapEntry(key: name, value: snapshot) in states.entries) {
      testWidgets('userGuide_golden_$name$suffix', (tester) async {
        await golden(
          tester,
          GuideScreens(
            snapshot: snapshot(),
            themeMode: mode,
            pictures: pictures,
          ),
          '$name$suffix',
        );
      });
    }
  }

  testWidgets('userGuide_golden_contentIos', (tester) async {
    await golden(
      tester,
      GuideScreens(platform: TargetPlatform.iOS, pictures: pictures),
      'content_ios',
    );
  });

  for (final (name, platform, scale) in [
    ('android', TargetPlatform.android, 2.0),
    ('ios', TargetPlatform.iOS, 3.1),
  ]) {
    testWidgets('userGuide_golden_largestFont_$name', (tester) async {
      await golden(
        tester,
        GuideScreens(platform: platform, pictures: pictures),
        'content_largestFont_$name',
        textScale: scale,
        width: 360,
      );
    });
  }
}
