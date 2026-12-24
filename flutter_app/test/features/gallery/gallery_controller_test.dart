import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/gallery/data/gallery_repository.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_state.dart';
import 'package:room_planner_ar/features/gallery/presentation/gallery_controller.dart';

class _MockRepo extends Mock implements GalleryRepository {}

final _provider = galleryControllerProvider(GalleryItemKind.design);

final _item = GalleryItem(
  id: '1',
  name: 'Living room',
  kind: GalleryItemKind.design,
  savedAt: DateTime.utc(2026),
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
    _container(repo, online: online).read(_provider.future);

void main() {
  test('gallery_emptyTabState_noDesignsGivesEmptyState', () async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design)).thenAnswer((_) async => []);
    expect(await _load(repo), const GalleryState.empty());
  });

  test('gallery_galleryContentLoading_itemsGiveContentState', () async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) async => [_item]);
    expect(await _load(repo), GalleryState.content([_item]));
  });

  test('gallery_galleryContentLoading_loadingOfflineKeepsItems', () async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) async => [_item]);
    expect(await _load(repo, online: false), GalleryState.offline([_item]));
  });

  test('gallery_galleryContentLoading_storageCannotBeReadGivesError', () async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design)).thenThrow(Exception('boom'));
    expect(await _load(repo), const GalleryState.error());
  });

  test('gallery_galleryContentLoading_retryAfterErrorGivesContent', () async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design)).thenThrow(Exception('boom'));
    final container = _container(repo);
    expect(await container.read(_provider.future), const GalleryState.error());
    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) async => [_item]);
    await container.read(_provider.notifier).reload();
    expect(container.read(_provider).value, GalleryState.content([_item]));
  });

  test('gallery_galleryContentLoading_refreshFailsKeepsShownContent', () async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design))
        .thenAnswer((_) async => [_item]);
    final container = _container(repo);
    await container.read(_provider.future);
    when(() => repo.list(GalleryItemKind.design)).thenThrow(Exception('boom'));
    await container.read(_provider.notifier).reload();
    expect(
      container.read(_provider).value,
      GalleryState.content([_item], refreshFailed: true),
    );
  });

  test('gallery_emptyTabState_noScansGivesEmptyState', () async {
    final repo = _MockRepo();
    final scans = galleryControllerProvider(GalleryItemKind.scan);
    when(() => repo.list(GalleryItemKind.scan)).thenAnswer((_) async => []);
    when(() => repo.delete(GalleryItemKind.scan, {'1'}))
        .thenAnswer((_) async => {});
    final container = _container(repo)..listen(scans, (_, _) {});

    expect(await container.read(scans.future), const GalleryState.empty());
    await container.read(scans.notifier).delete({'1'});

    verify(() => repo.delete(GalleryItemKind.scan, {'1'})).called(1);
    verifyNever(() => repo.list(GalleryItemKind.design));
  });

  test('gallery_galleryContentLoading_failedRereadKeepsEmptyTab', () async {
    final repo = _MockRepo();
    when(() => repo.list(GalleryItemKind.design)).thenAnswer((_) async => []);
    final container = _container(repo)..listen(_provider, (_, _) {});
    await container.read(_provider.future);
    when(() => repo.list(GalleryItemKind.design)).thenThrow(Exception('boom'));

    final reread = container.read(_provider.notifier).reload();
    expect(
      container.read(_provider).value,
      const GalleryState.empty(refreshing: true),
    );
    await reread;
    expect(
      container.read(_provider).value,
      const GalleryState.empty(refreshFailed: true),
    );
  });

  group('a dismissed refresh failure', () {
    for (final (name, items, failed, dismissed) in [
      (
        'content',
        [_item],
        GalleryState.content([_item], refreshFailed: true),
        GalleryState.content([_item]),
      ),
      (
        'emptyTab',
        <GalleryItem>[],
        const GalleryState.empty(refreshFailed: true),
        const GalleryState.empty(),
      ),
    ]) {
      test(
        'gallery_galleryContentLoading_dismissedFailureReturnsWithNext_$name',
        () async {
          final repo = _MockRepo();
          when(() => repo.list(GalleryItemKind.design))
              .thenAnswer((_) async => items);
          final container = _container(repo)..listen(_provider, (_, _) {});
          await container.read(_provider.future);
          when(() => repo.list(GalleryItemKind.design))
              .thenThrow(Exception('boom'));
          final controller = container.read(_provider.notifier);
          await controller.reload();
          expect(container.read(_provider).value, failed);

          controller.dismissRefreshFailure();
          expect(container.read(_provider).value, dismissed);

          await controller.reload();
          expect(container.read(_provider).value, failed);
        },
      );
    }

    test('gallery_galleryContentLoading_dismissKeepsErrorState', () async {
      final repo = _MockRepo();
      when(() => repo.list(GalleryItemKind.design))
          .thenThrow(Exception('boom'));
      final container = _container(repo)..listen(_provider, (_, _) {});
      await container.read(_provider.future);

      container.read(_provider.notifier).dismissRefreshFailure();

      expect(container.read(_provider).value, const GalleryState.error());
    });
  });

  group('after a deletion', () {
    final items = [
      for (final id in ['1', '2', '3']) _item.copyWith(id: id),
    ];

    Future<(_MockRepo, ProviderContainer)> shown() async {
      final repo = _MockRepo();
      when(() => repo.list(GalleryItemKind.design))
          .thenAnswer((_) async => items);
      final container = _container(repo)..listen(_provider, (_, _) {});
      await container.read(_provider.future);
      return (repo, container);
    }

    test('gallery_galleryUpdatesAfterDeletion_partialFailure', () async {
      final (repo, container) = await shown();
      when(() => repo.delete(GalleryItemKind.design, {'1', '2'}))
          .thenAnswer((_) async => {'2'});
      when(() => repo.list(GalleryItemKind.design))
          .thenAnswer((_) async => items.sublist(1));

      final failed = await container.read(_provider.notifier).delete({
        '1',
        '2',
      });

      expect(failed, {'2'});
      expect(
        container.read(_provider).value,
        GalleryState.content(items.sublist(1)),
      );
    });

    test('gallery_galleryUpdatesAfterDeletion_lastItemsDeleted', () async {
      final (repo, container) = await shown();
      when(() => repo.delete(GalleryItemKind.design, {'1', '2', '3'}))
          .thenAnswer((_) async => {});
      when(() => repo.list(GalleryItemKind.design)).thenAnswer((_) async => []);

      final states = <AsyncValue<GalleryState>>[];
      container.listen(_provider, (_, next) => states.add(next));
      await container.read(_provider.notifier).delete({'1', '2', '3'});

      expect(container.read(_provider).value, const GalleryState.empty());
      // No loading flash on the way.
      expect(states.where((state) => state.isLoading), isEmpty);
    });

    test('gallery_galleryUpdatesAfterDeletion_rereadFails', () async {
      final (repo, container) = await shown();
      when(() => repo.delete(GalleryItemKind.design, {'1'}))
          .thenAnswer((_) async => {});
      when(() => repo.list(GalleryItemKind.design)).thenThrow(Exception('x'));

      await container.read(_provider.notifier).delete({'1'});

      expect(
        container.read(_provider).value,
        GalleryState.content(items.sublist(1), refreshFailed: true),
      );
    });

    test('gallery_deletedItemsAreRemovedCompletely_deleteThrows', () async {
      final (repo, container) = await shown();
      when(() => repo.delete(GalleryItemKind.design, {'1'}))
          .thenThrow(Exception('x'));

      expect(await container.read(_provider.notifier).delete({'1'}), {'1'});
      expect(container.read(_provider).value, GalleryState.content(items));
    });

    test('gallery_galleryContentLoading_olderReadDoesNotWin', () async {
      final (repo, container) = await shown();
      final slow = Completer<List<GalleryItem>>();
      when(() => repo.list(GalleryItemKind.design))
          .thenAnswer((_) => slow.future);
      final first = container.read(_provider.notifier).reload();
      when(() => repo.list(GalleryItemKind.design))
          .thenAnswer((_) async => [items.last]);
      await container.read(_provider.notifier).reload();
      slow.complete(items);
      await first;

      expect(
        container.read(_provider).value,
        GalleryState.content([items.last]),
      );
    });
  });
}
