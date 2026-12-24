import 'dart:math';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:lottie/lottie.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/ar_session/domain/ar_screen_state.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_announce.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_controls.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Animation of the old iOS app: a phone moving over the grid.
const arInstructionAsset = 'assets/animations/initialization.json';

const _illustration = 144.0;
const _smallestIllustration = 64.0;
const _icon = 48.0;

/// The card in the middle of the AR screen; one at a time.
enum ArCard {
  startPosition,
  instruction,
  lookAtScannedArea,
  restartOffer,
  slowDown,
  lowLight,
  lowDetail,
  moveSlowly,
  success,
  sceneReady,
}

/// A tracking hint takes the place of the card of the step.
ArCard? arCardOf(ArScreenState state) {
  final setup = state.setup;
  if (setup == null) return null;
  return switch (state.hint) {
    ArTracking.excessiveMotion => ArCard.slowDown,
    ArTracking.insufficientLight => ArCard.lowLight,
    ArTracking.insufficientFeatures => ArCard.lowDetail,
    ArTracking.initializing => ArCard.moveSlowly,
    ArTracking.normal || null => switch (setup) {
      SetupStartPosition() => ArCard.startPosition,
      SetupInstruction() => ArCard.instruction,
      SetupScanning(:final gridHint) => switch (gridHint) {
        GridHint.none => null,
        GridHint.lookAtScannedArea => ArCard.lookAtScannedArea,
        GridHint.offerRestart => ArCard.restartOffer,
      },
      SetupCompleted() => ArCard.success,
      SetupReadyForPlacement() => state.readyNotice ? ArCard.sceneReady : null,
    },
  };
}

/// Touches go through the card, unless its text has to be scrolled.
class ArHintCard extends StatelessWidget {
  const ArHintCard({required this.card, this.quiet = false, super.key});

  final ArCard card;

  /// Not announced again.
  final bool quiet;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final text = switch (card) {
      ArCard.startPosition => l10n.arStartPosition,
      ArCard.instruction => l10n.arInstruction,
      ArCard.lookAtScannedArea => l10n.arLookAtScanned,
      ArCard.restartOffer => l10n.arRestartOffer,
      ArCard.slowDown => l10n.arSlowDown,
      ArCard.lowLight => l10n.arLowLight,
      ArCard.lowDetail => l10n.arLowDetail,
      ArCard.moveSlowly => l10n.arMoveSlowly,
      ArCard.success => l10n.arSuccess,
      ArCard.sceneReady => l10n.arSceneReady,
    };
    final natural = switch (card) {
      ArCard.startPosition || ArCard.instruction => _illustration,
      ArCard.sceneReady => 0.0,
      _ => _icon,
    };
    final style = theme.textTheme.titleMedium!;
    return LayoutBuilder(
      builder: (context, constraints) {
        final large = arLargeFont(context);
        final width = large
            ? constraints.maxWidth - AppSpacing.xxl
            : min(constraints.maxWidth - 2 * AppSpacing.xxxl, 320.0);
        final painter = TextPainter(
          text: TextSpan(text: text, style: style),
          textDirection: Directionality.of(context),
          textScaler: MediaQuery.textScalerOf(context),
        )..layout(maxWidth: width - 2 * AppSpacing.xl);
        final height = painter.height + 2 * AppSpacing.xl;
        painter.dispose();
        // The illustration shrinks first, then goes; then the text scrolls.
        final room = constraints.maxHeight - height - AppSpacing.lg;
        final size = min(natural, room);
        final shown =
            natural > 0 && size >= min(natural, _smallestIllustration);
        return IgnorePointer(
          ignoring: height <= constraints.maxHeight,
          child: ArAnnounced(
            message: text,
            quiet: quiet,
            child: Container(
              width: width,
              decoration: BoxDecoration(
                color: arOverlay(context),
                borderRadius: BorderRadius.circular(AppRadius.lg),
              ),
              child: SingleChildScrollView(
                padding: const EdgeInsets.all(AppSpacing.xl),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    if (shown) ...[
                      ExcludeSemantics(child: _picture(context, size)),
                      const SizedBox(height: AppSpacing.lg),
                    ],
                    Text(text, textAlign: TextAlign.center, style: style),
                  ],
                ),
              ),
            ),
          ),
        );
      },
    );
  }

  Widget _picture(BuildContext context, double size) {
    final theme = Theme.of(context);
    final color = theme.colorScheme.onSurface;
    Widget image(String name, {bool tinted = true}) => Image.asset(
      'assets/images/ar/$name.png',
      width: size,
      height: size,
      color: tinted ? color : null,
    );
    Widget icon(IconData data) => Icon(data, size: size, color: color);
    return switch (card) {
      ArCard.startPosition => image('center_point'),
      // Painted like the other vectors, or its black grid is lost in Dark.
      // With reduced motion the phone stays over the grid.
      ArCard.instruction => ColorFiltered(
        colorFilter: ColorFilter.mode(color, BlendMode.srcIn),
        child: Lottie.asset(
          arInstructionAsset,
          width: size,
          height: size,
          animate: !MediaQuery.disableAnimationsOf(context),
        ),
      ),
      ArCard.lookAtScannedArea => image('reply'),
      ArCard.restartOffer => image('hand'),
      ArCard.slowDown => image('speed'),
      ArCard.lowLight => icon(Icons.lightbulb),
      ArCard.lowDetail => icon(Icons.texture),
      ArCard.moveSlowly => icon(Icons.screen_rotation_alt),
      // Its own colors.
      ArCard.success => image(
        theme.brightness == Brightness.dark ? 'success_dark' : 'success',
        tinted: false,
      ),
      ArCard.sceneReady => const SizedBox.shrink(),
    };
  }
}
