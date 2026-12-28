import 'package:room_planner_ar/features/guide/domain/guide.dart';

/// The topics of one section, as the menu had them when the player opened,
/// and the chosen one.
typedef GuidePlayerArgs = ({List<GuideTopic> topics, int index});
