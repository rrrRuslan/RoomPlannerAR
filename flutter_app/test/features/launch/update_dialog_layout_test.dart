import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/launch/presentation/update_views.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/launch_app.dart';

void main() {
  for (final height in [20.0, 60.0, 64.0]) {
    testWidgets(
      'appLaunch_launchScreensSupportLargeText_softUpdateDialogOnAVeryLowWindow_${height.toInt()}',
      (tester) async {
        // Below 2 x 32 dp of margins the available height would be negative.
        tester.view.devicePixelRatio = 1;
        tester.view.physicalSize = Size(640, height);
        addTearDown(tester.view.reset);
        await tester.pumpWidget(
          ProviderScope(
            overrides: hermeticLaunchOverrides(),
            child: MaterialApp(
              theme: AppTheme.light(),
              supportedLocales: AppLocalizations.supportedLocales,
              localizationsDelegates: AppLocalizations.localizationsDelegates,
              home: Scaffold(body: SoftUpdateDialog(onLater: () {})),
            ),
          ),
        );
        await tester.pump(const Duration(milliseconds: 300));
        // No assertion error from a negative constraint, nothing thrown.
        expect(tester.takeException(), isNull);
        expect(find.byType(SoftUpdateDialog), findsOneWidget);
      },
    );
  }
}
