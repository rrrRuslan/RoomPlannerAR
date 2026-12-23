import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';

/// Date groups of the gallery, newest first.
enum GalleryGroup { previous7Days, previous30Days, older }

typedef GallerySection = ({GalleryGroup group, List<GalleryItem> items});

/// Age in calendar days of the device time zone: 0 for today, negative for a
/// date in the future.
int calendarAgeInDays(
  DateTime savedAt, {
  required DateTime now,
  required DateTime Function(DateTime) toLocal,
}) {
  // Dates are compared as UTC midnights, where every day has 24 hours, so a
  // 23 or 25 hour day of the device zone does not shift the result.
  DateTime date(DateTime moment) {
    final local = toLocal(moment);
    return DateTime.utc(local.year, local.month, local.day);
  }

  return date(now).difference(date(savedAt)).inDays;
}

/// `gallery`, "Grouping by date": items newest first by the full saving
/// moment, in the groups 0-7, 8-30 and over 30 days; no empty groups.
/// Items saved at the same moment are ordered by id, only to keep the result
/// stable (the spec does not order them).
List<GallerySection> groupByDate(
  Iterable<GalleryItem> items, {
  required DateTime now,
  required DateTime Function(DateTime) toLocal,
}) {
  final sorted = items.toList()
    ..sort((a, b) {
      final byDate = b.savedAt.compareTo(a.savedAt);
      return byDate != 0 ? byDate : a.id.compareTo(b.id);
    });
  GalleryGroup groupOf(GalleryItem item) {
    final age = calendarAgeInDays(item.savedAt, now: now, toLocal: toLocal);
    if (age <= 7) return GalleryGroup.previous7Days;
    return age <= 30 ? GalleryGroup.previous30Days : GalleryGroup.older;
  }

  return [
    for (final group in GalleryGroup.values)
      if (sorted.where((item) => groupOf(item) == group).toList()
          case final members when members.isNotEmpty)
        (group: group, items: members),
  ];
}
