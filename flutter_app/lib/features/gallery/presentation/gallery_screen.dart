import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_controller.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

class GalleryScreen extends ConsumerWidget {
  const GalleryScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final controller = ref.read(galleryControllerProvider.notifier);
    ref.listen(galleryControllerProvider, (_, next) {
      if (next.value case GalleryContent(refreshFailed: true)) {
        final l10n = AppLocalizations.of(context);
        ScaffoldMessenger.of(context)
          ..hideCurrentSnackBar()
          ..showSnackBar(
            SnackBar(
              content: Text(l10n.galleryRefreshFailed),
              action: SnackBarAction(
                label: l10n.galleryRetry,
                onPressed: controller.reload,
              ),
            ),
          );
      }
    });
    final state = ref.watch(galleryControllerProvider);
    return GalleryView(
      state: state.when(
        data: (s) => s,
        loading: () => const GalleryState.loading(),
        // The controller maps every Exception to a state; only an Error
        // reaches here.
        error: (_, _) => const GalleryState.error(),
      ),
      onRetry: controller.reload,
    );
  }
}
