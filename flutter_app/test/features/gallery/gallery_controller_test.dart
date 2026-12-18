import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/design_summary.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_controller.dart';

class _MockRepo extends Mock implements GalleryRepository {}

final _item = DesignSummary(
  id: '1',
  name: 'Living room',
  updatedAt: DateTime.utc(2026),
);

ProviderContainer _container(_MockRepo repo, {bool online = true}) {
  final container = ProviderContainer(
    overrides: [
      galleryRepositoryProvider.overrideWithValue(repo),
      isOnlineProvider.overrideWithValue(AsyncData(online)),
    ],
  );
  addTearDown(container.dispose);
  return container;
}

Future<GalleryState> _load(_MockRepo repo, {bool online = true}) =>
    _container(repo, online: online).read(galleryControllerProvider.future);

void main() {
  test('gallery_emptyTabState_noDesignsGivesEmptyState', () async {
    final repo = _MockRepo();
    when(repo.listDesigns).thenAnswer((_) async => []);
    expect(await _load(repo), const GalleryState.empty());
  });

  test('gallery_galleryContentLoading_itemsGiveContentState', () async {
    final repo = _MockRepo();
    when(repo.listDesigns).thenAnswer((_) async => [_item]);
    expect(await _load(repo), GalleryState.content([_item]));
  });

  test('gallery_galleryContentLoading_loadingOfflineKeepsItems', () async {
    final repo = _MockRepo();
    when(repo.listDesigns).thenAnswer((_) async => [_item]);
    expect(await _load(repo, online: false), GalleryState.offline([_item]));
  });

  test('gallery_galleryContentLoading_storageCannotBeReadGivesError', () async {
    final repo = _MockRepo();
    when(repo.listDesigns).thenThrow(Exception('boom'));
    expect(await _load(repo), const GalleryState.error());
  });

  test('gallery_galleryContentLoading_retryAfterErrorGivesContent', () async {
    final repo = _MockRepo();
    when(repo.listDesigns).thenThrow(Exception('boom'));
    final container = _container(repo);
    expect(
      await container.read(galleryControllerProvider.future),
      const GalleryState.error(),
    );
    when(repo.listDesigns).thenAnswer((_) async => [_item]);
    await container.read(galleryControllerProvider.notifier).reload();
    expect(
      container.read(galleryControllerProvider).value,
      GalleryState.content([_item]),
    );
  });

  test('gallery_galleryContentLoading_refreshFailsKeepsShownContent', () async {
    final repo = _MockRepo();
    when(repo.listDesigns).thenAnswer((_) async => [_item]);
    final container = _container(repo);
    await container.read(galleryControllerProvider.future);
    when(repo.listDesigns).thenThrow(Exception('boom'));
    await container.read(galleryControllerProvider.notifier).reload();
    expect(
      container.read(galleryControllerProvider).value,
      GalleryState.content([_item], refreshFailed: true),
    );
  });
}
