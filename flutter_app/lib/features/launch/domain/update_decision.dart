import 'package:room_planner_ar/features/launch/domain/later_record.dart';
import 'package:room_planner_ar/features/launch/domain/app_version.dart';

/// The three clients of the contract; Flutter is the last two.
enum ClientKind {
  flutterIos('flutterIos'),
  flutterAndroid('flutterAndroid');

  const ClientKind(this.configKey);

  /// Key in `ClientConfig.clients`.
  final String configKey;
}

enum UpdateDecision {
  /// No dialogs: no config, no own entry, invalid versions, up to date.
  none,

  /// Installed version below the minimum: blocking screen (any source).
  forced,

  /// Below the recommended version: dialog with "Later".
  soft,
}

/// The "Later" window: 7 days = 168 hours (A9).
const softUpdatePostponement = Duration(hours: 168);

/// Whether "Later" still silences [recommended]: same recommended version and
/// from 0 to 168 hours (exclusive) since the tap. A clock set back (negative
/// difference) or no record means "not postponed" (A9).
bool isPostponed(LaterRecord? later, AppVersion recommended, DateTime now) {
  if (later == null || later.version != recommended) return false;
  final passed = now.toUtc().difference(later.postponedAt);
  return !passed.isNegative && passed < softUpdatePostponement;
}

/// Version check (`design.md`, section 3, "Рішення"):
/// 1. no part, no own entry, invalid installed version: [UpdateDecision.none];
/// 2. valid `minVersion` above the installed one: forced, fresh or cached;
/// 3. valid `recommendedVersion` above the installed one, [configFresh],
///    [allowSoft] (a launch, not a session) and not postponed: soft;
/// 4. otherwise none. Each value is judged on its own: an invalid minimum does
///    not hide a valid recommendation and the other way round.
UpdateDecision decideUpdate({
  required Map<String, dynamic>? clientConfig,
  required ClientKind client,
  required String? installedVersion,
  required bool configFresh,
  required bool allowSoft,
  required LaterRecord? later,
  required DateTime now,
}) {
  final installed = AppVersion.tryParse(installedVersion);
  final clients = clientConfig?['clients'];
  final entry = clients is Map<String, dynamic>
      ? clients[client.configKey]
      : null;
  if (installed == null || entry is! Map<String, dynamic>) {
    return UpdateDecision.none;
  }
  final minimum = _version(entry['minVersion']);
  if (minimum != null && installed < minimum) return UpdateDecision.forced;
  final recommended = _version(entry['recommendedVersion']);
  if (recommended != null &&
      installed < recommended &&
      configFresh &&
      allowSoft &&
      !isPostponed(later, recommended, now)) {
    return UpdateDecision.soft;
  }
  return UpdateDecision.none;
}

AppVersion? _version(Object? value) =>
    value is String ? AppVersion.tryParse(value) : null;

/// The recommended version of the client's entry, normalised (what "Later"
/// stores); `null` when absent or invalid.
AppVersion? recommendedVersionOf(
  Map<String, dynamic>? clientConfig,
  ClientKind client,
) {
  final clients = clientConfig?['clients'];
  final entry = clients is Map<String, dynamic>
      ? clients[client.configKey]
      : null;
  return entry is Map<String, dynamic>
      ? _version(entry['recommendedVersion'])
      : null;
}

/// The configured store link of the client's entry (untrusted text).
String? storeUrlOf(Map<String, dynamic>? clientConfig, ClientKind client) {
  final clients = clientConfig?['clients'];
  final entry = clients is Map<String, dynamic>
      ? clients[client.configKey]
      : null;
  final url = entry is Map<String, dynamic> ? entry['storeUrl'] : null;
  return url is String ? url : null;
}
