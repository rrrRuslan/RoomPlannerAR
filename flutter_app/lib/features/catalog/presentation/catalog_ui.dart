import 'dart:async';

import 'package:flutter/rendering.dart';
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

/// Moves a screen reader to [key] when the route of [context] has come in: in
/// its first frame a pushed route has no semantics to move to.
void focusWhenEntered(BuildContext context, GlobalKey key) {
  WidgetsBinding.instance
    ..addPostFrameCallback((_) {
      if (!context.mounted) return;
      final entering = ModalRoute.of(context)?.animation;
      if (entering == null || entering.isCompleted) return focusSemantics(key);
      void changed(AnimationStatus status) {
        if (!status.isCompleted) return;
        entering.removeStatusListener(changed);
        focusSemantics(key);
      }

      entering.addStatusListener(changed);
    })
    ..scheduleFrame();
}

/// How much the system enlarges text. Measured at a small size: the scaling
/// of Android 14 is not linear and barely grows 100 sp.
double fontScaleOf(BuildContext context) =>
    MediaQuery.textScalerOf(context).scale(10) / 10;

/// The widths [text] needs as a `Text` draws it: `word` without breaking a
/// word, `line` without breaking at all.
({double word, double line}) textWidths(
  BuildContext context,
  String text,
  TextStyle? style, {
  TextScaler? scaler,
}) {
  var applied = DefaultTextStyle.of(context).style.merge(style);
  if (MediaQuery.boldTextOf(context)) {
    applied = applied.copyWith(fontWeight: FontWeight.bold);
  }
  final painter = TextPainter(
    text: TextSpan(text: text, style: applied),
    textDirection: Directionality.of(context),
    textScaler: scaler ?? MediaQuery.textScalerOf(context),
    locale: Localizations.maybeLocaleOf(context),
  )..layout();
  final widths = (
    word: painter.minIntrinsicWidth,
    line: painter.maxIntrinsicWidth,
  );
  painter.dispose();
  return widths;
}

/// The system scaling made smaller by [factor], also where it is not linear.
@immutable
class _Shrunk extends TextScaler {
  const _Shrunk(this.system, this.factor);

  final TextScaler system;
  final double factor;

  @override
  double scale(double fontSize) => system.scale(fontSize) * factor;

  @override
  // ignore: deprecated_member_use, the base class still declares it.
  double get textScaleFactor => system.textScaleFactor * factor;

  @override
  bool operator ==(Object other) =>
      other is _Shrunk && other.system == system && other.factor == factor;

  @override
  int get hashCode => Object.hash(system, factor);
}

/// Columns of both grids (`catalog.md`, 2.3); 1 is the list layout.
int catalogColumns(BuildContext context, double width) {
  final scale = fontScaleOf(context);
  if (scale > 1.6) return 1;
  return scale >= 1.2 || width < 340 ? 2 : 3;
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
    this.darkBanner = false,
    this.avoidBanner = false,
    this.focusTitle = false,
    super.key,
  });

  /// The content moves under the connection banner instead of being covered.
  final bool avoidBanner;

  /// A screen reader starts on the title.
  final bool focusTitle;

  /// A screen with video: the connection banner is dark in both themes.
  final bool darkBanner;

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
  double _extent = 57;
  final _title = GlobalKey();

  @override
  void initState() {
    super.initState();
    if (widget.focusTitle) focusWhenEntered(context, _title);
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final ios = theme.platform == TargetPlatform.iOS;
    final back = Semantics(
      sortKey: const OrdinalSortKey(0),
      child: _Back(ios: ios),
    );
    final action = widget.action == null
        ? null
        : Semantics(sortKey: const OrdinalSortKey(2), child: widget.action);
    final title = Semantics(
      key: _title,
      header: true,
      sortKey: const OrdinalSortKey(1),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: AppSpacing.sm),
        child: Text(
          widget.title,
          textAlign: ios ? TextAlign.center : TextAlign.start,
          style: theme.textTheme.titleLarge,
        ),
      ),
    );
    return BannerInsetScope(
      extent: _extent,
      darkBanner: widget.darkBanner,
      child: GalleryMessenger(
        messengerKey: widget.messengerKey,
        child: Scaffold(
          body: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              // The height follows the font, the chips and the title: the
              // banner has to follow it.
              _SizeReporter(
                onSize: (size) {
                  final extent =
                      size.height - MediaQuery.paddingOf(context).top;
                  if (extent != _extent) setState(() => _extent = extent);
                },
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    SafeArea(
                      bottom: false,
                      child: ConstrainedBox(
                        constraints: const BoxConstraints(minHeight: 56),
                        child: LayoutBuilder(
                          builder: (context, constraints) => _bar(
                            context,
                            constraints.maxWidth,
                            ios: ios,
                            back: back,
                            title: title,
                            action: action,
                          ),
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
              ),
              Expanded(
                child: MediaQuery.removePadding(
                  context: context,
                  removeTop: true,
                  child: widget.avoidBanner
                      ? _UnderBanner(extent: _extent, child: widget.body)
                      : widget.body,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  /// One row; when a word of the title would not fit beside the controls, the
  /// title gets a row of its own under them.
  Widget _bar(
    BuildContext context,
    double width, {
    required bool ios,
    required Widget back,
    required Widget title,
    required Widget? action,
  }) {
    final theme = Theme.of(context);
    final scaler = MediaQuery.textScalerOf(context);
    double measure(String text, TextStyle? style) {
      final painter = TextPainter(
        text: TextSpan(text: text, style: style),
        textDirection: Directionality.of(context),
        textScaler: scaler,
      )..layout();
      final result = painter.width;
      painter.dispose();
      return result;
    }

    final actionWidth = action == null ? 0.0 : kMinTouchTarget;
    // Padding, the chevron and the word.
    final backWidth = ios
        ? AppSpacing.sm * 2 +
              24 +
              measure(
                AppLocalizations.of(context).catalogBack,
                theme.textTheme.bodyLarge,
              )
        : kMinTouchTarget;
    final sides = ios
        ? 2 * (backWidth > actionWidth ? backWidth : actionWidth)
        : backWidth + actionWidth;
    final free = width - sides - AppSpacing.sm * 2;
    final fits = widget.title
        .split(' ')
        .every((w) => measure(w, theme.textTheme.titleLarge) <= free);
    if (!fits) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(children: [back, const Spacer(), ?action]),
          Padding(
            padding: const EdgeInsets.fromLTRB(
              AppSpacing.sm,
              0,
              AppSpacing.sm,
              AppSpacing.sm,
            ),
            child: title,
          ),
        ],
      );
    }
    return Row(
      children: [
        back,
        Expanded(child: title),
        if (ios)
          // As wide as "Back", so the title is centred.
          Stack(
            alignment: Alignment.centerRight,
            children: [
              ExcludeSemantics(
                child: Visibility(
                  visible: false,
                  maintainSize: true,
                  maintainAnimation: true,
                  maintainState: true,
                  child: _Back(ios: ios),
                ),
              ),
              ?action,
            ],
          )
        else
          ?action,
      ],
    );
  }
}

/// Keeps [child], which starts [extent] below the top inset, under the banner.
class _UnderBanner extends ConsumerWidget {
  const _UnderBanner({required this.extent, required this.child});

  final double extent;
  final Widget child;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final banner = ref.watch(bannerBottomProvider);
    // The inset is the screen's: the body below the bar has none.
    final top = MediaQueryData.fromView(View.of(context)).padding.top + extent;
    final overlap = banner > top ? banner - top : 0.0;
    return AnimatedPadding(
      duration: MediaQuery.disableAnimationsOf(context)
          ? Duration.zero
          : const Duration(milliseconds: 200),
      curve: Curves.easeOut,
      padding: EdgeInsets.only(top: overlap),
      child: child,
    );
  }
}

/// Tells the size of [child] after every change of it.
class _SizeReporter extends SingleChildRenderObjectWidget {
  const _SizeReporter({required this.onSize, required super.child});

  final ValueChanged<Size> onSize;

  @override
  RenderObject createRenderObject(BuildContext context) =>
      _RenderSizeReporter(onSize);

  @override
  void updateRenderObject(
    BuildContext context,
    _RenderSizeReporter renderObject,
  ) => renderObject.onSize = onSize;
}

class _RenderSizeReporter extends RenderProxyBox {
  _RenderSizeReporter(this.onSize);

  ValueChanged<Size> onSize;
  Size? _told;

  @override
  void performLayout() {
    super.performLayout();
    if (size == _told) return;
    final now = _told = size;
    // Nothing may be rebuilt during layout.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (attached) onSize(now);
    });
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

/// Pictures that could not be decoded: each is loaded again only once. The
/// state counts the copies, so that the image of the next one is made anew:
/// its path, and so its cache key, is the same.
@Riverpod(keepAlive: true)
class PictureCopies extends _$PictureCopies {
  final _tried = <Uri>{};

  @override
  Map<Uri, int> build() => const {};

  /// Whether this is the first failure of [url].
  bool claim(Uri url) => _tried.add(url);

  void next(Uri url) => state = {...state, url: (state[url] ?? 0) + 1};
}

/// A picture of the catalog, decoded for [width]. Decorative.
class CatalogPicture extends ConsumerWidget {
  const CatalogPicture({
    required this.url,
    required this.width,
    this.fit = BoxFit.contain,
    this.tint,
    this.placeholder = true,
    this.fadeIn = Duration.zero,
    this.guideIcon = false,
    super.key,
  });

  final Uri? url;
  final double width;
  final BoxFit fit;
  final Color? tint;

  /// Icons have none: they are just not there yet.
  final bool placeholder;

  /// How long a picture that was not there at once takes to appear.
  final Duration fadeIn;

  /// An icon of the guide, which has its own store.
  final bool guideIcon;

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
    final source = guideIcon
        ? guideIconProvider(url)
        : catalogImageProvider(url);
    final picture = ref.watch(source);
    final copy = ref.watch(pictureCopiesProvider.select((m) => m[url] ?? 0));
    final file = picture.value;
    // While it loads again the old copy is not shown: the image of the same
    // path would be kept instead of being decoded anew.
    if (file == null || picture.isLoading) {
      return _placeholder(context, loading: picture.isLoading);
    }
    final provider = ResizeImage(
      FileImage(file),
      width: (width * MediaQuery.devicePixelRatioOf(context)).round(),
    );
    return Image(
      key: ValueKey(copy),
      image: provider,
      fit: fit,
      color: tint,
      width: double.infinity,
      height: double.infinity,
      excludeFromSemantics: true,
      gaplessPlayback: true,
      frameBuilder: fadeIn == Duration.zero
          ? null
          : (context, child, frame, synchronous) => synchronous
                ? child
                : AnimatedOpacity(
                    opacity: frame == null ? 0 : 1,
                    duration: fadeIn,
                    child: child,
                  ),
      errorBuilder: (context, _, _) {
        if (ref.read(pictureCopiesProvider.notifier).claim(url)) {
          _reload(ProviderScope.containerOf(context), url, provider);
        }
        return _placeholder(context);
      },
    );
  }

  void _reload(ProviderContainer container, Uri url, ImageProvider broken) {
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      try {
        final store = await container.read(
          guideIcon
              ? guideIconStoreProvider.future
              : catalogImageStoreProvider.future,
        );
        await store.discard(url);
        // The next copy has the same path, so the same key.
        await broken.evict();
        container.invalidate(
          guideIcon ? guideIconProvider(url) : catalogImageProvider(url),
        );
        container.read(pictureCopiesProvider.notifier).next(url);
      } on Object catch (error) {
        // The placeholder stays.
        debugPrint('catalog picture: ${error.runtimeType}');
      }
    });
  }
}

/// The system scaling, or a smaller one down to 80 % of it, at which no word
/// of [texts] is wider than [room]; 80 % when even that does not help.
TextScaler wordFitScaler(
  BuildContext context,
  List<(String, TextStyle?)> texts,
  double room,
) {
  const steps = [1.0, 0.95, 0.9, 0.85, 0.8];
  final system = MediaQuery.textScalerOf(context);
  for (final factor in steps) {
    final scaler = factor == 1 ? system : _Shrunk(system, factor);
    if (texts.every(
      (t) =>
          textWidths(context, t.$1, t.$2, scaler: scaler).word <= room + 0.01,
    )) {
      return scaler;
    }
  }
  return _Shrunk(system, steps.last);
}

/// The name under a picture. A word is never broken while a smaller font of
/// this plate, down to 80 % of the usual one, lets it fit.
class TitlePlate extends StatelessWidget {
  const TitlePlate({
    required this.name,
    required this.width,
    this.note,
    this.list = false,
    super.key,
  });

  final String name;
  final String? note;

  /// Of the plate. Given, not measured: rows of the grid have the height of
  /// their tallest card, which a `LayoutBuilder` cannot tell.
  final double width;

  /// Beside the picture, in one column: the text starts at the left.
  final bool list;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final align = list ? TextAlign.start : TextAlign.center;
    final texts = [
      (name, theme.textTheme.titleSmall),
      if (note case final note?) (note, theme.textTheme.labelMedium),
    ];
    // The paddings around the text, on both sides.
    final scaler = wordFitScaler(context, texts, width - AppSpacing.xs * 4);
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
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              for (final (text, style) in texts)
                Text(text, textAlign: align, textScaler: scaler, style: style),
            ],
          ),
        ),
      ),
    );
  }
}

/// Ripple on Android, a 12% overlay on iOS, both over the content: a picture
/// would hide them.
class PressSurface extends StatelessWidget {
  const PressSurface({
    required this.onTap,
    required this.child,
    this.borderRadius,
    super.key,
  });

  final VoidCallback? onTap;
  final Widget child;
  final BorderRadius? borderRadius;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final ios = theme.platform == TargetPlatform.iOS;
    final overlay = theme.colorScheme.onSurface.withValues(alpha: 0.12);
    return Stack(
      fit: StackFit.passthrough,
      children: [
        child,
        Positioned.fill(
          child: Material(
            type: MaterialType.transparency,
            child: InkWell(
              onTap: onTap,
              borderRadius: borderRadius,
              excludeFromSemantics: true,
              splashFactory: ios ? NoSplash.splashFactory : null,
              highlightColor: ios ? overlay : null,
            ),
          ),
        ),
      ],
    );
  }
}

/// A round mark over a picture.
class CircleBadge extends StatelessWidget {
  const CircleBadge({
    required this.size,
    required this.color,
    required this.child,
    super.key,
  });

  final double size;
  final Color color;
  final Widget child;

  @override
  Widget build(BuildContext context) => Container(
    width: size,
    height: size,
    decoration: BoxDecoration(color: color, shape: BoxShape.circle),
    child: Center(child: child),
  );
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
