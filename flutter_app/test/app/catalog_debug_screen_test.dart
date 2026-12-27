import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_debug_screen.dart';

import '../support/catalog_fixtures.dart';
import '../support/catalog_screens.dart';

void main() {
  testWidgets('modelCatalog_catalogEntryAndExit_debugEntryShowsTheModel', (
    tester,
  ) async {
    final screens = CatalogScreens(
      home: const CatalogDebugScreen(),
      downloads: ModelDownloadsState(onDevice: {id(201)}),
    );
    await screens.pump(tester);

    await tester.tap(find.text('Add model'));
    await settleScreens(tester);
    await screens.open(tester, 'Sofas');
    await tester.tap(find.text('Model 201'));
    await settleScreens(tester);

    expect(find.text('Selected: Model 201, version 1, USDZ'), findsOneWidget);
  });
}
