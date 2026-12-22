import 'package:room_planner_ar/features/launch/domain/update_decision.dart';

/// The only host of an App Store link (dots escaped for the pattern).
const _hostPattern = r'apps\.apple\.com';

/// Links "Update" may open, in order (`design.md`, section 3, "Посилання на
/// магазин"; spec "Update action opens the store page"):
/// 1. the link from the configuration, only if it matches an allowed form
///    exactly (whole string, no normalisation, no extra parameters);
/// 2. the standard page of this app.
///
/// iOS: `https|itms-apps://apps.apple.com/<segments>/id<appStoreId>`. Flutter
/// Android has no store listing: no links at all, whatever the configuration
/// says. Without a known [appStoreId] (not issued yet) the result is empty,
/// and the caller shows "The store could not be opened".
List<Uri> storeLinksFor({
  required ClientKind client,
  required String? configured,
  required String appStoreId,
}) {
  final noListing = client == ClientKind.flutterAndroid || appStoreId.isEmpty;
  if (noListing) {
    return const [];
  }
  final id = RegExp.escape(appStoreId);
  // Segments are unreserved URL characters only: no `%` (no encoded
  // separators), and a segment made of dots alone (`.`, `..`) is refused.
  final allowed = RegExp(
    '^(https|itms-apps)://$_hostPattern/((?:[A-Za-z0-9._~-]+/)*)id$id\$',
  );
  bool allows(String link) {
    final match = allowed.firstMatch(link);
    if (match == null) return false;
    final segments = (match.group(2) ?? '').split('/');
    return !segments.any((s) => s.isNotEmpty && RegExp(r'^\.+$').hasMatch(s));
  }

  return [
    if (configured != null && allows(configured)) Uri.parse(configured),
    Uri.parse('https://apps.apple.com/app/id$appStoreId'),
  ];
}
