import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/ar_placement/presentation/editor_cards.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_announce.dart';
import 'package:room_planner_ar/features/room_scan/domain/guided_form.dart';
import 'package:room_planner_ar/features/room_scan/presentation/guided_actions.dart';
import 'package:room_planner_ar/features/room_scan/presentation/guided_layer.dart';
import 'package:room_planner_ar/features/room_scan/presentation/scan_parts.dart';
import 'package:room_planner_ar/features/room_scan/presentation/scan_preview.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The scan screen (`room-scan.md`). Pure rendering: [camera] is the native
/// view, everything over it is here.
class RoomScanView extends StatelessWidget {
  const RoomScanView({
    required this.state,
    required this.camera,
    required this.formats,
    required this.onExit,
    required this.onStart,
    required this.onFinish,
    required this.onRestart,
    required this.onClosePreview,
    required this.onDone,
    this.guided,
    this.actions,
    this.onClose,
    super.key,
  });

  /// The forms of the guided scan (Android).
  final GuidedForm? guided;
  final GuidedActions? actions;

  /// The close button of the guided scan.
  final VoidCallback? onClose;

  final RoomScanState state;
  final Widget camera;
  final DeviceFormats formats;

  /// "Cancel" and "Close" without a confirmation.
  final VoidCallback onExit;
  final VoidCallback onStart;

  /// "Get Scan".
  final VoidCallback onFinish;

  /// "Retry" and "Restart".
  final VoidCallback onRestart;

  /// "Close" of the preview, which asks first.
  final VoidCallback onClosePreview;
  final VoidCallback onDone;

  /// The camera is on the screen, not covered by an opaque state.
  bool get _overCamera => state is RoomScanReady || state is RoomScanRunning;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final light = theme.brightness == Brightness.light;
    final still = MediaQuery.disableAnimationsOf(context);
    final top = MediaQuery.paddingOf(context).top;
    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: !_overCamera && light
          ? SystemUiOverlayStyle.dark
          : SystemUiOverlayStyle.light,
      child: Scaffold(
        // The keyboard of the name dialog must not resize the camera.
        resizeToAvoidBottomInset: false,
        body: Stack(
          fit: StackFit.expand,
          children: [
            // In the tree for as long as the screen: "Starting" ends with the
            // first camera frame, which only a view on screen gets.
            ExcludeSemantics(child: camera),
            if (_overCamera)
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
            switch (state) {
              RoomScanStarting() => _opaque(
                context,
                Column(
                  children: [
                    Expanded(child: ScanBusy(text: l10n.arStarting)),
                    ScanButtonRow(left: _cancel(l10n, overCamera: false)),
                  ],
                ),
              ),
              RoomScanStartFailed() => _message(
                context,
                title: l10n.scanStartFailedTitle,
                message: l10n.scanStartFailedMessage,
                primary: l10n.stateRetry,
              ),
              RoomScanReady() => SafeArea(child: _tips(context)),
              RoomScanRunning(:final capture, :final hint) => switch (capture) {
                GuidedCapture() => GuidedLayer(
                  capture: capture,
                  hint: hint,
                  form: guided!,
                  formats: formats,
                  actions: actions!,
                  onClose: onClose!,
                  onFinish: onFinish,
                ),
                AutomaticCapture() => SafeArea(
                  child: _running(context, capture, hint, still: still),
                ),
              },
              RoomScanProcessing() => _opaque(
                context,
                ScanBusy(text: l10n.scanProcessing),
              ),
              RoomScanCompleted(:final model) => _opaque(
                context,
                ScanPreview(
                  model: model,
                  formats: formats,
                  onClose: onClosePreview,
                  onRestart: onRestart,
                  onDone: onDone,
                ),
              ),
              RoomScanProcessingFailed() => _message(
                context,
                title: l10n.scanProcessingFailedTitle,
                message: l10n.scanProcessingFailedMessage,
                primary: l10n.scanRestart,
              ),
              RoomScanInterrupted() => _message(
                context,
                title: l10n.scanInterruptedTitle,
                message: l10n.scanInterruptedMessage,
                primary: l10n.scanRestart,
              ),
            },
          ],
        ),
      ),
    );
  }

  Widget _opaque(BuildContext context, Widget child) => ColoredBox(
    color: Theme.of(context).colorScheme.surface,
    child: SafeArea(child: child),
  );

  /// A failure: the primary button restarts, "Close" leaves.
  Widget _message(
    BuildContext context, {
    required String title,
    required String message,
    required String primary,
  }) {
    return _opaque(
      context,
      ArAnnounced(
        keepContent: true,
        message: title,
        child: StateView(
          icon: Icons.warning,
          iconColor: Theme.of(context).colorScheme.error,
          title: title,
          message: message,
          primaryLabel: primary,
          onPrimary: onRestart,
          secondaryLabel: AppLocalizations.of(context).scanClose,
          onSecondary: onExit,
        ),
      ),
    );
  }

  Widget _cancel(AppLocalizations l10n, {bool overCamera = true}) =>
      ScanButton(label: l10n.scanCancel, onTap: onExit, overCamera: overCamera);

  Widget _tips(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    // The two kinds of scanning ask for different things.
    final tips = theme.platform == TargetPlatform.android
        ? [
            (Icons.lightbulb, l10n.scanTipLight),
            (Icons.directions_walk, l10n.scanTipWalk),
            (Icons.pin_drop, l10n.scanTipAim),
          ]
        : [
            (Icons.lightbulb, l10n.scanTipLight),
            (Icons.door_front_door, l10n.scanTipCloseDoors),
            (Icons.pin_drop, l10n.scanTipCenter),
          ];
    return Column(
      children: [
        Expanded(
          child: Padding(
            padding: const EdgeInsets.symmetric(
              horizontal: AppSpacing.lg,
              vertical: AppSpacing.lg,
            ),
            child: Center(
              child: ScanCard(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  spacing: AppSpacing.lg,
                  children: [
                    Semantics(
                      header: true,
                      child: Text(
                        l10n.scanTipsTitle,
                        textAlign: TextAlign.center,
                        style: theme.textTheme.titleMedium,
                      ),
                    ),
                    for (final (icon, text) in tips)
                      Row(
                        spacing: AppSpacing.md,
                        children: [
                          Icon(icon, size: 24),
                          Expanded(
                            child: Text(
                              text,
                              style: theme.textTheme.bodyMedium,
                            ),
                          ),
                        ],
                      ),
                  ],
                ),
              ),
            ),
          ),
        ),
        ScanButtonRow(
          left: _cancel(l10n),
          right: ScanButton(
            label: l10n.scanStart,
            onTap: onStart,
            primary: true,
          ),
        ),
      ],
    );
  }

  Widget _running(
    BuildContext context,
    RoomCapture capture,
    RoomScanHint? hint, {
    required bool still,
  }) {
    final l10n = AppLocalizations.of(context);
    final text = switch (hint) {
      null => null,
      RoomScanHint.lowLight => l10n.arLowLight,
      RoomScanHint.fastMotion => l10n.arSlowDown,
      RoomScanHint.lowTexture => l10n.arLowDetail,
      RoomScanHint.tooClose => l10n.scanTooClose,
      RoomScanHint.tooFar => l10n.scanTooFar,
      RoomScanHint.recoveringTracking => l10n.arMoveSlowly,
    };
    final fade = Duration(milliseconds: still ? 0 : 200);
    return Column(
      children: [
        // The hint is a message at the top, not to hide the room.
        Expanded(
          child: Stack(
            children: [
              if (!capture.canFinish)
                Center(
                  child: Padding(
                    padding: const EdgeInsets.all(AppSpacing.xxl),
                    child: IgnorePointer(
                      child: ArAnnounced(
                        message: l10n.scanFirstWall,
                        child: ScanCard(
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            spacing: AppSpacing.lg,
                            children: [
                              const Icon(Icons.screen_rotation_alt, size: 48),
                              Text(
                                l10n.scanFirstWall,
                                textAlign: TextAlign.center,
                                style: Theme.of(context).textTheme.titleMedium,
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
              if (text != null)
                Positioned(
                  left: 0,
                  right: 0,
                  top: AppSpacing.sm,
                  child: Center(child: EditorMessage(text: text)),
                ),
            ],
          ),
        ),
        ScanButtonRow(
          left: _cancel(l10n),
          // Only after the first wall.
          right: AnimatedSwitcher(
            duration: fade,
            child: capture.canFinish
                ? ScanButton(
                    label: l10n.scanGetScan,
                    onTap: onFinish,
                    primary: true,
                  )
                : const SizedBox(width: 0, height: kMinTouchTarget),
          ),
        ),
      ],
    );
  }
}
