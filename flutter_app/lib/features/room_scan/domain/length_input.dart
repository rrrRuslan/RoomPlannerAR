import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';

part 'length_input.freezed.dart';

const metersPerInch = 0.0254;
const inchesPerFoot = 12;

/// A length as the user types it: meters in [main], or feet in [main] and
/// inches in [inches]. A point and a comma both separate the decimals, in every
/// region: a keyboard may offer only one of them, and thousands have no place
/// here. The same as the native Android app.
@freezed
abstract class LengthInput with _$LengthInput {
  const factory LengthInput({
    required bool imperial,
    required String main,
    @Default('') String inches,
  }) = _LengthInput;

  const LengthInput._();

  /// With the decimal separator of the region (`localization`,
  /// "Locale-aware number formatting").
  factory LengthInput.of(
    double meters, {
    required bool imperial,
    required DeviceFormats formats,
  }) {
    if (!imperial) {
      return LengthInput(
        imperial: false,
        main: formats.formatNumber(
          meters,
          minFractionDigits: 2,
          maxFractionDigits: 2,
        ),
      );
    }
    final total = (meters / metersPerInch).round();
    return LengthInput(
      imperial: true,
      main: '${total ~/ inchesPerFoot}',
      inches: '${total % inchesPerFoot}',
    );
  }

  /// Null when a field is empty or there are more than 11 inches.
  double? get meters {
    if (!imperial) {
      return double.tryParse(main.replaceAll(RegExp(r'[,\u066B]'), '.'));
    }
    final feet = int.tryParse(main), rest = int.tryParse(inches);
    if (feet == null || rest == null || rest >= inchesPerFoot) return null;
    return (feet * inchesPerFoot + rest) * metersPerInch;
  }
}
