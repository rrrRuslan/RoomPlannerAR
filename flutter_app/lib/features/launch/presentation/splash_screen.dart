import 'dart:async';

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:lottie/lottie.dart';
import 'package:material_ui/material_ui.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

part 'splash_screen.g.dart';

/// Splash animation shipped with the app (Lottie of the old iOS app, 375x812,
/// 60 fps, 359 frames; the technical lead allowed reusing it).
const splashAsset = 'assets/animations/transition.json';

/// Static last frame of the animation (PNG with 2.0x and 3.0x variants).
const splashLastFrameAsset = 'assets/images/splash_last_frame.png';

/// Brand background of the splash, the same in Light and Dark; it also matches
/// the system launch screens (iOS storyboard, Android 12+ splash).
const splashBackground = Color(0xFF000000);

/// Static fallback and reduce-motion hold.
const splashFallbackDuration = Duration(milliseconds: 1500);
const splashReduceMotionDuration = Duration(milliseconds: 2500);
const _reduceMotionFade = Duration(milliseconds: 300);

/// The animation, or `null` when the file cannot be played (the splash then
/// falls back to the static screen without an error for the user).
@Riverpod(keepAlive: true)
Future<LottieComposition?> splashComposition(Ref ref) async {
  try {
    return await AssetLottie(splashAsset).load();
  } on Object {
    return null;
  }
}

/// Loads the animation, then shows [SplashView].
class SplashScreen extends ConsumerWidget {
  const SplashScreen({
    required this.firstLaunch,
    required this.onFinished,
    super.key,
  });

  final bool firstLaunch;

  /// `played` is true when the splash ran to its end (it is false when the
  /// user skipped it).
  final void Function({required bool played}) onFinished;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final composition = ref.watch(splashCompositionProvider);
    return composition.when(
      loading: () => const _SplashBackground(child: SizedBox.expand()),
      error: (_, _) => _view(null),
      data: _view,
    );
  }

  Widget _view(LottieComposition? composition) => SplashView(
    composition: composition,
    firstLaunch: firstLaunch,
    onFinished: onFinished,
  );
}

class _SplashBackground extends StatelessWidget {
  const _SplashBackground({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: SystemUiOverlayStyle.light,
      child: ColoredBox(color: splashBackground, child: child),
    );
  }
}

/// Splash rules (spec `app-launch`, "Branded splash on cold start"):
/// - first launch: the full animation, taps are ignored;
/// - repeat launch: a tap anywhere skips it;
/// - reduce motion: the last frame for 2.5 s instead of the animation, with
///   the same tap rules;
/// - no animation: the static last frame for 1.5 s.
class SplashView extends StatefulWidget {
  const SplashView({
    required this.composition,
    required this.firstLaunch,
    required this.onFinished,
    super.key,
  });

  final LottieComposition? composition;
  final bool firstLaunch;
  final void Function({required bool played}) onFinished;

  @override
  State<SplashView> createState() => _SplashViewState();
}

class _SplashViewState extends State<SplashView> with TickerProviderStateMixin {
  AnimationController? _controller;
  Timer? _timer;
  bool _started = false;
  bool _finished = false;
  late final bool _reduceMotion;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_started) return;
    _started = true;
    _reduceMotion = MediaQuery.disableAnimationsOf(context);
    final composition = widget.composition;
    if (_reduceMotion) {
      _controller =
          AnimationController(
              vsync: this,
              duration: splashReduceMotionDuration,
              // The default shortens the controller to 5% when the system asks
              // for reduced motion; the hold must last the full 2.5 s.
              animationBehavior: AnimationBehavior.preserve,
            )
            ..addStatusListener(_onStatus)
            ..forward();
    } else if (composition != null) {
      _controller =
          AnimationController(vsync: this, duration: composition.duration)
            ..addStatusListener(_onStatus)
            ..forward();
    } else {
      _timer = Timer(splashFallbackDuration, () => _finish(played: true));
    }
  }

  void _onStatus(AnimationStatus status) {
    if (status == AnimationStatus.completed) _finish(played: true);
  }

  void _finish({required bool played}) {
    if (_finished || !mounted) return;
    _finished = true;
    _timer?.cancel();
    _controller?.stop();
    widget.onFinished(played: played);
  }

  /// First launch: no skipping at all.
  void _skip() {
    if (!widget.firstLaunch) _finish(played: false);
  }

  @override
  void dispose() {
    _timer?.cancel();
    _controller?.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final skippable = !widget.firstLaunch;
    // One element for the screen reader; the animation is not announced. The
    // tap action ("Skip") exists only where skipping is possible.
    return Semantics(
      container: true,
      label: l10n.appTitle,
      onTap: skippable ? _skip : null,
      onTapHint: skippable ? l10n.splashSkip : null,
      child: _SplashBackground(
        child: ExcludeSemantics(
          child: GestureDetector(
            behavior: HitTestBehavior.opaque,
            onTap: _skip,
            child: SizedBox.expand(child: _content()),
          ),
        ),
      ),
    );
  }

  Widget _content() {
    final composition = widget.composition;
    if (_reduceMotion || composition == null) {
      const frame = _LastFrame();
      final controller = _controller;
      if (!_reduceMotion || controller == null) return frame;
      // fade 300 ms, hold, fade 300 ms: 2.5 s in total.
      final fadeShare =
          _reduceMotionFade.inMilliseconds /
          splashReduceMotionDuration.inMilliseconds;
      return AnimatedBuilder(
        animation: controller,
        builder: (context, child) {
          final t = controller.value;
          final opacity = t < fadeShare
              ? t / fadeShare
              : t > 1 - fadeShare
              ? (1 - t) / fadeShare
              : 1.0;
          return Opacity(opacity: opacity.clamp(0.0, 1.0), child: child);
        },
        child: frame,
      );
    }
    return Lottie(
      composition: composition,
      controller: _controller,
      fit: BoxFit.contain,
      alignment: Alignment.center,
    );
  }
}

/// The last frame of the animation (name and tagline) as a static picture
/// that does not depend on Lottie: it is used for the reduce-motion hold and
/// when the animation file cannot be played, so both look the same. Rendered
/// from `transition.json` by `tool/render_splash_frame.dart` (1x, 2x, 3x).
class _LastFrame extends StatelessWidget {
  const _LastFrame();

  @override
  Widget build(BuildContext context) => Image.asset(
    splashLastFrameAsset,
    fit: BoxFit.contain,
    alignment: Alignment.center,
    gaplessPlayback: true,
    excludeFromSemantics: true,
  );
}
