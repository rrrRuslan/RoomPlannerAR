import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/part_validator.dart';

import '../../support/launch_fixtures.dart';

Uint8List _raw(String text) => Uint8List.fromList(utf8.encode(text));

void main() {
  group('appLaunch_launchDataPartsAreValidatedIndependently', () {
    test('everyValidPartPasses', () {
      for (final entry in validBodies().entries) {
        expect(validatePart(entry.key, entry.value).isValid, isTrue);
      }
    });

    test('validEmptyCatalogIsValid', () {
      final bodies = validBodies(emptyCatalog: true);
      expect(
        validatePart(LaunchPart.menu, bodies[LaunchPart.menu]!).isValid,
        isTrue,
      );
      expect(
        validatePart(LaunchPart.models, bodies[LaunchPart.models]!).isValid,
        isTrue,
      );
    });

    test('notJsonRootNotObjectOrBrokenUtf8IsInvalid', () {
      for (final bytes in [
        _raw('not json'),
        _raw('[]'),
        _raw('null'),
        Uint8List.fromList([0xFF, 0xFE, 0x7B, 0x7D]),
        Uint8List(0),
      ]) {
        expect(validatePart(LaunchPart.guide, bytes).isValid, isFalse);
      }
    });

    test('missingOrWrongTopLevelFieldIsInvalid', () {
      expect(validatePart(LaunchPart.guide, _raw('{}')).isValid, isFalse);
      expect(
        validatePart(LaunchPart.guide, _raw('{"topics":null}')).isValid,
        isFalse,
      );
      expect(
        validatePart(LaunchPart.guide, _raw('{"topics":{}}')).isValid,
        isFalse,
      );
      expect(
        validatePart(LaunchPart.clientConfig, _raw('{}')).isValid,
        isFalse,
      );
    });

    test('elementWithoutUuidIdIsInvalid', () {
      expect(
        validatePart(LaunchPart.guide, _raw('{"topics":[{}]}')).isValid,
        isFalse,
      );
      expect(
        validatePart(LaunchPart.guide, _raw('{"topics":[{"id":"1"}]}')).isValid,
        isFalse,
      );
      expect(
        validatePart(
          LaunchPart.guide,
          _raw('{"topics":[{"id":null}]}'),
        ).isValid,
        isFalse,
      );
      expect(
        validatePart(
          LaunchPart.guide,
          _raw('{"topics":[{"id":"${uuidA.toUpperCase()}"}]}'),
        ).isValid,
        isTrue,
      );
    });

    test('referenceThatIsNotAUuidIsInvalid', () {
      final body = _raw('{"models":[{"id":"$uuidA","categoryId":"nope"}]}');
      expect(validatePart(LaunchPart.models, body).isValid, isFalse);
    });

    test('nullInOptionalFieldMeansAbsentUnknownFieldsAreIgnored', () {
      final body = _raw(
        '{"topics":[{"id":"$uuidA","title":null,"future":{"a":1}}],"extra":1}',
      );
      expect(validatePart(LaunchPart.guide, body).isValid, isTrue);
    });

    test('stringInsteadOfNumberOrBooleanIsInvalid', () {
      expect(
        validatePart(
          LaunchPart.models,
          _raw('{"models":[{"id":"$uuidA","version":"12"}]}'),
        ).isValid,
        isFalse,
      );
      expect(
        validatePart(
          LaunchPart.menu,
          _raw('{"rooms":[],"categories":[{"id":"$uuidA","active":"true"}]}'),
        ).isValid,
        isFalse,
      );
    });

    test('integerWithFractionExponentOrBeyondInt64IsInvalid', () {
      for (final value in ['1.0', '1e2', '99999999999999999999']) {
        expect(
          validatePart(
            LaunchPart.models,
            _raw('{"models":[{"id":"$uuidA","version":$value}]}'),
          ).isValid,
          isFalse,
          reason: value,
        );
      }
    });

    test('arrayLongerThanMaxItemsIsStillValid', () {
      final topics = [
        for (var i = 0; i < 300; i++)
          {'id': '00000000-0000-4000-8000-${i.toString().padLeft(12, '0')}'},
      ];
      expect(
        validatePart(LaunchPart.guide, jsonBytes({'topics': topics})).isValid,
        isTrue,
      );
    });

    test('wrongNestedTypeIsInvalid', () {
      final body = _raw('{"models":[{"id":"$uuidA","placement":"floor"}]}');
      expect(validatePart(LaunchPart.models, body).isValid, isFalse);
    });
  });

  group('appLaunch_launchDataPartsAreValidatedIndependently_oversize', () {
    Uint8List padded(int total) {
      const head = '{"topics":[],"pad":"';
      const tail = '"}';
      final fill = total - head.length - tail.length;
      return _raw('$head${'a' * fill}$tail');
    }

    test('exactlyTheLimitIsStillValid', () {
      final bytes = padded(maxPartBytes);
      expect(bytes.length, maxPartBytes);
      expect(validatePart(LaunchPart.guide, bytes).isValid, isTrue);
    });

    test('oneByteOverTheLimitIsInvalid', () {
      final check = validatePart(LaunchPart.guide, padded(maxPartBytes + 1));
      expect(check.isValid, isFalse);
      expect(check.reason, PartInvalidReason.oversize);
    });
  });

  group(
    'appLaunch_launchDataPartsAreValidatedIndependently_offMainIsolate',
    () {
      test('largeBodyGivesTheSameResultAsInPlaceParsing', () async {
        // About 200 KiB of valid JSON: parsed in a separate isolate.
        final topics = [
          for (var i = 0; i < 3000; i++)
            {'id': '00000000-0000-4000-8000-${i.toString().padLeft(12, '0')}'},
        ];
        final big = _raw(jsonEncode({'topics': topics, 'pad': 'x' * 150000}));
        expect(big.length, greaterThan(inlineParseBytes));
        final off = await validatePartOffMainIsolate(LaunchPart.guide, big);
        final inPlace = validatePart(LaunchPart.guide, big);
        expect(off.isValid, inPlace.isValid);
        expect(off.json, inPlace.json);
      });

      test('largeInvalidBodyIsInvalid', () async {
        final big = _raw('[${'1,' * 100000}1]');
        final off = await validatePartOffMainIsolate(LaunchPart.guide, big);
        expect(off.isValid, isFalse);
      });
    },
  );
}
