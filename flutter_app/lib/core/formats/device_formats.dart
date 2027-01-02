import 'package:intl/intl.dart';
import 'package:room_planner_ar/core/formats/cldr_en_data.dart';

/// Numbers, dates and times as `localization` requires: CLDR data of
/// `en-<region>` of the device (else `en-001`), month and day names in
/// English, 12/24h from the system setting, the device time zone. The same
/// on iOS and Android: nothing here asks the platform to format.
class DeviceFormats {
  DeviceFormats({
    String? region,
    this.use24HourFormat = false,
    this.timeZone = '',
    this.imperialSetting,
    DateTime Function(DateTime)? toLocal,
  }) : region = region?.toUpperCase(),
       localeName = cldrEnRegions.containsKey(region?.toUpperCase())
           ? 'en_${region!.toUpperCase()}'
           : 'en_001',
       toLocal = toLocal ?? _deviceLocal;

  /// The CLDR locale in use, e.g. `en_DE`.
  final String localeName;
  final bool use24HourFormat;

  final String? region;

  /// The measurement system of the system settings, where there is one.
  final bool? imperialSetting;

  /// Feet and inches instead of meters (`localization`, "Measurement system
  /// follows the device region").
  bool get imperial =>
      imperialSetting ?? const {'US', 'LR', 'MM'}.contains(region);

  /// Only tells one device time zone from another, so that screens rebuild
  /// after a change; the conversion itself is done by [toLocal].
  final String timeZone;

  /// Converts a saved UTC moment to the device time zone.
  final DateTime Function(DateTime) toLocal;

  static DateTime _deviceLocal(DateTime time) => time.toLocal();

  late final _data = cldrEnProfiles[cldrEnRegions[localeName.substring(3)]!];

  /// Of the region: a point or a comma.
  String get decimalSeparator => _data.$6;

  String formatNumber(
    num value, {
    int minFractionDigits = 0,
    int maxFractionDigits = 3,
  }) {
    final (_, _, _, _, _, decimal, group, pattern, _) = _data;
    final format = NumberFormat(pattern, 'en_US')
      ..minimumFractionDigits = minFractionDigits
      ..maximumFractionDigits = maxFractionDigits;
    // The grouping pattern comes from CLDR, the separators are swapped in.
    return format
        .format(value)
        .replaceAllMapped(RegExp('[,.]'), (m) => m[0] == ',' ? group : decimal);
  }

  /// `Saturday, December 12, 2026` in the device time zone.
  String formatDate(DateTime time) => _format(_data.$1, toLocal(time));

  /// `3:05 PM` or `15:05` in the device time zone.
  String formatTime(DateTime time) {
    final (_, h24, h12, am, pm, _, _, _, _) = _data;
    final local = toLocal(time);
    final pattern = use24HourFormat
        ? h24
        : h12.replaceFirst('a', "'${local.hour < 12 ? am : pm}'");
    return _format(pattern, local);
  }

  /// `Saturday, December 12, 2026 at 3:05 PM`.
  String formatDateTime(DateTime time) {
    // A CLDR pattern such as `{1} 'at' {0}`: unquoted before the values go in.
    final (_, _, _, _, _, _, _, _, join) = _data;
    return join
        .replaceAll("'", '')
        .replaceFirst('{1}', formatDate(time))
        .replaceFirst('{0}', formatTime(time));
  }

  // English names are built into `intl`; the pattern is the regional one.
  String _format(String pattern, DateTime local) =>
      DateFormat(pattern, 'en_US').format(local);

  @override
  bool operator ==(Object other) =>
      other is DeviceFormats &&
      other.localeName == localeName &&
      other.use24HourFormat == use24HourFormat &&
      other.imperial == imperial &&
      other.timeZone == timeZone;

  @override
  int get hashCode =>
      Object.hash(localeName, use24HourFormat, imperial, timeZone);
}
