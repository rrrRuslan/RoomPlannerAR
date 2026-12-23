import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/platform/wall_clock.dart';
import 'package:room_planner_ar/features/connectivity/presentation/banner_inset.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_controller.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

class GalleryScreen extends ConsumerWidget {
  const GalleryScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final provider = galleryControllerProvider(GalleryItemKind.design);
    final controller = ref.read(provider.notifier);
    ref.listen(provider, (_, next) {
      if (next.value
          case GalleryContent(refreshing: true) ||
              GalleryEmpty(refreshing: true)) {
        ScaffoldMessenger.of(context).hideCurrentSnackBar();
      } else if (next.value
          case GalleryContent(refreshFailed: true) ||
              GalleryEmpty(refreshFailed: true)) {
        final l10n = AppLocalizations.of(context);
        ScaffoldMessenger.of(context)
          ..hideCurrentSnackBar()
          ..showSnackBar(
            SnackBar(
              content: Text(l10n.galleryRefreshFailedDesigns),
              action: SnackBarAction(
                label: l10n.galleryRetry,
                onPressed: controller.reload,
              ),
            ),
          );
      }
    });
    final state = ref.watch(provider);
    // Items stay on screen while a refresh runs (value is kept on loading).
    // A retry after the error shows loading again; the value of the error is
    // kept by the provider meanwhile.
    final value = state.isLoading && state.value is GalleryError
        ? null
        : state.value;
    // The app bar is 56dp: the connection banner sits below it.
    return BannerInsetScope(
      extent: kToolbarHeight,
      child: GalleryView(
        state:
            value ??
            (state.isLoading
                ? const GalleryState.loading()
                // The controller maps every Exception to a state; only an
                // Error reaches here.
                : const GalleryState.error()),
        refreshing: value is GalleryContent && value.refreshing,
        onRetry: controller.reload,
        now: ref.watch(wallClockProvider)(),
        formats: ref.watch(deviceFormattingProvider),
      ),
    );
  }
}
