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
  testWidgets('connectivity_failedLoadsShowOfflineOrErrorState_offlineRetry', (
    tester,
  ) async {
    var retries = 0;
    await tester.pumpWidget(
      _app((c) => StateView.offline(c, onRetry: () => retries++)),
    );
    expect(find.text('No internet connection'), findsOneWidget);
    expect(
      find.text('Internet connection is required to load this.'),
      findsOneWidget,
    );
    await tester.tap(find.text('Retry'));
    expect(retries, 1);
  });

  testWidgets(
    'connectivity_failedLoadsShowOfflineOrErrorState_retryWhileStillOfflineKeepsOfflineState',
    (tester) async {
      // The screen owns the state; a retry that fails again while offline
      // shows the offline state again, with the button still available.
      final offline = ValueNotifier(true);
      var retries = 0;
      await tester.pumpWidget(
        _app(
          (c) => ValueListenableBuilder(
            valueListenable: offline,
            builder: (context, isOffline, _) => isOffline
                ? StateView.offline(context, onRetry: () => retries++)
                : const Text('content'),
          ),
        ),
      );
      await tester.tap(find.text('Retry'));
      await tester.tap(find.text('Retry'));
      await tester.pump();
      expect(retries, 2);
      expect(find.text('No internet connection'), findsOneWidget);
      offline.value = false; // retry succeeded
      await tester.pump();
      expect(find.text('content'), findsOneWidget);
    },
  );

  testWidgets('connectivity_failedLoadsShowOfflineOrErrorState_errorRetry', (
    tester,
  ) async {
    var retries = 0;
    await tester.pumpWidget(
      _app((c) => StateView.error(c, onRetry: () => retries++)),
    );
    expect(find.text('Something went wrong'), findsOneWidget);
    expect(find.text('Please try again.'), findsOneWidget);
    await tester.tap(find.text('Retry'));
    expect(retries, 1);
  });

  testWidgets(
    'connectivity_failedLoadsShowOfflineOrErrorState_secondaryActionAndTouchTarget',
    (tester) async {
      var cont = 0;
      await tester.pumpWidget(
        _app(
          (c) => StateView.offline(
            c,
            onRetry: () {},
            secondaryLabel: 'Continue',
            onSecondary: () => cont++,
          ),
        ),
      );
      await tester.tap(find.text('Continue'));
      expect(cont, 1);
      for (final label in ['Retry', 'Continue']) {
        final size = tester.getSize(
          find.ancestor(
            of: find.text(label),
            matching: find.byType(FilledButton),
          ),
        );
        expect(size.height, greaterThanOrEqualTo(48));
      }
    },
  );

  testWidgets(
    'connectivity_failedLoadsShowOfflineOrErrorState_largestFontScrollsAndKeepsButtonsReachable',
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
      expect(tester.takeException(), isNull);
      await tester.scrollUntilVisible(
        find.text('Continue'),
        100,
        scrollable: find.byType(Scrollable),
      );
      expect(find.text('Continue'), findsOneWidget);
    },
  );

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
