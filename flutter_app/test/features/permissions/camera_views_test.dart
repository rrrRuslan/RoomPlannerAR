import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/permissions/presentation/camera_dialogs.dart';
import 'package:room_planner_ar/features/permissions/presentation/camera_explanation_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

Future<void> _pump(WidgetTester tester, Widget child) => tester.pumpWidget(
  MaterialApp(
    // The theme carries the platform of the test variant.
    theme: AppTheme.light(),
    supportedLocales: AppLocalizations.supportedLocales,
    localizationsDelegates: AppLocalizations.localizationsDelegates,
    home: child,
  ),
);

void main() {
  final platforms = TargetPlatformVariant({
    TargetPlatform.android,
    TargetPlatform.iOS,
  });

  testWidgets(
    'permissions_explanationPrecedesTheFirstSystemRequest_continueButton',
    (tester) async {
      var continued = 0;
      await _pump(
        tester,
        CameraExplanationView(scans: true, onContinue: () => continued++),
      );
      await tester.tap(find.text('Continue'));
      expect(continued, 1);
    },
    variant: platforms,
  );

  testWidgets(
    'permissions_deniedPermissionOffersAWayToSettings_dialogButtons',
    (tester) async {
      for (final (dialog, button, dismisses, opens) in [
        (CameraDialog.settings, 'Cancel', 1, 0),
        (CameraDialog.settings, 'Open Settings', 0, 1),
        (CameraDialog.settingsNotOpened, 'OK', 1, 0),
        (CameraDialog.restricted, 'OK', 1, 0),
      ]) {
        var dismissed = 0;
        var opened = 0;
        await _pump(
          tester,
          CameraDialogView(
            dialog: dialog,
            onDismiss: () => dismissed++,
            onOpenSettings: () => opened++,
          ),
        );
        await tester.tap(find.text(button));
        expect((dismissed, opened), (dismisses, opens), reason: button);
      }
    },
    variant: platforms,
  );
}
