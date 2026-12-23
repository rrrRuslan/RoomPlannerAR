import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

GalleryItem _item(String name, DateTime savedAt) => GalleryItem(
  id: name,
  kind: GalleryItemKind.design,
  name: name,
  savedAt: savedAt,
);

Future<void> _pump(WidgetTester tester, GalleryState state) async {
  tester.view.physicalSize = const Size(390 * 2, 844 * 2);
  tester.view.devicePixelRatio = 2;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(
    MaterialApp(
      theme: AppTheme.light(),
      supportedLocales: AppLocalizations.supportedLocales,
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      home: GalleryView(
        state: state,
        now: DateTime.utc(2026, 12, 14, 12),
        formats: DeviceFormats(region: 'US', toLocal: (time) => time),
      ),
    ),
  );
  await tester.pump();
}

void main() {
  testWidgets('gallery_groupingByDate_threeGroupsWithHeaders', (tester) async {
    await _pump(
      tester,
      GalleryState.content([
        _item('March', DateTime.utc(2026, 3)),
        _item('December', DateTime.utc(2026, 12, 10)),
        _item('November', DateTime.utc(2026, 11, 20)),
      ]),
    );
    double top(String text) => tester.getTopLeft(find.text(text)).dy;
    final order = [
      'Previous 7 Days',
      'December',
      'Previous 30 Days',
      'November',
    ];
    for (var i = 1; i < order.length; i++) {
      expect(top(order[i]), greaterThan(top(order[i - 1])));
    }
    await tester.scrollUntilVisible(find.text('March'), 100);
    expect(find.text('Older'), findsOneWidget);
  });
}
