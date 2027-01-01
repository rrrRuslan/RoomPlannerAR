import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

const _metersPerInch = 0.0254;

/// A length as `localization` shows it ("Measurement display formats"):
/// `3.46 m`, or `11 ft 4 in` rounded to the whole inch.
String lengthLabel(
  AppLocalizations l10n,
  DeviceFormats formats,
  double meters, {
  bool? imperial,
}) {
  if (!(imperial ?? formats.imperial)) {
    return l10n.lengthMeters(
      formats.formatNumber(meters, minFractionDigits: 2, maxFractionDigits: 2),
    );
  }
  // Rounded as a whole, so 12 inches become a foot.
  final inches = (meters / _metersPerInch).round();
  if (inches < 12) return l10n.lengthInches(formats.formatNumber(inches));
  return l10n.lengthFeetInches(
    formats.formatNumber(inches ~/ 12),
    formats.formatNumber(inches % 12),
  );
}
