import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';

void main() {
  testWidgets(
    'connectivity_connectionLostBanner_rebuiltCoveredScreenKeepsInsetOfTopScreen',
    (tester) async {
      Widget screens({required double covered, required bool top}) =>
          ProviderScope(
            child: Directionality(
              textDirection: TextDirection.ltr,
              child: Stack(
                children: [
                  BannerInsetScope(
                    extent: covered,
                    child: const SizedBox(key: Key('covered')),
                  ),
                  if (top)
                    const BannerInsetScope(
                      extent: 64,
                      darkBanner: true,
                      child: SizedBox(),
                    ),
                ],
              ),
            ),
          );
      BannerInsetData current() => ProviderScope.containerOf(
        tester.element(find.byKey(const Key('covered'))),
      ).read(currentBannerInsetProvider);

      await tester.pumpWidget(screens(covered: 56, top: false));
      await tester.pumpWidget(screens(covered: 56, top: true));
      await tester.pump();
      expect(current(), const BannerInsetData(extent: 64, darkBanner: true));

      // The covered screen rebuilds, even with a new height of its own bar.
      await tester.pumpWidget(screens(covered: 80, top: true));
      await tester.pump();
      expect(current(), const BannerInsetData(extent: 64, darkBanner: true));

      await tester.pumpWidget(screens(covered: 80, top: false));
      await tester.pump();
      expect(current(), const BannerInsetData(extent: 80));
    },
  );
}
