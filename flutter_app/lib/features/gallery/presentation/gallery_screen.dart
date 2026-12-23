import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/app_lifecycle.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/platform/wall_clock.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_controller.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_snackbar.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The main screen. It reads the storage again every time it is seen again:
/// back from another screen or back in the app.
class GalleryScreen extends ConsumerStatefulWidget {
  const GalleryScreen({super.key});

  @override
  ConsumerState<GalleryScreen> createState() => _GalleryScreenState();
}

class _GalleryScreenState extends ConsumerState<GalleryScreen> {
  final _messenger = GlobalKey<ScaffoldMessengerState>();

  static final _provider = galleryControllerProvider(GalleryItemKind.design);

  /// No other route covers the screen.
  bool _visible = true;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final visible = ModalRoute.of(context)?.isCurrent ?? true;
    final back = visible && !_visible;
    _visible = visible;
    // Providers must not change while the tree is being built.
    if (back) Future.microtask(_reload);
  }

  void _reload() {
    if (mounted) ref.read(_provider.notifier).reload();
  }

  void _onState(
    AsyncValue<GalleryState>? previous,
    AsyncValue<GalleryState> next,
  ) {
    final messenger = _messenger.currentState;
    if (messenger == null) return;
    switch (next.value) {
      // The message stays while a read runs.
      case GalleryContent(refreshing: true) || GalleryEmpty(refreshing: true):
        break;
      case GalleryContent(refreshFailed: true) ||
          GalleryEmpty(refreshFailed: true):
        final l10n = AppLocalizations.of(context);
        messenger
          ..removeCurrentSnackBar()
          ..showSnackBar(
            gallerySnackBar(
              context,
              message: l10n.galleryRefreshFailedDesigns,
              actionLabel: l10n.galleryRetry,
              onAction: _reload,
            ),
          );
      default:
        // A read that succeeded, or nothing to keep on screen.
        if (!next.isLoading) messenger.hideCurrentSnackBar();
    }
  }

  @override
  Widget build(BuildContext context) {
    ref
      ..listen(_provider, _onState)
      ..listen(appLifecycleProvider, (_, next) {
        if (next == AppLifecycleState.resumed && _visible) _reload();
      });
    final state = ref.watch(_provider);
    // A retry after the error shows loading again; the value of the error is
    // kept by the provider meanwhile.
    final value = state.isLoading && state.value is GalleryError
        ? null
        : state.value;
    // The app bar is 56dp: the connection banner sits below it.
    return BannerInsetScope(
      extent: kToolbarHeight,
      child: GalleryMessenger(
        messengerKey: _messenger,
        child: GalleryView(
          state:
              value ??
              (state.isLoading
                  ? const GalleryState.loading()
                  // The controller maps every Exception to a state; only an
                  // Error reaches here.
                  : const GalleryState.error()),
          onRetry: _reload,
          now: ref.watch(wallClockProvider)(),
          formats: ref.watch(deviceFormattingProvider),
        ),
      ),
    );
  }
}
