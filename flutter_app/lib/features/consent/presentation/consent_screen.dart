import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/app_minimizer.dart';
import 'package:room_planner_ar/core/ui/app_alert_dialog.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/consent/presentation/consent_controller.dart';
import 'package:room_planner_ar/features/launch/presentation/one_time_layout.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The consent request (`onboarding-and-consent.md`, 3): two equal answers,
/// no way past without one.
class ConsentScreen extends ConsumerStatefulWidget {
  const ConsentScreen({required this.onDone, super.key});

  /// The launch goes on, whether the answer was saved or not.
  final VoidCallback onDone;

  @override
  ConsumerState<ConsentScreen> createState() => _ConsentScreenState();
}

class _ConsentScreenState extends ConsumerState<ConsentScreen> {
  bool _answered = false;

  Future<void> _answer({required bool granted}) async {
    if (_answered) return;
    _answered = true;
    final saved = await ref
        .read(consentProvider.notifier)
        .save(granted: granted);
    if (!mounted) return;
    if (!saved) await _tellNotSaved();
    if (mounted) widget.onDone();
  }

  Future<void> _tellNotSaved() {
    final l10n = AppLocalizations.of(context);
    return showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (context) => AppAlertDialog(
        title: l10n.consentSaveFailedTitle,
        message: l10n.consentSaveFailedMessage,
        actions: [
          AppDialogAction(
            l10n.consentSaveFailedAction,
            () => Navigator.of(context).pop(),
            isDefault: true,
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    return PopScope(
      canPop: false,
      // Android "Back" minimises without an answer; iOS has no back here.
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) {
          unawaited(ref.read(appMinimizerProvider).moveToBackground());
        }
      },
      child: OneTimeLayout(
        content: [
          const ProductLogo(size: 72),
          const SizedBox(height: AppSpacing.xl),
          OneTimeTitle(l10n.consentTitle, style: theme.textTheme.headlineSmall),
          const SizedBox(height: AppSpacing.lg),
          for (final (i, text) in [
            l10n.consentCollected,
            l10n.consentNotCollected,
            l10n.consentChangeLater,
          ].indexed) ...[
            if (i > 0) const SizedBox(height: AppSpacing.md),
            WholeWords(text, style: theme.textTheme.bodyLarge),
          ],
        ],
        actions: [
          OneTimeAction(
            l10n.consentAllow,
            () => unawaited(_answer(granted: true)),
          ),
          OneTimeAction(
            l10n.consentDeny,
            () => unawaited(_answer(granted: false)),
          ),
        ],
      ),
    );
  }
}
