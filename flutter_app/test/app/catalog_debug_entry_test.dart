import 'dart:io';

import 'package:flutter/foundation.dart';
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

  // A release build cannot run a test: what keeps the screen out of it is
  // that the constant guards both the provider and the router.
  test('modelCatalog_catalogEntryAndExit_debugEntryIsGuardedByTheBuild', () {
    final router = File('lib/app/router.dart').readAsStringSync();
    expect(router, contains('bool debugEntries(Ref ref) => kDebugMode;'));
    expect(
      router,
      contains('final debug = kDebugMode && ref.watch(debugEntriesProvider);'),
    );
    expect(kReleaseMode, isFalse);
  });
}
