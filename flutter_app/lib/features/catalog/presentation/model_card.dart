import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/catalog/presentation/model_downloads.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// One model (`catalog.md`, 4). It alone listens to the state of its file, so
/// a progress step rebuilds no other card.
class ModelCard extends ConsumerWidget {
  const ModelCard({
    required this.model,
    required this.width,
    required this.onTap,
    this.list = false,
    super.key,
  });

  final CatalogModel model;

  /// Of the picture.
  final double width;
  final VoidCallback onTap;

  /// One column: the picture at the left.
  final bool list;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final status = ref.watch(
      modelDownloadsProvider.select((s) => s.status(model.id)),
    );
    final l10n = AppLocalizations.of(context);
    final scheme = Theme.of(context).colorScheme;
    final formats = ref.watch(deviceFormattingProvider);
    final failed = status is ModelFailed;
    final picture = AspectRatio(
      aspectRatio: 1,
      child: Stack(
        fit: StackFit.expand,
        children: [
          Padding(
            padding: const EdgeInsets.all(6),
            child: CatalogPicture(url: model.previewUrl, width: width - 12),
          ),
          ModelStatusMark(status: status),
        ],
      ),
    );
    final retry = failed
        ? Padding(
            padding: const EdgeInsets.only(bottom: AppSpacing.xs),
            child: Text(
              l10n.catalogTapToRetry,
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.labelMedium,
            ),
          )
        : null;
    final title = TitlePlate(name: model.name);
    return Semantics(
      container: true,
      button: true,
      label: switch (status) {
        ModelNotDownloaded() => l10n.catalogA11yDownloadRequired(model.name),
        ModelDownloading() => l10n.catalogA11yDownloading(model.name),
        ModelFailed() => l10n.catalogA11yFailed(model.name),
        ModelDownloaded() => model.name,
      },
      value: status is ModelDownloading && status.percent < 100
          ? l10n.catalogA11yPercent(formats.formatNumber(status.percent))
          : null,
      onTap: onTap,
      onTapHint: failed ? l10n.catalogA11yRetry : null,
      excludeSemantics: true,
      child: Material(
        color: scheme.surfaceContainerHighest,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppRadius.md),
          side: failed
              ? BorderSide(color: scheme.error, width: 2)
              : BorderSide.none,
        ),
        clipBehavior: Clip.antiAlias,
        child: PressSurface(
          onTap: onTap,
          child: list
              ? ConstrainedBox(
                  constraints: const BoxConstraints(minHeight: 96),
                  child: Row(
                    spacing: AppSpacing.md,
                    children: [
                      SizedBox(width: 96, child: picture),
                      Expanded(
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [title, ?retry],
                        ),
                      ),
                    ],
                  ),
                )
              : Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [picture, title, ?retry],
                ),
        ),
      ),
    );
  }
}

/// What lies over the picture for a state of the file.
class ModelStatusMark extends StatelessWidget {
  const ModelStatusMark({required this.status, super.key});

  final ModelCardStatus status;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    Widget circle(double size, Color color, Widget child) => Container(
      width: size,
      height: size,
      decoration: BoxDecoration(color: color, shape: BoxShape.circle),
      child: Center(child: child),
    );
    final elevated = context.extraColors.surfaceElevated;
    return switch (status) {
      ModelDownloaded() => const SizedBox.shrink(),
      ModelNotDownloaded() => Align(
        alignment: Alignment.topRight,
        child: Padding(
          padding: const EdgeInsets.all(AppSpacing.xs),
          child: circle(
            28,
            elevated,
            Icon(Icons.download, size: 16, color: scheme.onSurface),
          ),
        ),
      ),
      ModelDownloading(:final percent) => Center(
        child: circle(
          48,
          scheme.scrim,
          SizedBox.square(
            dimension: 32,
            child: CircularProgressIndicator(
              strokeWidth: 3,
              // At 100 % the file is still being checked.
              value: percent >= 100 ? null : percent / 100,
              color: scheme.primary,
              backgroundColor: context.extraColors.onImage.withValues(
                alpha: 0.3,
              ),
            ),
          ),
        ),
      ),
      ModelFailed() => Center(
        child: circle(
          48,
          elevated,
          Icon(Icons.refresh, size: 24, color: scheme.error),
        ),
      ),
    };
  }
}
