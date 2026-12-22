import 'dart:async';
import 'dart:math' as math;

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_state_layout.dart';
import 'package:room_planner_ar/features/launch/presentation/update_action.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Runs "Update" and reports the outcome in a snackbar (4 s, the long
/// test-channel text 6 s). The screen or dialog that called it stays.
Future<void> runUpdate(BuildContext context, WidgetRef ref) async {
  final outcome = await ref.read(updateActionProvider)();
  if (!context.mounted) return;
  final l10n = AppLocalizations.of(context);
  final (message, seconds) = switch (outcome) {
    UpdateOutcome.opened => (null, 0),
    UpdateOutcome.testChannelMessage => (l10n.updateInstallFromTestChannel, 6),
    UpdateOutcome.storeUnavailable => (l10n.updateStoreCouldNotOpen, 4),
  };
  if (message == null) return;
  ScaffoldMessenger.of(context)
    ..hideCurrentSnackBar()
    ..showSnackBar(
      SnackBar(
        content: Text(message),
        duration: Duration(seconds: seconds),
      ),
    );
}

/// Blocking update screen: a single "Update" action, nothing closes it (taps
/// outside do nothing, system back does nothing). Used on the launch route
/// and, through the update gate, over any screen in a session.
class ForcedUpdateView extends ConsumerStatefulWidget {
  const ForcedUpdateView({super.key});

  @override
  ConsumerState<ForcedUpdateView> createState() => _ForcedUpdateViewState();
}

class _ForcedUpdateViewState extends ConsumerState<ForcedUpdateView> {
  Timer? _timer;
  bool _busy = false;

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  Future<void> _update() async {
    setState(() => _busy = true);
    // About a second of protection against double taps while the store opens.
    _timer?.cancel();
    _timer = Timer(const Duration(seconds: 1), () {
      if (mounted) setState(() => _busy = false);
    });
    await runUpdate(context, ref);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final reduceMotion = MediaQuery.disableAnimationsOf(context);
    return PopScope(
      canPop: false,
      child: Semantics(
        scopesRoute: true,
        namesRoute: true,
        label: l10n.updateRequiredTitle,
        explicitChildNodes: true,
        child: TweenAnimationBuilder<double>(
          tween: Tween(begin: reduceMotion ? 1 : 0, end: 1),
          duration: reduceMotion
              ? Duration.zero
              : const Duration(milliseconds: 200),
          builder: (context, opacity, child) =>
              Opacity(opacity: opacity, child: child),
          child: LaunchStateLayout(
            child: StateView(
              icon: Icons.system_update_alt,
              iconColor: context.extraColors.textAccent,
              title: l10n.updateRequiredTitle,
              message: l10n.updateRequiredMessage,
              primaryLabel: l10n.updateAction,
              onPrimary: _update,
              primaryBusy: _busy,
            ),
          ),
        ),
      ),
    );
  }
}

/// Soft update dialog over the screen that follows. Taps outside do not close
/// it; system back (Android) acts as "Later". "Update" keeps it open.
class SoftUpdateDialog extends ConsumerWidget {
  const SoftUpdateDialog({required this.onLater, super.key});

  final VoidCallback onLater;

  /// From about 130% the two buttons no longer fit side by side.
  static const stackedFromTextScale = 1.3;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final media = MediaQuery.of(context);
    final reduceMotion = media.disableAnimations;
    final stacked = media.textScaler.scale(16) / 16 >= stackedFromTextScale;
    // Never negative, however low the window is (split screen, landscape).
    final maxHeight = math.max(
      0.0,
      media.size.height - media.padding.vertical - 2 * AppSpacing.xxl,
    );

    Widget button(String label, VoidCallback onTap, {required bool primary}) {
      return FilledButton(
        onPressed: onTap,
        style: FilledButton.styleFrom(
          backgroundColor: primary ? scheme.primary : Colors.transparent,
          foregroundColor: primary
              ? scheme.onPrimary
              : context.extraColors.textAction,
          minimumSize: const Size(0, kMinTouchTarget),
          padding: const EdgeInsets.symmetric(
            horizontal: AppSpacing.xl,
            vertical: AppSpacing.md,
          ),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(AppRadius.lg),
          ),
          textStyle: theme.textTheme.titleMedium,
        ),
        child: Text(label, textAlign: TextAlign.center),
      );
    }

    final later = button(l10n.updateLater, onLater, primary: false);
    final update = button(
      l10n.updateAction,
      () => unawaited(runUpdate(context, ref)),
      primary: true,
    );

    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) onLater();
      },
      child: Stack(
        children: [
          // Scrim; a tap on it does nothing.
          ModalBarrier(color: scheme.scrim, dismissible: false),
          SafeArea(
            child: Center(
              child: TweenAnimationBuilder<double>(
                tween: Tween(begin: reduceMotion ? 1 : 0, end: 1),
                duration: reduceMotion
                    ? Duration.zero
                    : const Duration(milliseconds: 200),
                curve: Curves.easeOut,
                builder: (context, t, child) => Opacity(
                  opacity: t,
                  child: Transform.scale(scale: 0.95 + 0.05 * t, child: child),
                ),
                child: Semantics(
                  scopesRoute: true,
                  namesRoute: true,
                  explicitChildNodes: true,
                  label: l10n.updateAvailableTitle,
                  child: Container(
                    margin: const EdgeInsets.symmetric(
                      horizontal: AppSpacing.xxl,
                    ),
                    padding: const EdgeInsets.all(AppSpacing.lg),
                    constraints: BoxConstraints(maxHeight: maxHeight),
                    decoration: BoxDecoration(
                      color: context.extraColors.surfaceElevated,
                      borderRadius: BorderRadius.circular(AppRadius.lg),
                      boxShadow: AppElevation.dialog,
                    ),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        // Text scrolls; the actions stay visible below it.
                        Flexible(
                          child: Scrollbar(
                            child: SingleChildScrollView(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Semantics(
                                    header: true,
                                    child: Text(
                                      l10n.updateAvailableTitle,
                                      style: theme.textTheme.headlineSmall,
                                    ),
                                  ),
                                  const SizedBox(height: AppSpacing.sm),
                                  Text(
                                    l10n.updateAvailableMessage,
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
                        if (stacked)
                          // Reading order = visual order: Update, Later.
                          Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              update,
                              const SizedBox(height: AppSpacing.sm),
                              later,
                            ],
                          )
                        else
                          Row(
                            mainAxisAlignment: MainAxisAlignment.end,
                            children: [
                              later,
                              const SizedBox(width: AppSpacing.sm),
                              update,
                            ],
                          ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
