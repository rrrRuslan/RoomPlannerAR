import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/guide/data/guide_video.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_playback.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_args.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_video_controls.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The banner goes 72 below the safe area, under "Close".
const _bannerExtent = 64.0;

/// How far a seek of a screen reader goes.
const _seekStep = Duration(seconds: 5);

/// A route with no transition gesture: Android "Back" and "Close" leave it,
/// and a swipe down on iOS.
PageRoute<void> guideFullScreenRoute(GuidePlayerArgs args) =>
    PageRouteBuilder<void>(
      transitionDuration: const Duration(milliseconds: 150),
      reverseTransitionDuration: const Duration(milliseconds: 150),
      pageBuilder: (context, _, _) => GuideFullScreen(args: args),
      transitionsBuilder: (context, animation, _, child) =>
          FadeTransition(opacity: animation, child: child),
    );

/// The same video on the whole screen (`user-guide.md`, 5.1). It leaves by
/// itself when the video ends or fails.
class GuideFullScreen extends ConsumerStatefulWidget {
  const GuideFullScreen({required this.args, super.key});

  final GuidePlayerArgs args;

  @override
  ConsumerState<GuideFullScreen> createState() => _GuideFullScreenState();
}

class _GuideFullScreenState extends ConsumerState<GuideFullScreen> {
  /// How far the swipe down has taken the screen.
  double _drag = 0;
  bool _closed = false;

  void _close() {
    final route = ModalRoute.of(context);
    if (_closed || route == null) return;
    _closed = true;
    // Not `pop`: something may be above this route.
    route.isCurrent
        ? Navigator.of(context).pop()
        : Navigator.of(context).removeRoute(route);
  }

  void _dragEnd(DragEndDetails details) {
    final far = _drag > MediaQuery.sizeOf(context).height / 4;
    if (far || (details.primaryVelocity ?? 0) > 700) {
      _close();
    } else {
      setState(() => _drag = 0);
    }
  }

  @override
  Widget build(BuildContext context) {
    final provider = guidePlayerProvider(widget.args);
    ref.listen(provider, (previous, next) {
      final left = switch (next.phase) {
        VideoPhase.ended ||
        VideoPhase.offline ||
        VideoPhase.error => previous?.phase != next.phase,
        _ => previous?.index != next.index,
      };
      if (left) _close();
    });
    final state = ref.watch(provider);
    final player = ref.watch(provider.notifier);
    final l10n = AppLocalizations.of(context);
    final video = player.video;
    final ios = Theme.of(context).platform == TargetPlatform.iOS;
    final busy = state.buffering || (video != null && !state.hasFrame);
    final (icon, label, action) = switch (state.phase) {
      VideoPhase.playing => (Icons.pause, l10n.guidePause, player.pause),
      VideoPhase.ended => (Icons.replay, l10n.guideReplay, player.play),
      _ => (Icons.play_arrow, l10n.guidePlay, player.play),
    };
    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: SystemUiOverlayStyle.light,
      child: BannerInsetScope(
        extent: _bannerExtent,
        darkBanner: true,
        child: Semantics(
          container: true,
          explicitChildNodes: true,
          // The escape gesture of VoiceOver.
          onDismiss: _close,
          child: GestureDetector(
            behavior: HitTestBehavior.opaque,
            excludeFromSemantics: true,
            onTap: player.toggleControls,
            onVerticalDragUpdate: ios
                ? (d) => setState(
                    () => _drag = (_drag + d.delta.dy).clamp(0, 10000),
                  )
                : null,
            onVerticalDragEnd: ios ? _dragEnd : null,
            onVerticalDragCancel: ios ? () => setState(() => _drag = 0) : null,
            child: Transform.translate(
              offset: Offset(0, _drag),
              child: Material(
                color: Colors.black,
                child: ControlsPinned(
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
                        if (busy && !visible)
                          const IgnorePointer(child: VideoSpinner()),
                        FadingControls(
                          visible: visible,
                          child: SafeArea(
                            child: Stack(
                              children: [
                                Positioned(
                                  left: AppSpacing.sm,
                                  top: AppSpacing.sm,
                                  child: VideoButton(
                                    icon: Icons.close,
                                    label: l10n.guideClose,
                                    onPressed: _close,
                                    size: kMinTouchTarget,
                                    order: 0,
                                  ),
                                ),
                                Center(
                                  child: busy && state.hasFrame
                                      ? const VideoSpinner(onScrim: true)
                                      : VideoButton(
                                          icon: icon,
                                          label: label,
                                          onPressed: action,
                                          size: 64,
                                          iconSize: 32,
                                          order: 1,
                                        ),
                                ),
                                if (video != null && state.hasFrame)
                                  Positioned(
                                    left: AppSpacing.lg,
                                    right: AppSpacing.lg,
                                    bottom: AppSpacing.lg,
                                    child: _SeekBar(
                                      video: video,
                                      onSeek: player.seek,
                                      onHold: player.holdControls,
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
            ),
          ),
        ),
      ),
    );
  }
}

/// The position: dragged, it shows the new time and seeks when released.
class _SeekBar extends StatefulWidget {
  const _SeekBar({
    required this.video,
    required this.onSeek,
    required this.onHold,
  });

  final GuideVideo video;
  final ValueChanged<Duration> onSeek;
  final ValueChanged<bool> onHold;

  @override
  State<_SeekBar> createState() => _SeekBarState();
}

class _SeekBarState extends State<_SeekBar> {
  /// Where the finger is, in milliseconds.
  double? _dragged;

  static String _time(Duration d) =>
      '${d.inMinutes}:${'${d.inSeconds % 60}'.padLeft(2, '0')}';

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final extra = theme.extension<AppExtraColors>()!;
    final style = theme.textTheme.bodyMedium?.copyWith(
      color: extra.onImage,
      fontFeatures: const [FontFeature.tabularFigures()],
    );
    return ValueListenableBuilder(
      valueListenable: widget.video.status,
      builder: (context, status, _) {
        final total = status.duration;
        final max = total.inMilliseconds.toDouble();
        final at = (_dragged ?? status.position.inMilliseconds.toDouble())
            .clamp(0.0, max);
        final position = Duration(milliseconds: at.round());
        Duration moved(Duration by) {
          final next = position + by;
          if (next < Duration.zero) return Duration.zero;
          return next > total ? total : next;
        }

        String said(Duration d) => l10n.guidePosition(_time(d), _time(total));
        final slider = Semantics(
          container: true,
          slider: true,
          sortKey: const OrdinalSortKey(2),
          label: l10n.guideVideoPosition,
          value: said(position),
          increasedValue: said(moved(_seekStep)),
          decreasedValue: said(moved(-_seekStep)),
          onIncrease: () => widget.onSeek(moved(_seekStep)),
          onDecrease: () => widget.onSeek(moved(-_seekStep)),
          child: ExcludeSemantics(
            child: SliderTheme(
              data: SliderThemeData(
                trackHeight: AppSpacing.xs,
                activeTrackColor: theme.colorScheme.primary,
                inactiveTrackColor: extra.onImage.withValues(alpha: 0.3),
                thumbColor: theme.colorScheme.primary,
                thumbShape: const RoundSliderThumbShape(),
                overlayShape: const RoundSliderOverlayShape(),
              ),
              child: SizedBox(
                height: kMinTouchTarget,
                child: Slider(
                  value: at,
                  max: max <= 0 ? 1 : max,
                  onChangeStart: (value) {
                    widget.onHold(true);
                    setState(() => _dragged = value);
                  },
                  onChanged: (value) {
                    // A key of a keyboard comes without a drag.
                    if (_dragged == null) {
                      widget.onSeek(Duration(milliseconds: value.round()));
                    } else {
                      setState(() => _dragged = value);
                    }
                  },
                  onChangeEnd: (value) {
                    widget.onSeek(Duration(milliseconds: value.round()));
                    widget.onHold(false);
                    setState(() => _dragged = null);
                  },
                ),
              ),
            ),
          ),
        );
        final elapsed = ExcludeSemantics(
          child: Text(_time(position), style: style),
        );
        final length = ExcludeSemantics(
          child: Text(_time(total), style: style),
        );
        return Container(
          padding: const EdgeInsets.all(AppSpacing.md),
          decoration: BoxDecoration(
            color: extra.imageScrim,
            borderRadius: BorderRadius.circular(AppRadius.md),
          ),
          child: fontScaleOf(context) > 1.3
              ? Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    // One under the other when they do not fit in a row.
                    SizedBox(
                      width: double.infinity,
                      child: Wrap(
                        alignment: WrapAlignment.spaceBetween,
                        spacing: AppSpacing.sm,
                        children: [elapsed, length],
                      ),
                    ),
                    slider,
                  ],
                )
              : Row(
                  spacing: AppSpacing.sm,
                  children: [
                    elapsed,
                    Expanded(child: slider),
                    length,
                  ],
                ),
        );
      },
    );
  }
}
