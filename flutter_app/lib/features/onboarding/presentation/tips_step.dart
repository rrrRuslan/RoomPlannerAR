import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/launch/presentation/one_time_layout.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The last step (`onboarding-and-consent.md`, 6): the same on every device.
class TipsStep extends StatelessWidget {
  const TipsStep({required this.onContinue, super.key});

  final VoidCallback onContinue;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    return OneTimeLayout(
      content: [
        OneTimeTitle(l10n.tipsTitle, style: theme.textTheme.headlineMedium),
        const SizedBox(height: AppSpacing.xl),
        OneTimePoint(icon: Icons.lightbulb, text: l10n.tipsLight),
        const SizedBox(height: AppSpacing.lg),
        OneTimePoint(icon: Icons.visibility, text: l10n.tipsObstacles),
      ],
      actions: [
        OneTimeAction(l10n.onboardingContinue, onContinue, primary: true),
      ],
    );
  }
}
