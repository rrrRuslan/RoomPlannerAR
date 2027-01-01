import 'dart:math';
import 'dart:typed_data';

import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_announce.dart';
import 'package:room_planner_ar/features/ar_session/presentation/ar_controls.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The message at the top of the editor (`ar-editor.md`, 4). Touches go
/// through it, unless its text has to be scrolled.
class EditorMessage extends StatelessWidget {
  const EditorMessage({
    required this.text,
    this.spoken,
    this.busy = false,
    super.key,
  });

  final String text;

  /// What a screen reader says instead of [text].
  final String? spoken;
  final bool busy;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final style = theme.textTheme.bodyMedium!;
    final spinner = busy ? 20 + AppSpacing.sm : 0.0;
    return LayoutBuilder(
      builder: (context, constraints) {
        final width = constraints.maxWidth - 2 * AppSpacing.lg;
        final painter = TextPainter(
          text: TextSpan(text: text, style: style),
          textDirection: Directionality.of(context),
          textScaler: MediaQuery.textScalerOf(context),
        )..layout(maxWidth: max(0, width - 2 * AppSpacing.lg));
        final height = painter.height + spinner + 2 * AppSpacing.md;
        painter.dispose();
        return IgnorePointer(
          ignoring: height <= constraints.maxHeight,
          child: ArAnnounced(
            message: spoken ?? text,
            child: Container(
              width: width,
              decoration: BoxDecoration(
                color: arOverlay(context),
                borderRadius: BorderRadius.circular(AppRadius.lg),
              ),
              child: SingleChildScrollView(
                padding: const EdgeInsets.symmetric(
                  horizontal: AppSpacing.lg,
                  vertical: AppSpacing.md,
                ),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  spacing: AppSpacing.sm,
                  children: [
                    if (busy)
                      SizedBox.square(
                        dimension: 20,
                        child: theme.platform == TargetPlatform.iOS
                            ? CupertinoActivityIndicator(
                                radius: 10,
                                color: context.extraColors.textAction,
                              )
                            : CircularProgressIndicator(
                                strokeWidth: 2,
                                color: context.extraColors.textAction,
                              ),
                      ),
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
}

/// Limited tracking for long: the view to return to (`ar-editor.md`, 7).
class RestorePositionCard extends StatelessWidget {
  const RestorePositionCard({this.snapshot, super.key});

  final Uint8List? snapshot;

  @override
  Widget build(BuildContext context) {
    final style = Theme.of(context).textTheme.titleMedium;
    final text = AppLocalizations.of(context).editorReturnToStart;
    final picture = snapshot;
    return LayoutBuilder(
      builder: (context, constraints) => IgnorePointer(
        // With a large font it may have to be scrolled.
        ignoring: !arLargeFont(context),
        child: ArAnnounced(
          message: text,
          child: Container(
            width: arLargeFont(context)
                ? constraints.maxWidth - AppSpacing.xxl
                : min(constraints.maxWidth - 2 * AppSpacing.xxxl, 320),
            decoration: BoxDecoration(
              color: arOverlay(context),
              borderRadius: BorderRadius.circular(AppRadius.lg),
            ),
            child: SingleChildScrollView(
              padding: const EdgeInsets.all(AppSpacing.xl),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                spacing: AppSpacing.lg,
                children: [
                  if (picture != null)
                    ClipRRect(
                      borderRadius: BorderRadius.circular(AppRadius.md),
                      child: ConstrainedBox(
                        constraints: const BoxConstraints(maxHeight: 144),
                        child: Image.memory(
                          picture,
                          fit: BoxFit.contain,
                          gaplessPlayback: true,
                          // A picture that does not decode leaves the text.
                          errorBuilder: (_, _, _) => const SizedBox.shrink(),
                        ),
                      ),
                    ),
                  Text(text, textAlign: TextAlign.center, style: style),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
