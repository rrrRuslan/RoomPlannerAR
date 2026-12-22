import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/launch/presentation/update_views.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import '../../support/launch_app.dart';

Future<void> _show(
  WidgetTester tester,
  Widget view, {
  ThemeMode mode = ThemeMode.light,
  double textScale = 1,
  AppPlatform platform = AppPlatform.ios,
}) async {
  phoneSurface(tester, textScale: textScale);
  final app = LaunchApp(platform: platform);
  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        ...app.extraOverrides,
        // The same fakes as the launch tests; only the update action matters.
        ...hermeticLaunchOverrides(),
        appPlatformProvider.overrideWithValue(platform),
      ],
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: AppTheme.light(),
        darkTheme: AppTheme.dark(),
        themeMode: mode,
        supportedLocales: AppLocalizations.supportedLocales,
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        home: Scaffold(
          body: Stack(
            children: [
              ColoredBox(
                color: mode == ThemeMode.dark
                    ? const Color(0xFF020203)
                    : const Color(0xFFF2F2F7),
                child: const SizedBox.expand(),
              ),
              view,
            ],
          ),
        ),
      ),
    ),
  );
  for (var i = 0; i < 4; i++) {
    await tester.pump(const Duration(milliseconds: 100));
  }
}

void main() {
  for (final mode in [ThemeMode.light, ThemeMode.dark]) {
    testWidgets('appLaunch_forcedUpdateBlocksTheApp_golden_${mode.name}', (
      tester,
    ) async {
      await _show(tester, const ForcedUpdateView(), mode: mode);
      await expectLater(
        find.byType(Scaffold),
        matchesGoldenFile('goldens/forced_update_${mode.name}.png'),
      );
    });

    testWidgets('appLaunch_softUpdateCanBePostponed_golden_${mode.name}', (
      tester,
    ) async {
      await _show(tester, SoftUpdateDialog(onLater: () {}), mode: mode);
      await expectLater(
        find.byType(Scaffold),
        matchesGoldenFile('goldens/soft_update_${mode.name}.png'),
      );
    });
  }

  testWidgets(
    'appLaunch_launchScreensSupportLargeText_goldenForcedUpdateLargestFont',
    (tester) async {
      await _show(tester, const ForcedUpdateView(), textScale: 2);
      await expectLater(
        find.byType(Scaffold),
        matchesGoldenFile('goldens/forced_update_largestFont.png'),
      );
      // "Update" is reachable by scrolling, its text is not cut.
      await tester.scrollUntilVisible(
        find.text('Update'),
        200,
        scrollable: find.byType(Scrollable).first,
      );
      expect(find.text('Update'), findsOneWidget);
    },
  );

  testWidgets(
    'appLaunch_launchScreensSupportLargeText_goldenSoftUpdateLargestFont',
    (tester) async {
      await _show(tester, SoftUpdateDialog(onLater: () {}), textScale: 2);
      await expectLater(
        find.byType(Scaffold),
        matchesGoldenFile('goldens/soft_update_largestFont.png'),
      );
      // Actions stay on screen and are stacked: Update, then Later.
      final update = tester.getRect(find.text('Update'));
      final later = tester.getRect(find.text('Later'));
      expect(update.bottom, lessThan(later.top));
      expect(later.bottom, lessThanOrEqualTo(844));
    },
  );

  testWidgets(
    'appLaunch_launchScreensSupportLargeText_softUpdateStackedFocusOrderIsUpdateThenLater',
    (tester) async {
      final handle = tester.ensureSemantics();
      await _show(tester, SoftUpdateDialog(onLater: () {}), textScale: 2);
      final labels = <String>[];
      void visit(SemanticsNode node) {
        if (node.label == 'Update' || node.label == 'Later') {
          labels.add(node.label);
        }
        node
            .debugListChildrenInOrder(DebugSemanticsDumpOrder.traversalOrder)
            .forEach(visit);
      }

      visit(tester.getSemantics(find.byType(SoftUpdateDialog)));
      expect(labels, ['Update', 'Later']);
      handle.dispose();
    },
  );

  testWidgets(
    'appLaunch_updateActionOpensTheStorePage_goldenFlutterAndroidMessage',
    (tester) async {
      await _show(
        tester,
        const ForcedUpdateView(),
        platform: AppPlatform.android,
      );
      await tester.tap(find.text('Update'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      await expectLater(
        find.byType(Scaffold),
        matchesGoldenFile('goldens/forced_update_testChannelMessage.png'),
      );
      await tester.pump(const Duration(seconds: 7));
    },
  );
}
