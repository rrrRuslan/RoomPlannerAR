import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:intl/intl.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations_en.dart';

import '../../tool/arb_check.dart';

const _english = <String, dynamic>{
  'move': 'Move {name} to {room}',
  'items': '{count, plural, one{{count} item} other{{count} items}}',
  '@items': {
    'placeholders': {
      'count': {'type': 'int'},
    },
  },
};

void main() {
  test(
    'localization_pluralAndParameterizedStrings_englishSingularAndPlural',
    () {
      final l10n = AppLocalizationsEn();
      expect(l10n.galleryItemCount(0, '0'), '0 items');
      expect(l10n.galleryItemCount(1, '1'), '1 item');
      expect(l10n.galleryItemCount(2, '2'), '2 items');
    },
  );

  test('localization_pluralAndParameterizedStrings_languageWithMoreForms', () {
    String form(int count) => Intl.pluralLogic(
      count,
      locale: 'uk',
      one: 'one',
      few: 'few',
      many: 'many',
      other: 'other',
    );
    expect([1, 3, 5, 21].map(form), ['one', 'few', 'many', 'one']);
    // A translation without the needed form shows its `other`.
    expect(Intl.pluralLogic(3, locale: 'uk', other: 'other'), 'other');
  });

  test('localization_pluralAndParameterizedStrings_resourcesMatchEnglish', () {
    expect(checkArbDirectory(Directory('lib/l10n')), isEmpty);
  });

  test('localization_pluralAndParameterizedStrings_reorderedIsAllowed', () {
    expect(
      arbIssues(_english, {
        'move': '{room} <- {name}',
        'items': '{count, plural, few{{count} x} other{{count} y}}',
      }),
      isEmpty,
    );
  });

  test('localization_pluralAndParameterizedStrings_mismatchedPlaceholders', () {
    for (final translation in <Map<String, dynamic>>[
      {'move': 'Move {name}'},
      {'move': 'Move {name} to {rooms}'},
      {'move': 'Move {name} to {room} {extra}'},
      {'move': 'Move {name to {room}'},
      {'items': '{count} items'},
      {'items': '{count, plural, one{x {count}}}'},
      {
        'items': _english['items'],
        '@items': {
          'placeholders': {
            'count': {'type': 'String'},
          },
        },
      },
      {'unknown': 'x'},
      {'move': 1},
    ]) {
      expect(arbIssues(_english, translation), hasLength(1));
    }
  });

  test('localization_pluralAndParameterizedStrings_brokenEnglishIsAnError', () {
    expect(
      () => arbIssues({'a': 'Hi {name'}, {'a': 'x {name}'}),
      throwsFormatException,
    );
  });

  test('localization_pluralAndParameterizedStrings_strippedToEnglish', () {
    final directory = Directory.systemTemp.createTempSync('arb');
    addTearDown(() => directory.deleteSync(recursive: true));
    File('${directory.path}/app_en.arb')
        .writeAsStringSync('{"a": "Hi {name}", "b": "Bye"}');
    final translation = File('${directory.path}/app_uk.arb')
      ..writeAsStringSync('{"a": "Привіт", "b": "Бувай"}');

    expect(checkArbDirectory(directory, strip: true), hasLength(1));

    // gen-l10n takes a missing key from the English template.
    expect(translation.readAsStringSync(), isNot(contains('"a"')));
    expect(translation.readAsStringSync(), contains('"b"'));
    expect(checkArbDirectory(directory), isEmpty);
  });
}
