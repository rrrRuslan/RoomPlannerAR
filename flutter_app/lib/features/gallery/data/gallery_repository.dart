import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/gallery/domain/design_summary.dart';

part 'gallery_repository.g.dart';

abstract interface class GalleryRepository {
  Future<List<DesignSummary>> listDesigns();
}

/// Placeholder until designs are persisted in drift (`design-persistence`).
class InMemoryGalleryRepository implements GalleryRepository {
  const InMemoryGalleryRepository();

  @override
  Future<List<DesignSummary>> listDesigns() async => const [];
}

@Riverpod(keepAlive: true)
GalleryRepository galleryRepository(Ref ref) =>
    const InMemoryGalleryRepository();
