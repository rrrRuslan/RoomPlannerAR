import 'package:room_planner_ar/features/catalog/domain/catalog_builder.dart';
import 'package:room_planner_ar/features/guide/domain/guide.dart';

/// Sorts after every number a document can hold.
const _noPosition = 0x7FFFFFFFFFFFFFFF;

/// The topics of the validated guide document for [platform] (`ios` or
/// `android`), in menu order. A topic without a title, a known section or a
/// video URL of the contract is left out, as is a topic of other platforms.
/// A topic without `position` goes after the others of its section.
List<GuideTopic> buildGuide(
  Map<String, dynamic> json, {
  required String platform,
  Uri? apiOrigin,
}) {
  final found = <(int, int, GuideTopic)>[];
  final seen = <String>{};
  final topics = (json['topics'] as List).cast<Map<String, dynamic>>();
  for (final (index, topic) in topics.indexed) {
    final title = topic['title'];
    final section = GuideSection.values.asNameMap()[topic['section']];
    final video = assetUrl(topic['videoUrl'], apiOrigin);
    final platforms = topic['platforms'] as List?;
    if (title is! String ||
        title.trim().isEmpty ||
        section == null ||
        video == null ||
        platforms != null && !platforms.contains(platform)) {
      continue;
    }
    final id = (topic['id'] as String).toLowerCase();
    if (!seen.add(id)) continue;
    found.add((
      // JSON numbers with no fraction are integers of the contract.
      (topic['position'] as num?)?.toInt() ?? _noPosition,
      index,
      GuideTopic(
        id: id,
        section: section,
        title: title,
        videoUrl: video,
        iconUrl: assetUrl(topic['iconUrl'], apiOrigin),
      ),
    ));
  }
  found.sort((a, b) {
    final bySection = a.$3.section.index - b.$3.section.index;
    if (bySection != 0) return bySection;
    return a.$1 != b.$1 ? a.$1.compareTo(b.$1) : a.$2.compareTo(b.$2);
  });
  return [for (final entry in found) entry.$3];
}
