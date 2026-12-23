import 'dart:io';

import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Smallest height of a list card (`gallery.md`, 4.1).
const double kGalleryCardMinHeight = 153;

/// Smallest height of a grid tile (4.2).
const double kGalleryTileMinHeight = 211;

/// Height of the fade above the solid scrim; also the least part of the card
/// above the text.
const double _fade = 48;

const double _placeholderSize = 48;

/// A list card: the preview under the name and the date of saving.
class GalleryCard extends StatefulWidget {
  const GalleryCard({
    required this.item,
    required this.date,
    this.onTap,
    this.grid = false,
    this.checking = false,
    super.key,
  });

  final GalleryItem item;

  /// The moment of saving, already formatted for the device.
  final String date;

  /// Null: the card does not open (something else is being opened).
  final VoidCallback? onTap;

  /// The tile of the grid instead of the card of the list.
  final bool grid;

  /// The AR support is still being checked, and the card opens AR.
  final bool checking;

  @override
  State<GalleryCard> createState() => _GalleryCardState();
}

class _GalleryCardState extends State<GalleryCard> {
  /// The preview file is missing or cannot be decoded.
  bool _unreadable = false;

  @override
  void didUpdateWidget(GalleryCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.item.previewPath != widget.item.previewPath) {
      _unreadable = false;
    }
  }

  void _onUnreadable() {
    // Reported while building: the placeholder comes with the next frame.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && !_unreadable) setState(() => _unreadable = true);
    });
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = context.extraColors;
    final item = widget.item;
    final path = item.previewPath;
    final placeholder = path == null || _unreadable;
    return Semantics(
      container: true,
      label: AppLocalizations.of(context)
          .galleryCardLabel(item.name, widget.date),
      excludeSemantics: true,
      button: true,
      onTap: _onTap,
      child: ClipRRect(
        borderRadius: BorderRadius.circular(
          widget.grid ? AppRadius.md : AppRadius.lg,
        ),
        child: widget.grid
            ? _tile(context, placeholder)
            : Stack(
                children: [
                  Positioned.fill(
                    child: ColoredBox(
                      color: theme.colorScheme.surfaceContainerHighest,
                      child: placeholder ? null : _preview(path),
                    ),
                  ),
                  // The part above the text takes what the text leaves of the
                  // smallest height; the card grows with the text.
                  IntrinsicHeight(
                    child: ConstrainedBox(
                      constraints: const BoxConstraints(
                        minHeight: kGalleryCardMinHeight,
                        minWidth: double.infinity,
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Expanded(child: _aboveText(context, placeholder)),
                          ColoredBox(
                            color: colors.imageScrim,
                            child: Padding(
                              padding: const EdgeInsets.all(AppSpacing.lg),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    item.name,
                                    maxLines: 2,
                                    overflow: TextOverflow.ellipsis,
                                    style: theme.textTheme.titleMedium
                                        ?.copyWith(color: colors.onImage),
                                  ),
                                  const SizedBox(height: AppSpacing.xs),
                                  Text(
                                    widget.date,
                                    style: theme.textTheme.bodySmall?.copyWith(
                                      color: colors.onImageSecondary,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  if (widget.checking) _checking(context),
                  Positioned.fill(child: _press(context)),
                ],
              ),
      ),
    );
  }

  /// The preview above the name and the date (`gallery.md`, 4.2).
  Widget _tile(BuildContext context, bool placeholder) {
    final theme = Theme.of(context);
    final item = widget.item;
    final path = item.previewPath;
    return Stack(
      children: [
        ColoredBox(
          color: theme.colorScheme.surfaceContainer,
          child: ConstrainedBox(
            constraints: const BoxConstraints(
              minHeight: kGalleryTileMinHeight,
              minWidth: double.infinity,
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Padding(
                  padding: const EdgeInsets.all(AppSpacing.xxs),
                  child: AspectRatio(
                    aspectRatio: 105 / 101,
                    child: ClipRRect(
                      borderRadius: BorderRadius.circular(AppRadius.sm),
                      child: ColoredBox(
                        color: theme.colorScheme.surfaceContainerHighest,
                        child: placeholder
                            ? Icon(
                                Icons.image,
                                size: _placeholderSize,
                                color: theme.colorScheme.onSurfaceVariant,
                              )
                            : _preview(path!),
                      ),
                    ),
                  ),
                ),
                Padding(
                  padding: const EdgeInsets.all(AppSpacing.sm),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        item.name,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: theme.textTheme.titleMedium,
                      ),
                      const SizedBox(height: AppSpacing.sm),
                      Text(
                        widget.date,
                        style: theme.textTheme.bodySmall?.copyWith(
                          color: theme.colorScheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
        if (widget.checking) _checking(context),
        Positioned.fill(child: _press(context)),
      ],
    );
  }

  /// Progress in the top right corner of the preview.
  Widget _checking(BuildContext context) => Positioned(
    top: AppSpacing.sm,
    right: AppSpacing.sm,
    child: Container(
      width: 40,
      height: 40,
      padding: const EdgeInsets.all(AppSpacing.sm),
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        color: Theme.of(context).colorScheme.scrim,
      ),
      child: CircularProgressIndicator.adaptive(
        strokeWidth: 2,
        valueColor: AlwaysStoppedAnimation(context.extraColors.onImage),
      ),
    ),
  );

  VoidCallback? get _onTap => widget.checking ? null : widget.onTap;

  /// Android answers a press with a ripple, iOS with a flat overlay.
  Widget _press(BuildContext context) {
    // Over the picture the light colour, over the tile the text colour.
    final overlay =
        (widget.grid
                ? Theme.of(context).colorScheme.onSurface
                : context.extraColors.onImage)
            .withValues(alpha: 0.12);
    final ios = Theme.of(context).platform == TargetPlatform.iOS;
    return Material(
      type: MaterialType.transparency,
      child: InkWell(
        onTap: _onTap,
        excludeFromSemantics: true,
        splashFactory: ios ? NoSplash.splashFactory : null,
        splashColor: overlay,
        highlightColor: overlay,
      ),
    );
  }

  /// The fade into the text scrim and, without a preview, the placeholder icon
  /// in the middle of the free part, 8 clear of its top and bottom.
  Widget _aboveText(BuildContext context, bool placeholder) {
    final scrim = context.extraColors.imageScrim;
    return Stack(
      children: [
        // The least height of the part; the icon takes what there is.
        const SizedBox(height: _fade, width: double.infinity),
        Positioned(
          left: 0,
          right: 0,
          bottom: 0,
          height: _fade,
          child: DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                begin: Alignment.topCenter,
                end: Alignment.bottomCenter,
                colors: [scrim.withValues(alpha: 0), scrim],
              ),
            ),
          ),
        ),
        if (placeholder)
          Positioned.fill(
            top: AppSpacing.sm,
            bottom: AppSpacing.sm,
            child: FittedBox(
              fit: BoxFit.scaleDown,
              child: Icon(
                Icons.image,
                size: _placeholderSize,
                color: Theme.of(context).colorScheme.onSurfaceVariant,
              ),
            ),
          ),
      ],
    );
  }

  /// Read when the card is shown and decoded at the width of the card.
  Widget _preview(String path) => LayoutBuilder(
    builder: (context, constraints) => Image.file(
      File(path),
      fit: BoxFit.cover,
      cacheWidth:
          (constraints.maxWidth * MediaQuery.devicePixelRatioOf(context))
              .round(),
      errorBuilder: (context, error, stackTrace) {
        _onUnreadable();
        return const SizedBox.shrink();
      },
    ),
  );
}
