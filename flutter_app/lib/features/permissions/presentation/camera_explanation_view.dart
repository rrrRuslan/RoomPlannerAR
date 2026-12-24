import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The full screen before the system request (`ar-session.md`, 1.5):
/// "Continue" is the only action. Whether "back" closes it is up to the route.
class CameraExplanationView extends StatelessWidget {
  const CameraExplanationView({
    required this.scans,
    required this.onContinue,
    super.key,
  });

  /// The device can scan rooms, so the camera is for that too.
  final bool scans;
  final VoidCallback onContinue;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(
            AppSpacing.xxl,
            AppSpacing.xxl,
            AppSpacing.xxl,
            AppSpacing.xl,
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              // The text scrolls; the button stays at the bottom.
              Expanded(
                child: Center(
                  child: SingleChildScrollView(
                    child: Column(
                      children: [
                        ExcludeSemantics(
                          child: Icon(
                            Icons.photo_camera,
                            size: kStateIconSize,
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                        const SizedBox(height: AppSpacing.lg),
                        Semantics(
                          header: true,
                          child: Text(
                            l10n.cameraExplanationTitle,
                            textAlign: TextAlign.center,
                            style: theme.textTheme.titleLarge,
                          ),
                        ),
                        const SizedBox(height: AppSpacing.sm),
                        Text(
                          scans
                              ? l10n.cameraExplanationMessage
                              : l10n.cameraExplanationMessageNoScans,
                          textAlign: TextAlign.center,
                          style: theme.textTheme.bodyMedium?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
              const SizedBox(height: AppSpacing.lg),
              FilledButton(
                onPressed: onContinue,
                style: FilledButton.styleFrom(
                  minimumSize: const Size.fromHeight(kMinTouchTarget),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(AppRadius.lg),
                  ),
                  textStyle: theme.textTheme.titleMedium,
                ),
                child: Text(l10n.cameraContinue),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
