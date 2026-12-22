import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/monotonic_time.dart';

void main() {
  test(
    'appLaunch_launchLoadingState_monotonicClockAdvancesAndNeverGoesBack',
    () async {
      final first = monotonicTimeIncludingSleep();
      await Future<void>.delayed(const Duration(milliseconds: 30));
      final second = monotonicTimeIncludingSleep();
      expect(
        second - first,
        greaterThanOrEqualTo(const Duration(milliseconds: 20)),
      );
      expect(second - first, lessThan(const Duration(seconds: 5)));
      // Since an arbitrary point, not since the process start.
      expect(first, greaterThan(Duration.zero));
    },
  );
}
