import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The warning of a device without depth data (`ar-session.md`, 1.4): "Got it"
/// is its only action.
class LowerAccuracyDialog extends StatelessWidget {
  const LowerAccuracyDialog({required this.onGotIt, super.key});

  final VoidCallback onGotIt;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final ios = theme.platform == TargetPlatform.iOS;
    return Dialog(
      backgroundColor: context.extraColors.surfaceElevated,
      surfaceTintColor: Colors.transparent,
      insetPadding: const EdgeInsets.all(AppSpacing.xxl),
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(AppRadius.lg),
      ),
      child: Semantics(
        scopesRoute: true,
        explicitChildNodes: true,
        child: SingleChildScrollView(
          child: Padding(
            padding: const EdgeInsets.all(AppSpacing.lg),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Semantics(
                  header: true,
                  namesRoute: true,
                  child: Text(
                    l10n.arEntryAccuracyTitle,
                    textAlign: TextAlign.center,
                    style: theme.textTheme.headlineSmall,
                  ),
                ),
                const SizedBox(height: AppSpacing.sm),
                Text(
                  ios
                      ? l10n.arEntryAccuracyMessageIos
                      : l10n.arEntryAccuracyMessageAndroid,
                  textAlign: TextAlign.center,
                  style: theme.textTheme.bodyMedium?.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: AppSpacing.xl),
                FilledButton(
                  onPressed: onGotIt,
                  style: FilledButton.styleFrom(
                    minimumSize: const Size.fromHeight(kMinTouchTarget),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(AppRadius.lg),
                    ),
                    textStyle: theme.textTheme.titleMedium,
                  ),
                  child: Text(l10n.arEntryGotIt),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
