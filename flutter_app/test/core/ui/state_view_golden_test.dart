import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

Widget _app(
  Widget Function(BuildContext) build, {
  ThemeData? theme,
  List<LocalizationsDelegate<dynamic>>? delegates,
}) => MaterialApp(
  debugShowCheckedModeBanner: false,
  theme: theme ?? AppTheme.light(),
  supportedLocales: AppLocalizations.supportedLocales,
  localizationsDelegates: delegates ?? AppLocalizations.localizationsDelegates,
  home: Scaffold(body: Builder(builder: build)),
);

Future<void> _size(WidgetTester tester, {double textScale = 1}) async {
  tester.view.physicalSize = const Size(390 * 2, 844 * 2);
  tester.view.devicePixelRatio = 2;
  tester.platformDispatcher.textScaleFactorTestValue = textScale;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
}

void main() {
  final cases = <String, Widget Function(BuildContext)>{
    'offline': (c) => StateView.offline(c, onRetry: () {}),
    'error': (c) => StateView.error(c, onRetry: () {}),
    'offlineWithContinue': (c) => StateView.offline(
      c,
      onRetry: () {},
      secondaryLabel: 'Continue',
      onSecondary: () {},
    ),
  };
  for (final MapEntry(:key, :value) in cases.entries) {
    for (final dark in [false, true]) {
      testWidgets(
        'connectivity_failedLoadsShowOfflineOrErrorState_$key${dark ? 'Dark' : 'Light'}Golden',
        (tester) async {
          await _size(tester);
          await tester.pumpWidget(
            _app(value, theme: dark ? AppTheme.dark() : AppTheme.light()),
          );
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile(
              'goldens/state_${key}_${dark ? 'dark' : 'light'}.png',
            ),
          );
        },
      );
    }
  }

  testWidgets(
    'connectivity_failedLoadsShowOfflineOrErrorState_offlineLargestFontGolden',
    (tester) async {
      await _size(tester, textScale: 2);
      await tester.pumpWidget(
        _app(
          (c) => StateView.offline(
            c,
            onRetry: () {},
            secondaryLabel: 'Continue',
            onSecondary: () {},
          ),
        ),
      );
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/state_offline_largestFont.png'),
      );
    },
  );
}
