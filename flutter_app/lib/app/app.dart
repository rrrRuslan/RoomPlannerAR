import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/app/router.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Root widget. UI language is English only (ADR-009).
class RoomPlannerApp extends ConsumerWidget {
  const RoomPlannerApp({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return MaterialApp.router(
      onGenerateTitle: (context) => AppLocalizations.of(context).appTitle,
      theme: AppTheme.light(),
      darkTheme: AppTheme.dark(),
      routerConfig: ref.watch(appRouterProvider),
      locale: const Locale('en'),
      supportedLocales: AppLocalizations.supportedLocales,
      localizationsDelegates: AppLocalizations.localizationsDelegates,
    );
  }
}
