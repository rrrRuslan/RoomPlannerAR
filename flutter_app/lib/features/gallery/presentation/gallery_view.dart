import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_list.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Pure rendering of a [GalleryState]; no providers, no logic.
class GalleryView extends StatelessWidget {
  const GalleryView({
    required this.state,
    required this.now,
    this.formats,
    this.refreshing = false,
    this.onRetry,
    super.key,
  });

  final GalleryState state;

  /// The current moment: the date groups are relative to it.
  final DateTime now;
  final bool refreshing;
  final VoidCallback? onRetry;

  /// Device formats; `en-001` when not given.
  final DeviceFormats? formats;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final formats = this.formats ?? DeviceFormats();
    return Scaffold(
      appBar: AppBar(
        title: Text(l10n.galleryTitle),
        bottom: refreshing
            ? const PreferredSize(
                preferredSize: Size.fromHeight(4),
                child: LinearProgressIndicator(),
              )
            : null,
      ),
      body: switch (state) {
        GalleryLoading() => const Center(child: CircularProgressIndicator()),
        GalleryEmpty() => Column(
          children: [
            GalleryCounter(count: 0, formats: formats),
            Expanded(
              child: _Message(
                title: l10n.galleryEmptyTitle,
                message: l10n.galleryEmptyMessage,
              ),
            ),
          ],
        ),
        GalleryError() => _Message(
          title: l10n.galleryErrorTitle,
          message: l10n.galleryErrorMessage,
          actionLabel: l10n.galleryRetry,
          onAction: onRetry,
        ),
        GalleryContent(:final items) || GalleryOffline(:final items) =>
          GalleryList(items: items, formats: formats, now: now),
      },
    );
  }
}

class _Message extends StatelessWidget {
  const _Message({
    required this.title,
    required this.message,
    this.actionLabel,
    this.onAction,
  });

  final String title;
  final String message;
  final String? actionLabel;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(title, style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 8),
            Text(message, textAlign: TextAlign.center),
            if (actionLabel != null) ...[
              const SizedBox(height: 16),
              FilledButton(onPressed: onAction, child: Text(actionLabel!)),
            ],
          ],
        ),
      ),
    );
  }
}
