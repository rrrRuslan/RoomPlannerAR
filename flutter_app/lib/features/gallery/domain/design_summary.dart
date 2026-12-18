import 'package:freezed_annotation/freezed_annotation.dart';

part 'design_summary.freezed.dart';

@freezed
abstract class DesignSummary with _$DesignSummary {
  const factory DesignSummary({
    required String id,
    required String name,
    required DateTime updatedAt,
  }) = _DesignSummary;
}
