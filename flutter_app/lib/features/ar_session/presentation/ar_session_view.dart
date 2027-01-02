import 'package:ar_bridge/ar_bridge.dart';
import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/ar_session/domain/ar_screen_state.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_announce.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_controls.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_hint_card.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The AR screen of a new design (`ar-session.md`, 2 and 3). Pure rendering:
/// [camera] is the native view, everything over it is here.
class ArSessionView extends StatelessWidget {
  const ArSessionView({
    required this.state,
    required this.camera,
    required this.editor,
    required this.onExit,
    required this.onScan,
    required this.onSkip,
    required this.onConfirm,
    required this.onRestart,
    required this.onRetry,
    this.itemsAtRisk = false,
    super.key,
  });

  final ArScreenState state;
  final Widget camera;

  /// From "Ready for placement" on, instead of the card and the controls.
  final Widget editor;

  /// Models are placed: "Retry" after a failure removes them.
  final bool itemsAtRisk;

  /// "Cancel" and "Close".
  final VoidCallback onExit;
  final VoidCallback onScan;
  final VoidCallback onSkip;
  final VoidCallback onConfirm;
  final VoidCallback onRestart;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final session = state.session;
    final failed = session is ArSessionFailed;
    final light = Theme.of(context).brightness == Brightness.light;
    final scheme = Theme.of(context).colorScheme;
    final top = MediaQuery.paddingOf(context).top;
    final still = MediaQuery.disableAnimationsOf(context);
    return BannerInsetScope(
      extent: 0,
      darkBanner: !failed,
      child: AnnotatedRegion<SystemUiOverlayStyle>(
        value: failed && light
            ? SystemUiOverlayStyle.dark
            : SystemUiOverlayStyle.light,
        child: Scaffold(
          body: Stack(
            fit: StackFit.expand,
            children: [
              // In the tree for as long as the screen: "Starting" ends with
              // the first camera frame, which only a view on screen gets.
              // Opaque states lie over it.
              ExcludeSemantics(child: camera),
              if (session is ArSessionFailed)
                _failed(context, session.error)
              else ...[
                Align(
                  alignment: Alignment.topCenter,
                  child: IgnorePointer(
                    child: Container(
                      height: top + AppSpacing.xl,
                      decoration: BoxDecoration(
                        gradient: LinearGradient(
                          begin: Alignment.topCenter,
                          end: Alignment.bottomCenter,
                          colors: [scheme.scrim, scheme.scrim.withAlpha(0)],
                        ),
                      ),
                    ),
                  ),
                ),
                AnimatedSwitcher(
                  duration: Duration(milliseconds: still ? 100 : 200),
                  child: session is ArSessionStarting
                      ? const _Starting()
                      : const SizedBox.shrink(),
                ),
                if (state.setup is SetupReadyForPlacement)
                  editor
                else
                  SafeArea(child: _overCamera(context, still: still)),
              ],
            ],
          ),
        ),
      ),
    );
  }

  /// The card in the middle of the screen over the control row.
  Widget _overCamera(BuildContext context, {required bool still}) {
    final card = arCardOf(state);
    final large = arLargeFont(context);
    final fade = Duration(milliseconds: still ? 100 : 200);
    return Column(
      children: [
        // As much above as the controls take below: the card is centered.
        if (!large) const SizedBox(height: 68 + AppSpacing.sm),
        Expanded(
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: AppSpacing.lg),
            child: AnimatedSwitcher(
              duration: fade,
              reverseDuration: Duration(milliseconds: still ? 100 : 150),
              transitionBuilder: (child, animation) {
                final faded = FadeTransition(opacity: animation, child: child);
                if (still || child.key != const ValueKey(ArCard.success)) {
                  return faded;
                }
                return ScaleTransition(
                  scale: Tween(begin: 0.9, end: 1.0).animate(animation),
                  child: faded,
                );
              },
              child: card == null
                  ? const SizedBox.shrink()
                  : Center(
                      key: ValueKey(card),
                      child: ArHintCard(card: card, quiet: state.quietHint),
                    ),
            ),
          ),
        ),
        _controls(context),
      ],
    );
  }

  Widget _controls(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final setup = state.setup;
    final cancel = (label: l10n.arCancel, onTap: onExit);
    return switch (setup) {
      // The editor has its own controls and takes the place of these.
      null || SetupReadyForPlacement() => ArControls(left: cancel),
      SetupStartPosition(:final actionsEnabled) => ArControls(
        left: cancel,
        center: ArCenterAction(l10n.arScan, actionsEnabled ? onScan : null),
        right: (label: l10n.arSkip, onTap: actionsEnabled ? onSkip : null),
      ),
      SetupInstruction() => ArControls(
        left: cancel,
        center: const ArCenterProgress(0),
      ),
      SetupScanning(:final progressPercent, :final gridHint) => ArControls(
        left: cancel,
        center: gridHint == GridHint.offerRestart
            ? ArCenterRestart(onRestart)
            : ArCenterProgress(progressPercent),
      ),
      SetupCompleted() => ArControls(
        left: cancel,
        center: ArCenterAction(l10n.arEntryOk, onConfirm),
      ),
    };
  }

  Widget _failed(BuildContext context, ArSessionError error) {
    final l10n = AppLocalizations.of(context);
    final stopped = error == ArSessionError.runtimeFailed;
    return ColoredBox(
      color: Theme.of(context).colorScheme.surface,
      child: SafeArea(
        child: ArAnnounced(
          keepContent: true,
          message: stopped ? l10n.arStoppedTitle : l10n.arStartFailedTitle,
          child: StateView(
            icon: Icons.warning,
            iconColor: Theme.of(context).colorScheme.error,
            title: stopped ? l10n.arStoppedTitle : l10n.arStartFailedTitle,
            message: !stopped
                ? l10n.arStartFailedMessage
                : itemsAtRisk
                ? l10n.arStoppedWithItemsMessage
                : l10n.arStoppedMessage,
            primaryLabel: l10n.stateRetry,
            onPrimary: onRetry,
            secondaryLabel: l10n.arEntryClose,
            onSecondary: onExit,
          ),
        ),
      ),
    );
  }
}

class _Starting extends StatelessWidget {
  const _Starting();

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final color = context.extraColors.textAction;
    final text = AppLocalizations.of(context).arStarting;
    return ColoredBox(
      color: theme.colorScheme.surface,
      child: Center(
        child: ArAnnounced(
          message: text,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              ExcludeSemantics(
                child: SizedBox.square(
                  dimension: 32,
                  child: theme.platform == TargetPlatform.iOS
                      ? CupertinoActivityIndicator(radius: 16, color: color)
                      : CircularProgressIndicator(color: color),
                ),
              ),
              const SizedBox(height: AppSpacing.lg),
              Text(text, style: theme.textTheme.titleMedium),
            ],
          ),
        ),
      ),
    );
  }
}
