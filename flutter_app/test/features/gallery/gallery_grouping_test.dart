import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_grouping.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

GalleryItem _item(String id, DateTime savedAt) => GalleryItem(
  id: id,
  kind: GalleryItemKind.design,
  name: id,
  savedAt: savedAt,
);

DateTime _utc(DateTime time) => time;

/// Kyiv in 2026: UTC+2, UTC+3 from 29 March 01:00 to 25 October 01:00 UTC.
DateTime _kyiv(DateTime time) {
  final summer =
      time.isAfter(DateTime.utc(2026, 3, 29, 1)) &&
      time.isBefore(DateTime.utc(2026, 10, 25, 1));
  return time.add(Duration(hours: summer ? 3 : 2));
}

void main() {
  const name = 'gallery_groupingByDate';
  final now = DateTime.utc(2026, 12, 14, 12);

  List<(GalleryGroup, List<String>)> group(
    List<GalleryItem> items, {
    DateTime? at,
  }) => [
    for (final section in groupByDate(items, now: at ?? now, toLocal: _utc))
      (section.group, [for (final item in section.items) item.id]),
  ].toList();

  void expectGroups(
    List<GalleryItem> items,
    List<(GalleryGroup, List<String>)> expected,
  ) {
    final actual = group(items);
    expect([for (final s in actual) s.$1], [for (final s in expected) s.$1]);
    expect([for (final s in actual) s.$2], [for (final s in expected) s.$2]);
  }

  test('${name}_threeGroups', () {
    expectGroups(
      [
        _item('march', DateTime.utc(2026, 3)),
        _item('december', DateTime.utc(2026, 12, 10)),
        _item('november', DateTime.utc(2026, 11, 20)),
      ],
      [
        (GalleryGroup.previous7Days, ['december']),
        (GalleryGroup.previous30Days, ['november']),
        (GalleryGroup.older, ['march']),
      ],
    );
  });

  test('${name}_boundaries', () {
    // Late in the day, so that the hours do not decide.
    DateTime ago(int days) => DateTime.utc(2026, 12, 14 - days, 23, 59);
    expectGroups(
      [
        for (final days in [0, 7, 8, 30, 31]) _item('$days', ago(days)),
      ],
      [
        (GalleryGroup.previous7Days, ['0', '7']),
        (GalleryGroup.previous30Days, ['8', '30']),
        (GalleryGroup.older, ['31']),
      ],
    );
  });

  test('${name}_sameMinute', () {
    expectGroups(
      [
        _item('first', DateTime.utc(2026, 12, 14, 15, 5, 10)),
        _item('second', DateTime.utc(2026, 12, 14, 15, 5, 40)),
      ],
      [
        (GalleryGroup.previous7Days, ['second', 'first']),
      ],
    );
  });

  test('${name}_dateInTheFuture', () {
    expectGroups(
      [
        _item('today', DateTime.utc(2026, 12, 14, 9)),
        _item('future', DateTime.utc(2027, 3)),
      ],
      [
        (GalleryGroup.previous7Days, ['future', 'today']),
      ],
    );
  });

  test('${name}_noEmptyGroups', () {
    expect(group(const []), isEmpty);
  });

  test('${name}_daysOfTheDeviceTimeZone', () {
    // 23:30 UTC on the 6th is already the 7th in Kyiv.
    final saved = DateTime.utc(2026, 12, 6, 23, 30);
    expect(calendarAgeInDays(saved, now: now, toLocal: _utc), 8);
    expect(calendarAgeInDays(saved, now: now, toLocal: _kyiv), 7);
  });

  test('${name}_daylightSavingTime', () {
    // Spring: 28 March 23:30 to 5 April 00:30 local is 7 days of hours
    // (one hour is skipped), but 8 calendar days.
    expect(
      calendarAgeInDays(
        DateTime.utc(2026, 3, 28, 21, 30),
        now: DateTime.utc(2026, 4, 4, 21, 30),
        toLocal: _kyiv,
      ),
      8,
    );
    // Autumn: 25 October 00:30 to 1 November 23:30 local.
    expect(
      calendarAgeInDays(
        DateTime.utc(2026, 10, 24, 21, 30),
        now: DateTime.utc(2026, 11, 1, 21, 30),
        toLocal: _kyiv,
      ),
      7,
    );
  });
}
