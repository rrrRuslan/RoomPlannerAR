import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_playback.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_args.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_video_window.dart';
import 'package:room_planner_ar/features/launch/presentation/one_time_layout.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The intro video (`onboarding-and-consent.md`, 5): the player of the guide
/// with one topic and no full screen, and "Skip" in every state.
class IntroVideoStep extends ConsumerWidget {
  const IntroVideoStep({required this.args, required this.onSkip, super.key});

  /// One topic.
  final GuidePlayerArgs args;
  final VoidCallback onSkip;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final provider = guidePlayerProvider(args);
    ref.listen(
      provider,
      (previous, next) =>
          announceVideoFailure(context, previous?.phase, next.phase),
    );
    final ended = ref.watch(
      provider.select((s) => s.phase == VideoPhase.ended),
    );
    final title = args.topics.single.title;
    final room = MediaQuery.sizeOf(context).width - AppSpacing.lg * 2;
    final skipStyle = theme.textTheme.titleMedium;
    return BannerInsetScope(
      extent: 0,
      darkBanner: true,
      child: Scaffold(
        body: SafeArea(
          child: Padding(
            padding: const EdgeInsets.all(AppSpacing.lg),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: AppSpacing.lg,
              children: [
                Expanded(
                  // With a large font the window and the title scroll, "Skip"
                  // stays.
                  child: CustomScrollView(
                    slivers: [
                      SliverFillRemaining(
                        hasScrollBody: false,
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          spacing: AppSpacing.lg,
                          children: [
                            Expanded(
                              child: GuideVideoWindow(
                                args: args,
                                title: title,
                                current: true,
                              ),
                            ),
                            // Read before the window above it.
                            OneTimeTitle(
                              title,
                              style: theme.textTheme.titleLarge,
                              room: room,
                              sortKey: const OrdinalSortKey(0),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
                Semantics(
                  sortKey: const OrdinalSortKey(3),
                  child: OneTimeButton(
                    action: OneTimeAction(
                      l10n.onboardingSkip,
                      onSkip,
                      primary: ended,
                    ),
                    scaler: wordFitScaler(context, [
                      (l10n.onboardingSkip, skipStyle),
                    ], room - AppSpacing.xl * 2),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
