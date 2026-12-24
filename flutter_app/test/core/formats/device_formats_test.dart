import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';

/// The device time zone is replaced by a fixed offset.
DeviceFormats _formats(
  String? region, {
  bool h24 = false,
  int offsetHours = 0,
}) => DeviceFormats(
  region: region,
  use24HourFormat: h24,
  toLocal: (time) => time.add(Duration(hours: offsetHours)),
);

final _time = DateTime.utc(2026, 12, 12, 15, 5);

void main() {
  const numbers = 'localization_localeAwareNumberFormatting';
  for (final (scenario, region, small, big) in [
    ('usRegion', 'US', '3.25', '1,234.5'),
    ('regionWithItsOwnEnglishData', 'DE', '3,25', '1.234,5'),
    ('regionWithoutEnglishData', 'UA', '3.25', '1,234.5'),
    ('unknownRegion', 'ZZ', '3.25', '1,234.5'),
    ('missingRegion', null, '3.25', '1,234.5'),
  ]) {
    test('${numbers}_$scenario', () {
      expect(_formats(region).formatNumber(3.25), small);
      expect(_formats(region).formatNumber(1234.5), big);
    });
  }

  test('${numbers}_regionalGroupingAndFractionDigits', () {
    expect(_formats('IN').formatNumber(1234567), '12,34,567');
    expect(_formats('DE').formatNumber(12.5, minFractionDigits: 2), '12,50');
  });

  const dates = 'localization_localeAwareDateAndTimeFormatting';
  for (final (scenario, region, h24, expected) in [
    ('usRegion', 'US', false, 'Saturday, December 12, 2026 at 3:05\u202FPM'),
    ('noEnglishLocaleData', 'UA', true, 'Saturday, 12 December 2026 at 15:05'),
    ('englishLocaleData', 'DE', true, 'Saturday, 12 December 2026 at 15:05'),
    (
      'twelveHourInDayFirstRegion',
      'UA',
      false,
      'Saturday, 12 December 2026 at 3:05\u202Fpm',
    ),
    ('userOverrides24Hour', 'US', true, 'Saturday, December 12, 2026 at 15:05'),
    ('unknownRegion', 'ZZ', true, 'Saturday, 12 December 2026 at 15:05'),
  ]) {
    test('${dates}_$scenario', () {
      expect(_formats(region, h24: h24).formatDateTime(_time), expected);
    });
  }

  test('${dates}_exportDateNearMidnight', () {
    final halfPastMidnight = DateTime.utc(2026, 12, 12, 22, 30);
    expect(
      _formats('US', offsetHours: 2).formatDate(halfPastMidnight),
      'Sunday, December 13, 2026',
    );
  });

  test('${dates}_timeZoneChangedAfterSaving', () {
    final saved = DateTime.utc(2026, 12, 12, 8);
    expect(
      _formats('UA', h24: true, offsetHours: 2).formatTime(saved),
      '10:00',
    );
    expect(_formats('UA', h24: true).formatTime(saved), '08:00');
  });

  test('${dates}_midnightAndNoonInTwelveHourFormat', () {
    expect(_formats('US').formatTime(DateTime.utc(2026)), '12:00\u202FAM');
    expect(
      _formats('US').formatTime(DateTime.utc(2026, 1, 1, 12)),
      '12:00\u202FPM',
    );
  });
}
