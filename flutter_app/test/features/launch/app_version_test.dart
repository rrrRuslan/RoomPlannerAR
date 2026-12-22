import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/launch/domain/app_version.dart';

int _cmp(String a, String b) =>
    AppVersion.tryParse(a)!.compareTo(AppVersion.tryParse(b)!);

void main() {
  test('appLaunch_versionComparison_numericComparison', () {
    expect(_cmp('2.9.3', '2.10.0'), lessThan(0));
    expect(_cmp('2.10.0', '2.9.3'), greaterThan(0));
  });

  test('appLaunch_versionComparison_missingComponents', () {
    expect(_cmp('2.1', '2.1.0'), 0);
    expect(_cmp('2', '2.0.0'), 0);
  });

  test('appLaunch_versionComparison_buildNumberAndSuffixAreIgnored', () {
    expect(_cmp('2.1.0+15', '2.1.0'), 0);
    expect(_cmp('2.1.0-beta', '2.1.0'), 0);
    expect(_cmp('2.1.0-beta+3', '2.1.0'), 0);
  });

  test('appLaunch_versionComparison_leadingZerosAreEqual', () {
    expect(_cmp('2.01.0', '2.1.0'), 0);
  });

  test('appLaunch_versionComparison_invalidValuesAreRejected', () {
    for (final value in [
      'abc',
      '',
      '-beta',
      'v2.1.0',
      ' 2.1.0',
      '2..1',
      '2.1.0.4',
      '2.1.x',
      '1234567890.0.0',
    ]) {
      expect(AppVersion.tryParse(value), isNull, reason: value);
    }
    expect(AppVersion.tryParse(null), isNull);
  });
}
