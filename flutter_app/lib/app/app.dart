import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/app/router.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/core/ui/themed_system_bars.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_overlay.dart';
import 'package:room_planner_ar/features/launch/presentation/update_gate.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Root widget. UI language is English only (ADR-009): any device language
/// resolves to `en` because it is the only supported locale.
class RoomPlannerApp extends ConsumerWidget {
  const RoomPlannerApp({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    // Keeps the shared "retry once after reconnect" mechanism alive without
    // rebuilding the app when its state changes.
    ref.listen(reconnectRetryProvider, (_, _) {});
    return MaterialApp.router(
      onGenerateTitle: (context) => AppLocalizations.of(context).appTitle,
      theme: AppTheme.light(),
      darkTheme: AppTheme.dark(),
      routerConfig: ref.watch(appRouterProvider),
      supportedLocales: AppLocalizations.supportedLocales,
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      // Above every route, so banners also cover dialogs' routes and
      // full-screen screens and survive navigation.
      // The update gate is under the banners: the banner still shows on the
      // blocking screen.
      builder: (context, child) => ThemedSystemBars(
        child: ConnectivityBannerOverlay(
          child: UpdateGate(child: child ?? const SizedBox.shrink()),
        ),
      ),
    );
  }
}
