import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/launch/presentation/one_time_layout.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The first step (`onboarding-and-consent.md`, 4): from the app's own
/// resources, so it needs no network.
class IntroStep extends StatelessWidget {
  const IntroStep({required this.onContinue, super.key});

  final VoidCallback onContinue;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    return OneTimeLayout(
      content: [
        const ProductLogo(size: 96),
        const SizedBox(height: AppSpacing.xl),
        OneTimeTitle(l10n.introTitle, style: theme.textTheme.headlineMedium),
        const SizedBox(height: AppSpacing.xl),
        for (final (i, (icon, text)) in [
          (Icons.weekend, l10n.introPointPlace),
          (Icons.grid_view, l10n.introPointBrowse),
          (Icons.bookmark, l10n.introPointSave),
        ].indexed) ...[
          if (i > 0) const SizedBox(height: AppSpacing.lg),
          OneTimePoint(icon: icon, text: text),
        ],
      ],
      actions: [
        OneTimeAction(l10n.onboardingContinue, onContinue, primary: true),
      ],
    );
  }
}
