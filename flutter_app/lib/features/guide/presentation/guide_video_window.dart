import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_view.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_playback.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_args.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_video_controls.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The least height of the video window.
const videoWindowMinHeight = 240.0;

/// VoiceOver is told that the video failed; Android reads the live region of
/// the title itself.
void announceVideoFailure(
  BuildContext context,
  VideoPhase? previous,
  VideoPhase next,
) {
  if (previous == next || !announcesExplicitly(Theme.of(context).platform)) {
    return;
  }
  final l10n = AppLocalizations.of(context);
  final title = switch (next) {
    VideoPhase.offline => l10n.stateOfflineTitle,
    VideoPhase.error => l10n.stateErrorTitle,
    _ => null,
  };
  if (title != null) catalogAnnounce(context, title);
}

/// The video of one topic with its controls (`user-guide.md`, 3.1 and 4). Only
/// the [current] topic shows anything.
class GuideVideoWindow extends ConsumerWidget {
  const GuideVideoWindow({
    required this.args,
    required this.title,
    required this.current,
    this.onFullScreen,
    this.fullScreenKey,
    super.key,
  });

  final GuidePlayerArgs args;
  final String title;
  final bool current;

  /// `null` where there is no full screen (onboarding).
  final VoidCallback? onFullScreen;
  final Key? fullScreenKey;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final theme = Theme.of(context);
    Widget window(Widget child) => ConstrainedBox(
      constraints: const BoxConstraints(minHeight: videoWindowMinHeight),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(AppRadius.md),
        child: ColoredBox(
          color: theme.colorScheme.surfaceContainer,
          child: child,
        ),
      ),
    );
    if (!current) return window(const SizedBox.expand());
    final state = ref.watch(guidePlayerProvider(args));
    final player = ref.watch(guidePlayerProvider(args).notifier);
    if (state.phase case VideoPhase.offline || VideoPhase.error) {
      return Semantics(
        container: true,
        explicitChildNodes: true,
        // The place of the video in the reading order.
        sortKey: const OrdinalSortKey(2),
        child: window(
          _Failure(
            offline: state.phase == VideoPhase.offline,
            stillOffline: state.stillOffline,
            onRetry: player.retry,
          ),
        ),
      );
    }
    final l10n = AppLocalizations.of(context);
    final video = player.video;
    final busy = state.buffering || (video != null && !state.hasFrame);
    final value = switch (state.phase) {
      _ when busy => l10n.launchLoading,
      VideoPhase.playing => l10n.guideVideoPlaying,
      VideoPhase.paused => l10n.guideVideoPaused,
      VideoPhase.ended => l10n.guideVideoFinished,
      _ => l10n.launchLoading,
    };
    final (icon, label, action) = switch (state.phase) {
      VideoPhase.playing => (Icons.pause, l10n.guidePause, player.pause),
      VideoPhase.ended => (Icons.replay, l10n.guideReplay, player.play),
      _ => (Icons.play_arrow, l10n.guidePlay, player.play),
    };
    return Semantics(
      container: true,
      explicitChildNodes: true,
      sortKey: const OrdinalSortKey(2),
      label: l10n.guideVideoLabel(title),
      value: value,
      onTap: player.toggle,
      child: window(
        ControlsPinned(
          builder: (context, pinned) {
            final visible = pinned || state.controlsVisible;
            return Stack(
              alignment: Alignment.center,
              children: [
                if (video != null && state.hasFrame)
                  Positioned.fill(
                    child: ExcludeSemantics(
                      child: KeyedSubtree(
                        key: ValueKey(state.video),
                        child: video.view(),
                      ),
                    ),
                  ),
                Positioned.fill(
                  child: GestureDetector(
                    behavior: HitTestBehavior.opaque,
                    excludeFromSemantics: true,
                    // At the end a touch plays again.
                    onTap: state.phase == VideoPhase.ended
                        ? player.play
                        : player.toggleControls,
                  ),
                ),
                if (busy && !visible)
                  Positioned.fill(
                    child: IgnorePointer(
                      child: Center(
                        child: VideoSpinner(onScrim: state.hasFrame),
                      ),
                    ),
                  ),
                Positioned.fill(
                  child: FadingControls(
                    visible: visible,
                    child: Stack(
                      children: [
                        Center(
                          child: VideoButton(
                            icon: icon,
                            label: label,
                            onPressed: action,
                            size: 64,
                            iconSize: 32,
                            order: 1,
                          ),
                        ),
                        // Not after the end of a topic that has a next one:
                        // the player moves on in a moment.
                        if (onFullScreen != null &&
                            state.hasFrame &&
                            (state.phase != VideoPhase.ended ||
                                state.index == args.topics.length - 1))
                          Positioned(
                            right: AppSpacing.sm,
                            bottom: AppSpacing.sm,
                            child: VideoButton(
                              key: fullScreenKey,
                              icon: Icons.fullscreen,
                              label: l10n.guideFullScreen,
                              onPressed: onFullScreen,
                              size: kMinTouchTarget,
                              order: 2,
                            ),
                          ),
                      ],
                    ),
                  ),
                ),
              ],
            );
          },
        ),
      ),
    );
  }
}

/// Offline and error inside the window, which grows to hold them.
class _Failure extends StatelessWidget {
  const _Failure({
    required this.offline,
    required this.stillOffline,
    required this.onRetry,
  });

  final bool offline;
  final bool stillOffline;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    Widget text(String value, TextStyle? style) => Text(
      value,
      textAlign: TextAlign.center,
      style: style?.copyWith(color: theme.colorScheme.onSurface),
    );
    return Padding(
      padding: const EdgeInsets.all(AppSpacing.lg),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        mainAxisAlignment: MainAxisAlignment.center,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: AppSpacing.sm,
        children: [
          ExcludeSemantics(
            child: Icon(
              offline ? Icons.wifi_off : Icons.warning,
              size: AppSpacing.xxxl,
              color: offline
                  ? theme.colorScheme.onSurfaceVariant
                  : theme.colorScheme.error,
            ),
          ),
          // Android reads a live region; VoiceOver is told by the screen.
          Semantics(
            header: true,
            liveRegion: true,
            child: text(
              offline ? l10n.stateOfflineTitle : l10n.stateErrorTitle,
              theme.textTheme.titleLarge,
            ),
          ),
          text(
            offline ? l10n.stateOfflineMessage : l10n.stateErrorMessage,
            theme.textTheme.bodyMedium,
          ),
          Center(
            child: FilledButton(
              onPressed: onRetry,
              child: Text(l10n.stateRetry, textAlign: TextAlign.center),
            ),
          ),
          if (stillOffline)
            Semantics(
              liveRegion: true,
              child: text(l10n.catalogStillOffline, theme.textTheme.bodySmall),
            ),
        ],
      ),
    );
  }
}
