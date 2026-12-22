import 'package:flutter/painting.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';

double _contrast(Color a, Color b) {
  final la = a.computeLuminance();
  final lb = b.computeLuminance();
  final (hi, lo) = la > lb ? (la, lb) : (lb, la);
  return (hi + 0.05) / (lo + 0.05);
}

void main() {
  test('appLaunch_softUpdateCanBePostponed_laterTextContrastIsAtLeast4_5InBothThemes', () {
    for (final (name, colors) in [
      ('light', AppExtraColors.light),
      ('dark', AppExtraColors.dark),
    ]) {
      expect(
        _contrast(colors.textAction, colors.surfaceElevated),
        greaterThanOrEqualTo(4.5),
        reason: name,
      );
    }
    // The reason for the token: the accent is too pale on white.
    expect(
      _contrast(
        AppExtraColors.light.textAccent,
        AppExtraColors.light.surfaceElevated,
      ),
      lessThan(4.5),
    );
  });
}
