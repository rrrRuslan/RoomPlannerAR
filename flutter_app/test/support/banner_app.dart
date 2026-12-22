import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_theme.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_overlay.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

import 'fake_connectivity.dart';

/// App shell with the real banner overlay above a two-route navigator.
class BannerHarness extends StatelessWidget {
  const BannerHarness({
    required this.source,
    this.home,
    this.themeMode = ThemeMode.light,
    super.key,
  });

  final FakeConnectivitySource source;
  final Widget? home;
  final ThemeMode themeMode;

  @override
  Widget build(BuildContext context) {
    return ProviderScope(
      overrides: [connectivitySourceProvider.overrideWithValue(source)],
      child: Consumer(
        builder: (context, ref, _) {
          ref.watch(reconnectRetryProvider);
          return MaterialApp(
            debugShowCheckedModeBanner: false,
            theme: AppTheme.light(),
            darkTheme: AppTheme.dark(),
            themeMode: themeMode,
            supportedLocales: AppLocalizations.supportedLocales,
            localizationsDelegates: AppLocalizations.localizationsDelegates,
            builder: (context, child) => ConnectivityBannerOverlay(
              child: child ?? const SizedBox.shrink(),
            ),
            home: home ?? const FirstScreen(),
          );
        },
      ),
    );
  }
}

class FirstScreen extends StatelessWidget {
  const FirstScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return BannerInsetScope(
      extent: kToolbarHeight,
      child: Scaffold(
        appBar: AppBar(
          title: const Text('First'),
          actions: [
            IconButton(
              key: const Key('appBarButton'),
              icon: const Icon(Icons.more_horiz),
              onPressed: () {},
            ),
          ],
        ),
        body: Center(
          child: ElevatedButton(
            key: const Key('open'),
            onPressed: () => Navigator.of(context).push(
              MaterialPageRoute<void>(builder: (_) => const SecondScreen()),
            ),
            child: const Text('Open'),
          ),
        ),
      ),
    );
  }
}

class SecondScreen extends StatelessWidget {
  const SecondScreen({super.key});

  @override
  Widget build(BuildContext context) =>
      const Scaffold(body: Center(child: Text('Second')));
}
