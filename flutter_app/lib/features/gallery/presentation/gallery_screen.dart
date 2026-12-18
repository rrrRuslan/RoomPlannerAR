import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_controller.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_view.dart';

class GalleryScreen extends ConsumerWidget {
  const GalleryScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(galleryControllerProvider);
    return GalleryView(
      state: state.when(
        data: (s) => s,
        loading: () => const GalleryState.loading(),
        error: (_, _) => const GalleryState.error(),
      ),
      onRetry: () => ref.read(galleryControllerProvider.notifier).retry(),
    );
  }
}
