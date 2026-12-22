import 'package:room_planner_ar/features/launch/domain/app_version.dart';

/// "Later" record: the recommended version and the time of the tap (UTC).
final class LaterRecord {
  const LaterRecord({required this.version, required this.postponedAt});

  /// Normalised `major.minor.patch`.
  final AppVersion version;
  final DateTime postponedAt;
}
