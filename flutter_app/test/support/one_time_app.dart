import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/app_minimizer.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_overlay.dart';
import 'package:room_planner_ar/features/launch/presentation/one_time_layout.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';

import 'fake_connectivity.dart';
import 'launch_app.dart';

/// One screen of the first launch with fakes around it.
Future<FakeMinimizer> pumpOneTime(
  WidgetTester tester,
  Widget screen, {
  List<Override> overrides = const [],
  TargetPlatform platform = TargetPlatform.android,
  ThemeMode themeMode = ThemeMode.light,
  double textScale = 1,
  double width = 390,
  double height = 844,
  FakeConnectivitySource? connectivity,
  bool online = true,
}) async {
  final minimizer = FakeMinimizer();
  phoneSurface(tester, textScale: textScale, width: width, height: height);
  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        connectivitySourceProvider.overrideWithValue(
          connectivity ?? FakeConnectivitySource(online: online),
        ),
        appPlatformProvider.overrideWithValue(
          platform == TargetPlatform.iOS
              ? AppPlatform.ios
              : AppPlatform.android,
        ),
        appMinimizerProvider.overrideWithValue(minimizer),
        ...overrides,
      ],
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: AppTheme.light().copyWith(platform: platform),
        darkTheme: AppTheme.dark().copyWith(platform: platform),
        themeMode: themeMode,
        supportedLocales: AppLocalizations.supportedLocales,
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        builder: (context, child) => ConnectivityBannerOverlay(child: child!),
        home: screen,
      ),
    ),
  );
  await tester.pump();
  await tester.pump(const Duration(milliseconds: 100));
  return minimizer;
}

/// The logo is decoded on the real event loop.
Future<void> loadLogo(WidgetTester tester) async {
  await tester.runAsync(
    () => precacheImage(
      const AssetImage(ProductLogo.asset),
      tester.element(find.byType(MaterialApp)),
    ),
  );
  await tester.pump();
}
