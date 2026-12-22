import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_flow.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_state_layout.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Launch error: the catalog could not be loaded, and not because there is no
/// connection. "Retry" starts a new attempt (with the loading screen),
/// "Continue" goes on without the catalog.
class LaunchErrorView extends ConsumerWidget {
  const LaunchErrorView({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final flow = ref.read(launchFlowProvider.notifier);
    return LaunchStateLayout(
      child: StateView.error(
        context,
        message: l10n.launchErrorMessage,
        onRetry: () => unawaited(flow.retry()),
        secondaryLabel: l10n.launchContinue,
        onSecondary: flow.continueWithoutCatalog,
      ),
    );
  }
}

/// Launch offline: "Retry" with no connection gives feedback and stays (a
/// spinner in the button for up to 600 ms and a snackbar), never hangs and
/// never becomes a server error. The automatic retry after the connection
/// returns is the loader's, through the shared reconnect mechanism.
class LaunchOfflineView extends ConsumerStatefulWidget {
  const LaunchOfflineView({super.key});

  @override
  ConsumerState<LaunchOfflineView> createState() => _LaunchOfflineViewState();
}

class _LaunchOfflineViewState extends ConsumerState<LaunchOfflineView> {
  static const feedbackDuration = Duration(milliseconds: 600);

  Timer? _timer;
  bool _busy = false;

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  void _retry() {
    final online = ref.read(isOnlineProvider).value ?? true;
    if (online) {
      unawaited(ref.read(launchFlowProvider.notifier).retry());
      return;
    }
    setState(() => _busy = true);
    _timer?.cancel();
    _timer = Timer(feedbackDuration, () {
      if (mounted) setState(() => _busy = false);
    });
    final messenger = ScaffoldMessenger.of(context);
    messenger
      ..hideCurrentSnackBar()
      ..showSnackBar(
        SnackBar(
          content: Text(AppLocalizations.of(context).launchStillOffline),
          duration: const Duration(seconds: 4),
        ),
      );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final flow = ref.read(launchFlowProvider.notifier);
    final offline = StateView.offline(
      context,
      message: l10n.launchOfflineMessage,
      onRetry: _retry,
      secondaryLabel: l10n.launchContinue,
      onSecondary: flow.continueWithoutCatalog,
    );
    return LaunchStateLayout(
      child: StateView(
        icon: offline.icon,
        iconColor: offline.iconColor,
        title: offline.title,
        message: offline.message,
        primaryLabel: offline.primaryLabel,
        onPrimary: offline.onPrimary,
        primaryBusy: _busy,
        secondaryLabel: offline.secondaryLabel,
        onSecondary: offline.onSecondary,
      ),
    );
  }
}
