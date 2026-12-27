import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:room_planner_ar/app/router.dart';

List<String> routes({required bool debug}) {
  final container = ProviderContainer(
    overrides: [debugEntriesProvider.overrideWithValue(debug)],
  );
  addTearDown(container.dispose);
  return [
    for (final route in container.read(appRouterProvider).configuration.routes)
      if (route is GoRoute) route.path,
  ];
}

void main() {
  testWidgets('modelCatalog_catalogEntryAndExit_noDebugEntryInRelease', (
    tester,
  ) async {
    expect(routes(debug: true), contains(AppRoutes.debugCatalog));
    expect(routes(debug: false), isNot(contains(AppRoutes.debugCatalog)));
  });
}
