import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/ar_entry/domain/ar_entry_state.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Height of the bar with "Close": the connection banner sits under it.
const double kArBlockedBarHeight = 56;

/// The full screen of a reason AR cannot start (`ar-session.md`, 1.2).
class ArBlockedView extends StatelessWidget {
  const ArBlockedView({
    required this.reason,
    required this.retrying,
    required this.onRetry,
    required this.onClose,
    super.key,
  });

  final ArBlock reason;
  final bool retrying;
  final VoidCallback onRetry;
  final VoidCallback onClose;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    final unsupported = reason == ArBlock.unsupported;
    final failed =
        reason == ArBlock.checkFailed || reason == ArBlock.servicesFailed;
    return Scaffold(
      body: SafeArea(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            SizedBox(
              height: kArBlockedBarHeight,
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: AppSpacing.xs),
                child: IconButton(
                  onPressed: onClose,
                  tooltip: l10n.arEntryClose,
                  icon: const Icon(Icons.close, size: 24),
                ),
              ),
            ),
            Expanded(
              child: StateView(
                icon: unsupported
                    ? Icons.block
                    : failed
                    ? Icons.warning
                    : Icons.wifi_off,
                iconColor: failed ? scheme.error : scheme.onSurfaceVariant,
                title: unsupported
                    ? l10n.arEntryUnsupportedTitle
                    : failed
                    ? l10n.stateErrorTitle
                    : l10n.stateOfflineTitle,
                message: switch (reason) {
                  ArBlock.offline => l10n.arEntryOfflineMessage,
                  ArBlock.servicesOffline => l10n.arEntryServicesOfflineMessage,
                  ArBlock.checkFailed => l10n.arEntryCheckFailedMessage,
                  ArBlock.servicesFailed => l10n.arEntryServicesFailedMessage,
                  ArBlock.unsupported => l10n.arEntryUnsupportedMessage,
                },
                primaryLabel: unsupported ? l10n.arEntryOk : l10n.stateRetry,
                onPrimary: unsupported ? onClose : onRetry,
                primaryBusy: retrying,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
