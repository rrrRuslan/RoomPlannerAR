import 'package:flutter/semantics.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_controller.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Pure rendering of one connection banner ([BannerKind.lost] or
/// [BannerKind.restored]); see `docs/design/screens/connectivity-banners.md`.
///
/// Not interactive (touches pass through) and not focusable. On Android the
/// node is a polite live region, so TalkBack reads it without moving focus; on
/// iOS the overlay posts a VoiceOver announcement instead (see
/// `ConnectivityBannerOverlay`).
class ConnectivityBannerView extends StatelessWidget {
  const ConnectivityBannerView({
    required this.kind,
    required this.liveRegion,
    super.key,
  });

  final BannerKind kind;

  /// Mark the node as a live region (Android).
  final bool liveRegion;

  static String textFor(BannerKind kind, AppLocalizations l10n) =>
      kind == BannerKind.lost
      ? l10n.connectionLostBanner
      : l10n.connectionRestoredBanner;

  @override
  Widget build(BuildContext context) {
    assert(kind != BannerKind.none);
    final theme = Theme.of(context);
    final extra = context.extraColors;
    final lost = kind == BannerKind.lost;
    final accent = lost ? theme.colorScheme.error : extra.success;
    final text = textFor(kind, AppLocalizations.of(context));

    return Material(
      type: MaterialType.transparency,
      child: IgnorePointer(
        child: Semantics(
          container: true,
          liveRegion: liveRegion,
          label: text,
          excludeSemantics: true,
          child: DecoratedBox(
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(AppRadius.lg),
              boxShadow: AppElevation.floating,
            ),
            child: ClipRRect(
              borderRadius: BorderRadius.circular(AppRadius.lg),
              child: ColoredBox(
                color: extra.surfaceElevated,
                child: ColoredBox(
                  color: extra.glass,
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(
                      minHeight: kMinTouchTarget,
                    ),
                    child: IntrinsicHeight(
                      child: Row(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          ColoredBox(
                            color: accent,
                            child: const SizedBox(width: AppSpacing.xs),
                          ),
                          const SizedBox(width: AppSpacing.lg),
                          Align(
                            child: Icon(
                              lost ? Icons.wifi_off : Icons.check_circle,
                              size: 24,
                              color: accent,
                            ),
                          ),
                          const SizedBox(width: AppSpacing.md),
                          Expanded(
                            child: Padding(
                              padding: const EdgeInsets.symmetric(
                                vertical: AppSpacing.md,
                              ),
                              child: Align(
                                alignment: AlignmentDirectional.centerStart,
                                child: Text(
                                  text,
                                  style: theme.textTheme.labelLarge?.copyWith(
                                    color: theme.colorScheme.onSurface,
                                  ),
                                ),
                              ),
                            ),
                          ),
                          const SizedBox(width: AppSpacing.lg),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// Whether the platform needs an explicit announcement instead of a live
/// region.
bool announcesExplicitly(TargetPlatform platform) =>
    platform == TargetPlatform.iOS;

/// Posts the VoiceOver announcement (iOS) without touching focus.
Future<void> announceBanner(BuildContext context, BannerKind kind) async {
  final view = View.of(context);
  final direction = Directionality.of(context);
  final message = ConnectivityBannerView.textFor(
    kind,
    AppLocalizations.of(context),
  );
  await SemanticsService.sendAnnouncement(view, message, direction);
}
