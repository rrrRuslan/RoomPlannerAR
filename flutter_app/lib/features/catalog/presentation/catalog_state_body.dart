import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_controller.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The catalog without data: loading, offline, error or empty.
class CatalogStateBody extends ConsumerStatefulWidget {
  const CatalogStateBody({required this.state, super.key});

  final CatalogState state;

  @override
  ConsumerState<CatalogStateBody> createState() => _CatalogStateBodyState();
}

class _CatalogStateBodyState extends ConsumerState<CatalogStateBody> {
  /// "Retry" was pressed with no connection.
  bool _stillOffline = false;

  void _retry() {
    final started = ref.read(catalogRetryProvider)();
    setState(() => _stillOffline = !started);
    // Android reads the hint itself: it is a live region.
    if (!started && announcesExplicitly(Theme.of(context).platform)) {
      catalogAnnounce(
        context,
        AppLocalizations.of(context).catalogStillOffline,
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    ref.listen(isOnlineProvider, (_, next) {
      if (next.value == true) setState(() => _stillOffline = false);
    });
    switch (widget.state) {
      case CatalogLoading():
        return const CatalogSkeleton();
      case CatalogOffline():
        final offline = StateView.offline(context, onRetry: _retry);
        return StateView(
          icon: offline.icon,
          iconColor: offline.iconColor,
          title: offline.title,
          message: offline.message,
          primaryLabel: offline.primaryLabel,
          onPrimary: _retry,
          hint: _stillOffline ? l10n.catalogStillOffline : null,
        );
      case CatalogError():
        return StateView.error(context, onRetry: _retry);
      case CatalogEmpty() || CatalogContent():
        return StateView(
          icon: Icons.weekend,
          iconColor: Theme.of(context).colorScheme.onSurfaceVariant,
          title: l10n.catalogEmptyTitle,
          message: l10n.catalogEmptyHint,
        );
    }
  }
}

/// The shapes of three room cards and two rows of categories (`catalog.md`,
/// 6.1).
class CatalogSkeleton extends StatelessWidget {
  const CatalogSkeleton({super.key});

  @override
  Widget build(BuildContext context) {
    final color = Theme.of(context).colorScheme.surfaceContainer;
    Widget shape(double radius, {double? width, double? height}) => Container(
      width: width,
      height: height,
      decoration: BoxDecoration(
        color: color,
        borderRadius: BorderRadius.circular(radius),
      ),
    );
    return Semantics(
      container: true,
      label: AppLocalizations.of(context).launchLoading,
      child: Pulse(
        child: ListView(
          physics: const NeverScrollableScrollPhysics(),
          padding: const EdgeInsets.all(AppSpacing.lg),
          children: [
            SizedBox(
              height: 160,
              child: OverflowBox(
                alignment: Alignment.centerLeft,
                maxWidth: double.infinity,
                child: Row(
                  spacing: AppSpacing.sm,
                  children: [
                    for (var i = 0; i < 3; i++)
                      shape(AppRadius.lg, width: 144, height: 160),
                  ],
                ),
              ),
            ),
            for (var row = 0; row < 2; row++)
              Padding(
                padding: const EdgeInsets.only(top: AppSpacing.lg),
                child: Row(
                  spacing: AppSpacing.lg,
                  children: [
                    for (var i = 0; i < 3; i++)
                      Expanded(
                        child: Column(
                          children: [
                            AspectRatio(
                              aspectRatio: 5 / 4,
                              child: shape(AppRadius.md),
                            ),
                            SizedBox(height: 28, child: shape(AppRadius.md)),
                          ],
                        ),
                      ),
                  ],
                ),
              ),
          ],
        ),
      ),
    );
  }
}
