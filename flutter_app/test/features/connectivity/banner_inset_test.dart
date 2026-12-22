import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';

import '../../support/banner_app.dart';
import '../../support/fake_connectivity.dart';

void main() {
  testWidgets(
    'connectivity_connectionLostBanner_insetFollowsTheCurrentRouteNotPublishOrder',
    (tester) async {
      final generation = ValueNotifier(0);
      addTearDown(generation.dispose);
      await tester.pumpWidget(
        BannerHarness(
          source: FakeConnectivitySource(),
          home: ValueListenableBuilder<int>(
            valueListenable: generation,
            // A new key recreates the lower screen's scope under the top route.
            builder: (context, g, _) => BannerInsetScope(
              key: ValueKey(g),
              extent: 56,
              child: Scaffold(
                body: Center(
                  child: ElevatedButton(
                    key: const Key('open'),
                    onPressed: () => Navigator.of(context).push(
                      MaterialPageRoute<void>(
                        builder: (_) => const BannerInsetScope(
                          extent: 100,
                          child: Scaffold(body: Text('top')),
                        ),
                      ),
                    ),
                    child: const Text('Open'),
                  ),
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pump();
      final container = ProviderScope.containerOf(
        tester.element(find.byType(Scaffold).first),
      );
      expect(container.read(currentBannerInsetProvider).extent, 56);

      await tester.tap(find.byKey(const Key('open')));
      await tester.pumpAndSettle();
      expect(container.read(currentBannerInsetProvider).extent, 100);

      // The covered screen is rebuilt with a fresh scope: it must not take
      // the inset over from the top route.
      generation.value++;
      await tester.pumpAndSettle();
      expect(container.read(currentBannerInsetProvider).extent, 100);

      // Back on the lower screen its own inset applies again.
      Navigator.of(tester.element(find.text('top'))).pop();
      await tester.pumpAndSettle();
      expect(container.read(currentBannerInsetProvider).extent, 56);
    },
  );
}
