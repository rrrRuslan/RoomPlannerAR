import 'dart:async';

import 'package:flutter/semantics.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_image_store.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_view.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_snackbar.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

part 'catalog_ui.g.dart';

/// Said to a screen reader without moving its focus.
void catalogAnnounce(BuildContext context, String message) {
  unawaited(
    SemanticsService.sendAnnouncement(
      View.of(context),
      message,
      Directionality.of(context),
    ),
  );
}

/// The one message of a catalog screen (`catalog.md`, 1.4): as in the gallery.
void showCatalogMessage(
  BuildContext context,
  GlobalKey<ScaffoldMessengerState> messenger,
  String message,
) {
  messenger.currentState
    ?..removeCurrentSnackBar()
    ..showSnackBar(gallerySnackBar(context, message: message));
  // A live region says nothing on iOS.
  if (announcesExplicitly(Theme.of(context).platform)) {
    catalogAnnounce(context, message);
  }
}

/// Moves a screen reader to [key] once the screen shows it.
void focusSemantics(GlobalKey key) {
  WidgetsBinding.instance
    ..addPostFrameCallback((_) {
      key.currentContext?.findRenderObject()?.sendSemanticsEvent(
        const FocusSemanticEvent(),
      );
    })
    ..scheduleFrame();
}

/// Columns of both grids (`catalog.md`, 2.3); 1 is the list layout.
int catalogColumns(BuildContext context, double width) {
  final scale = MediaQuery.textScalerOf(context).scale(100) / 100;
  if (scale > 1.6) return 1;
  return scale > 1.3 || width < 340 ? 2 : 3;
}

/// The top bar, the optional row pinned under it and the content; publishes
/// where the connection banner goes (`catalog.md`, 1.3).
class CatalogPage extends StatefulWidget {
  const CatalogPage({
    required this.title,
    required this.messengerKey,
    required this.body,
    this.action,
    this.pinned,
    super.key,
  });

  final String title;
  final GlobalKey<ScaffoldMessengerState> messengerKey;
  final Widget body;

  /// At the right of the bar.
  final Widget? action;
  final Widget? pinned;

  @override
  State<CatalogPage> createState() => _CatalogPageState();
}

class _CatalogPageState extends State<CatalogPage> {
  final _top = GlobalKey();
  double _extent = 57;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final ios = theme.platform == TargetPlatform.iOS;
    final safeTop = MediaQuery.paddingOf(context).top;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final box = _top.currentContext?.findRenderObject();
      if (!mounted || box is! RenderBox) return;
      final extent = box.size.height - safeTop;
      if (extent != _extent) setState(() => _extent = extent);
    });
    final back = _Back(ios: ios);
    final title = Semantics(
      header: true,
      child: Text(
        widget.title,
        textAlign: ios ? TextAlign.center : TextAlign.start,
        style: theme.textTheme.titleLarge,
      ),
    );
    return BannerInsetScope(
      extent: _extent,
      child: GalleryMessenger(
        messengerKey: widget.messengerKey,
        child: Scaffold(
          body: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Column(
                key: _top,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  SafeArea(
                    bottom: false,
                    child: ConstrainedBox(
                      constraints: const BoxConstraints(minHeight: 56),
                      child: Row(
                        children: [
                          back,
                          Expanded(
                            child: Padding(
                              padding: const EdgeInsets.symmetric(
                                horizontal: AppSpacing.sm,
                              ),
                              child: title,
                            ),
                          ),
                          if (ios)
                            // As wide as "Back", so the title is centred.
                            Stack(
                              alignment: Alignment.centerRight,
                              children: [
                                Visibility(
                                  visible: false,
                                  maintainSize: true,
                                  maintainAnimation: true,
                                  maintainState: true,
                                  child: back,
                                ),
                                ?widget.action,
                              ],
                            )
                          else
                            ?widget.action,
                        ],
                      ),
                    ),
                  ),
                  Divider(
                    height: 1,
                    thickness: 1,
                    color: theme.colorScheme.outline,
                  ),
                  ?widget.pinned,
                ],
              ),
              Expanded(
                child: MediaQuery.removePadding(
                  context: context,
                  removeTop: true,
                  child: widget.body,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Back extends StatelessWidget {
  const _Back({required this.ios});

  final bool ios;

  @override
  Widget build(BuildContext context) {
    final label = AppLocalizations.of(context).catalogBack;
    final color = context.extraColors.textAction;
    void back() => unawaited(Navigator.of(context).maybePop());
    if (!ios) {
      return IconButton(
        onPressed: back,
        tooltip: label,
        color: color,
        icon: const Icon(Icons.arrow_back, size: 24),
      );
    }
    return TextButton(
      onPressed: back,
      style: TextButton.styleFrom(
        foregroundColor: color,
        minimumSize: const Size(kMinTouchTarget, kMinTouchTarget),
        padding: const EdgeInsets.symmetric(horizontal: AppSpacing.sm),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          const ExcludeSemantics(child: Icon(Icons.chevron_left, size: 24)),
          Text(
            label,
            style: Theme.of(context).textTheme.bodyLarge
                ?.copyWith(color: color),
          ),
        ],
      ),
    );
  }
}

/// Fades between full and half while [active], unless less motion is asked for.
class Pulse extends StatefulWidget {
  const Pulse({required this.child, this.active = true, super.key});

  final Widget child;
  final bool active;

  @override
  State<Pulse> createState() => _PulseState();
}

class _PulseState extends State<Pulse> with SingleTickerProviderStateMixin {
  late final _controller = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 600),
  );
  late final _opacity = Tween<double>(begin: 1, end: 0.5).animate(_controller);

  void _sync() {
    if (!widget.active || MediaQuery.disableAnimationsOf(context)) {
      _controller
        ..stop()
        ..value = 0;
    } else if (!_controller.isAnimating) {
      _controller.repeat(reverse: true);
    }
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _sync();
  }

  @override
  void didUpdateWidget(Pulse oldWidget) {
    super.didUpdateWidget(oldWidget);
    _sync();
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) =>
      FadeTransition(opacity: _opacity, child: widget.child);
}

/// Pictures that could not be decoded: each is loaded again only once.
@Riverpod(keepAlive: true)
Set<Uri> brokenPictures(Ref ref) => {};

/// A picture of the catalog, decoded for [width]. Decorative.
class CatalogPicture extends ConsumerWidget {
  const CatalogPicture({
    required this.url,
    required this.width,
    this.fit = BoxFit.contain,
    this.tint,
    this.placeholder = true,
    super.key,
  });

  final Uri? url;
  final double width;
  final BoxFit fit;
  final Color? tint;

  /// Icons have none: they are just not there yet.
  final bool placeholder;

  Widget _placeholder(BuildContext context, {bool loading = false}) {
    if (!placeholder) return const SizedBox.shrink();
    return Pulse(
      active: loading,
      child: Center(
        child: Icon(
          Icons.image,
          size: AppSpacing.xxl,
          color: Theme.of(context).colorScheme.onSurfaceVariant,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final url = this.url;
    if (url == null) return _placeholder(context);
    final picture = ref.watch(catalogImageProvider(url));
    final file = picture.value;
    if (file == null) {
      return _placeholder(context, loading: picture.isLoading);
    }
    return Image.file(
      file,
      fit: fit,
      color: tint,
      width: double.infinity,
      height: double.infinity,
      cacheWidth: (width * MediaQuery.devicePixelRatioOf(context)).round(),
      excludeFromSemantics: true,
      gaplessPlayback: true,
      errorBuilder: (context, _, _) {
        if (ref.read(brokenPicturesProvider).add(url)) {
          _reload(ProviderScope.containerOf(context), url);
        }
        return _placeholder(context);
      },
    );
  }

  static void _reload(ProviderContainer container, Uri url) {
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      try {
        final store = await container.read(catalogImageStoreProvider.future);
        await store.discard(url);
        container.invalidate(catalogImageProvider(url));
      } on Object catch (error) {
        // The placeholder stays.
        debugPrint('catalog picture: ${error.runtimeType}');
      }
    });
  }
}

/// The name of a category or a model under its picture.
class TitlePlate extends StatelessWidget {
  const TitlePlate({required this.name, this.note, super.key});

  final String name;
  final String? note;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Padding(
      padding: const EdgeInsets.all(AppSpacing.xs),
      child: DecoratedBox(
        decoration: BoxDecoration(
          color: context.extraColors.selectedTint,
          borderRadius: BorderRadius.circular(AppRadius.sm),
        ),
        child: Padding(
          padding: const EdgeInsets.all(AppSpacing.xs),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(
                name,
                textAlign: TextAlign.center,
                style: theme.textTheme.titleSmall,
              ),
              if (note != null)
                Text(
                  note!,
                  textAlign: TextAlign.center,
                  style: theme.textTheme.labelMedium,
                ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Ripple on Android, a 12% overlay on iOS.
class PressSurface extends StatelessWidget {
  const PressSurface({required this.onTap, required this.child, super.key});

  final VoidCallback? onTap;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final ios = theme.platform == TargetPlatform.iOS;
    final overlay = theme.colorScheme.onSurface.withValues(alpha: 0.12);
    return InkWell(
      onTap: onTap,
      excludeFromSemantics: true,
      splashFactory: ios ? NoSplash.splashFactory : null,
      highlightColor: ios ? overlay : null,
      child: child,
    );
  }
}

/// Rows of equal height, built as they are scrolled to.
class CatalogGrid extends StatelessWidget {
  const CatalogGrid({
    required this.count,
    required this.columns,
    required this.gap,
    required this.itemBuilder,
    super.key,
  });

  final int count;
  final int columns;
  final double gap;
  final Widget Function(BuildContext context, int index) itemBuilder;

  @override
  Widget build(BuildContext context) => SliverList.separated(
    itemCount: (count + columns - 1) ~/ columns,
    separatorBuilder: (_, _) => SizedBox(height: gap),
    itemBuilder: (context, row) => IntrinsicHeight(
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: gap,
        children: [
          for (var i = row * columns; i < (row + 1) * columns; i++)
            Expanded(
              child: i < count
                  ? itemBuilder(context, i)
                  : const SizedBox.shrink(),
            ),
        ],
      ),
    ),
  );
}
