import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Size of the state icon (dp), not scaled with the text.
const double kStateIconSize = 96;

/// Maximum width of the state content column (dp).
const double kStateMaxContentWidth = 400;

/// Shared full-area state (offline, error, ...) from
/// `docs/design/screens/states-error-offline-loading.md`; the layout is the
/// same "LaunchState" column used by the launch screens.
///
/// Pure rendering: the screen decides which state to show (offline when there
/// is no connection, error when connected) and what Retry does; after a retry
/// the screen moves to content or empty by itself.
class StateView extends StatelessWidget {
  const StateView({
    required this.icon,
    required this.title,
    required this.message,
    this.iconColor,
    this.primaryLabel,
    this.onPrimary,
    this.primaryBusy = false,
    this.secondaryLabel,
    this.onSecondary,
    this.topAligned = false,
    this.topPadding,
    this.hint,
    super.key,
  });

  /// "No internet connection" with the standard texts and a Retry button.
  /// Pass [message] to override the explanation (launch screens do).
  factory StateView.offline(
    BuildContext context, {
    required VoidCallback onRetry,
    String? message,
    String? secondaryLabel,
    VoidCallback? onSecondary,
    String? hint,
    Key? key,
  }) {
    final l10n = AppLocalizations.of(context);
    return StateView(
      key: key,
      icon: Icons.wifi_off,
      iconColor: Theme.of(context).colorScheme.onSurfaceVariant,
      title: l10n.stateOfflineTitle,
      message: message ?? l10n.stateOfflineMessage,
      primaryLabel: l10n.stateRetry,
      onPrimary: onRetry,
      secondaryLabel: secondaryLabel,
      onSecondary: onSecondary,
      hint: hint,
    );
  }

  /// "Something went wrong" with the standard texts and a Retry button.
  factory StateView.error(
    BuildContext context, {
    required VoidCallback onRetry,
    String? message,
    String? secondaryLabel,
    VoidCallback? onSecondary,
    Key? key,
  }) {
    final l10n = AppLocalizations.of(context);
    return StateView(
      key: key,
      icon: Icons.warning,
      iconColor: Theme.of(context).colorScheme.error,
      title: l10n.stateErrorTitle,
      message: message ?? l10n.stateErrorMessage,
      primaryLabel: l10n.stateRetry,
      onPrimary: onRetry,
      secondaryLabel: secondaryLabel,
      onSecondary: onSecondary,
    );
  }

  final IconData icon;
  final Color? iconColor;
  final String title;
  final String message;
  final String? primaryLabel;
  final VoidCallback? onPrimary;

  /// Shows a small spinner in the primary button instead of its label and
  /// disables it (feedback of a retry that has no screen change).
  final bool primaryBusy;
  final String? secondaryLabel;
  final VoidCallback? onSecondary;

  /// Under the top of the area instead of in its middle.
  final bool topAligned;

  /// Above the icon when [topAligned]; `lg` without it.
  final double? topPadding;

  /// Feedback under the primary button, read when it appears.
  final String? hint;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    return LayoutBuilder(
      builder: (context, constraints) {
        return SingleChildScrollView(
          child: ConstrainedBox(
            constraints: BoxConstraints(minHeight: constraints.maxHeight),
            child: Align(
              alignment: topAligned ? Alignment.topCenter : Alignment.center,
              child: Padding(
                padding: EdgeInsets.fromLTRB(
                  AppSpacing.xxl,
                  topAligned ? topPadding ?? AppSpacing.lg : AppSpacing.xl,
                  AppSpacing.xxl,
                  topAligned ? AppSpacing.lg : AppSpacing.xl,
                ),
                child: ConstrainedBox(
                  constraints: const BoxConstraints(
                    maxWidth: kStateMaxContentWidth,
                  ),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      ExcludeSemantics(
                        child: Icon(
                          icon,
                          size: kStateIconSize,
                          color: iconColor ?? scheme.onSurface,
                        ),
                      ),
                      const SizedBox(height: AppSpacing.lg),
                      Semantics(
                        header: true,
                        child: Text(
                          title,
                          textAlign: TextAlign.center,
                          style: theme.textTheme.titleLarge,
                        ),
                      ),
                      const SizedBox(height: AppSpacing.sm),
                      Text(
                        message,
                        textAlign: TextAlign.center,
                        style: theme.textTheme.bodyMedium?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                      if (primaryLabel != null) ...[
                        const SizedBox(height: AppSpacing.xl),
                        _StateButton(
                          label: primaryLabel!,
                          onPressed: primaryBusy ? null : onPrimary,
                          busy: primaryBusy,
                          background: scheme.primary,
                          foreground: scheme.onPrimary,
                        ),
                      ],
                      if (hint != null) ...[
                        const SizedBox(height: AppSpacing.md),
                        Semantics(
                          liveRegion: true,
                          child: Text(
                            hint!,
                            textAlign: TextAlign.center,
                            style: theme.textTheme.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ),
                      ],
                      if (secondaryLabel != null) ...[
                        SizedBox(
                          // As far from the text as a primary button would be.
                          height: primaryLabel == null
                              ? AppSpacing.xl
                              : AppSpacing.md,
                        ),
                        _StateButton(
                          label: secondaryLabel!,
                          onPressed: onSecondary,
                          background: scheme.surfaceContainerHighest,
                          foreground: scheme.onSurface,
                        ),
                      ],
                    ],
                  ),
                ),
              ),
            ),
          ),
        );
      },
    );
  }
}

class _StateButton extends StatelessWidget {
  const _StateButton({
    required this.label,
    required this.onPressed,
    required this.background,
    required this.foreground,
    this.busy = false,
  });

  final String label;
  final VoidCallback? onPressed;
  final Color background;
  final Color foreground;
  final bool busy;

  @override
  Widget build(BuildContext context) {
    return FilledButton(
      onPressed: onPressed,
      style: FilledButton.styleFrom(
        backgroundColor: background,
        foregroundColor: foreground,
        disabledBackgroundColor: background,
        disabledForegroundColor: foreground,
        overlayColor: foreground,
        minimumSize: const Size.fromHeight(kMinTouchTarget),
        padding: const EdgeInsets.symmetric(
          horizontal: AppSpacing.xl,
          vertical: AppSpacing.md,
        ),
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppRadius.lg),
        ),
        textStyle: Theme.of(context).textTheme.titleMedium,
      ),
      child: busy
          ? Semantics(
              label: label,
              child: SizedBox.square(
                dimension: 20,
                child: CircularProgressIndicator(
                  strokeWidth: 2,
                  color: foreground,
                ),
              ),
            )
          : Text(label, textAlign: TextAlign.center),
    );
  }
}
