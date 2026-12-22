import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/banner_app.dart';
import '../../support/fake_connectivity.dart';

// iOS "Accessibility XXXL" gives a scale of about 3.1 (Android stops at 2.0).
const _scale = 3.1;

void _setUp(WidgetTester tester, double width) {
  tester.view.physicalSize = Size(width * 2, 844 * 2);
  tester.view.devicePixelRatio = 2;
  tester.platformDispatcher.textScaleFactorTestValue = _scale;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
}

void main() {
  for (final width in [320.0, 390.0]) {
    for (final lost in [true, false]) {
      final name = lost ? 'lost' : 'restored';
      testWidgets(
        'connectivity_connectionBannersAreAccessible_${name}Banner31ScaleNoClipNoOverflow_${width.toInt()}dp',
        (tester) async {
          _setUp(tester, width);
          final source = FakeConnectivitySource();
          await tester.pumpWidget(BannerHarness(source: source));
          await tester.pump();
          source.set(online: false);
          await tester.pump(const Duration(seconds: 2));
          if (!lost) {
            await tester.pump(const Duration(milliseconds: 300));
            source.set(online: true);
            await tester.pump();
          }
          await tester.pump(const Duration(milliseconds: 50));
          await tester.pump(const Duration(milliseconds: 500));
          expect(tester.takeException(), isNull); // no RenderFlex overflow

          final text = find.text(
            lost ? 'Internet connection lost' : 'Internet connection restored',
          );
          expect(text, findsOneWidget);
          final banner = tester.getRect(find.byType(ConnectivityBannerView));
          final textRect = tester.getRect(text);
          // Whole banner on screen, text inside it, no ellipsis or line limit.
          expect(banner.left, greaterThanOrEqualTo(0));
          expect(banner.right, lessThanOrEqualTo(width));
          expect(banner.bottom, lessThan(844));
          expect(textRect.top, greaterThanOrEqualTo(banner.top));
          expect(textRect.bottom, lessThanOrEqualTo(banner.bottom));
          final widget = tester.widget<Text>(text);
          expect(widget.maxLines, isNull);
          expect(widget.overflow, isNull);
        },
      );
    }

    testWidgets(
      'connectivity_failedLoadsShowOfflineOrErrorState_offline31ScaleNoOverflowButtonsReachable_${width.toInt()}dp',
      (tester) async {
        _setUp(tester, width);
        await tester.pumpWidget(
          MaterialApp(
            theme: AppTheme.light(),
            supportedLocales: AppLocalizations.supportedLocales,
            localizationsDelegates: AppLocalizations.localizationsDelegates,
            home: Scaffold(
              body: Builder(
                builder: (c) => StateView.offline(
                  c,
                  onRetry: () {},
                  secondaryLabel: 'Continue',
                  onSecondary: () {},
                ),
              ),
            ),
          ),
        );
        expect(tester.takeException(), isNull);
        await tester.scrollUntilVisible(
          find.text('Continue'),
          100,
          scrollable: find.byType(Scrollable),
        );
        expect(tester.takeException(), isNull);
        for (final label in ['Retry', 'Continue']) {
          final rect = tester.getRect(find.text(label));
          expect(rect.left, greaterThanOrEqualTo(0));
          expect(rect.right, lessThanOrEqualTo(width));
        }
      },
    );
  }
}
