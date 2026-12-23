import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_fab.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

void main() {
  Widget app({bool scans = true, bool launching = false}) => MaterialApp(
    theme: AppTheme.light(),
    supportedLocales: AppLocalizations.supportedLocales,
    localizationsDelegates: AppLocalizations.localizationsDelegates,
    home: Scaffold(
      body: Center(
        child: GalleryFab(
          scans: scans,
          launching: launching,
          onAddDesign: () {},
          onAddScan: () {},
        ),
      ),
    ),
  );

  Future<void> open(WidgetTester tester) async {
    await tester.pumpWidget(app());
    await tester.tap(find.byIcon(Icons.add));
    await tester.pumpAndSettle();
    expect(find.text('Add new scan'), findsOneWidget);
  }

  testWidgets('gallery_createActions_menuStaysWhileNothingChanges', (
    tester,
  ) async {
    await open(tester);
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    expect(find.text('Add new scan'), findsOneWidget);
  });

  testWidgets('gallery_createActions_menuClosesWhenScanSupportGoes', (
    tester,
  ) async {
    await open(tester);
    await tester.pumpWidget(app(scans: false));
    await tester.pumpAndSettle();
    expect(find.text('Add new scan'), findsNothing);
    expect(tester.takeException(), isNull);
  });

  testWidgets('gallery_createActions_menuClosesWhenSomethingIsStarting', (
    tester,
  ) async {
    await open(tester);
    await tester.pumpWidget(app(launching: true));
    await tester.pump();
    await tester.pump();
    expect(find.text('Add new scan'), findsNothing);
    expect(tester.takeException(), isNull);
  });
}
