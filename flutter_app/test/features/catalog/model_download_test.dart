import 'dart:async';
import 'dart:io';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/features/catalog/data/model_downloader.dart';
import 'package:room_planner_ar/features/catalog/data/model_file_store.dart';
import 'package:room_planner_ar/features/catalog/data/model_file_verifier.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_controller.dart';
import 'package:room_planner_ar/features/catalog/presentation/model_downloads.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_harness.dart';

late FileServer server;

/// A model served at `/<n>`.
CatalogModel served(
  int n, {
  List<int>? bytes,
  int version = 1,
  String? category,
  String? path,
}) {
  final body = bytes ?? glb(64 + n % 8);
  final at = path ?? '/$n';
  server.routes[at] = FileServer.body(body);
  return remoteModel(
    n,
    server.url(at),
    body,
    version: version,
    category: category,
  );
}

/// A model whose download stops half way until the gate is completed.
(CatalogModel, Completer<bool>) stalled(
  int n, {
  int version = 1,
  String? category,
}) {
  final model = served(n, version: version, category: category);
  final gate = Completer<bool>();
  server.routes['/$n'] = FileServer.gated(glb(64 + n % 8), gate);
  return (model, gate);
}

String stored(CatalogModel m, [int? version]) =>
    '${m.id}_${version ?? m.version}.glb';

Future<void> inProgress(CatalogHarness h, CatalogModel m) =>
    until(() => (h.state.progress[m.id] ?? 0) > 0, 'half of ${m.name}');

Future<void> idle(CatalogHarness h) =>
    until(() => h.state.progress.isEmpty, 'downloads to end');

/// Puts version 1 of the model on the device.
Future<void> seed(CatalogHarness h, int n) async {
  final list = h.openList(chairs);
  await h.downloads.select(list, served(n));
  await idle(h);
  h.downloads.closeList(list);
  h.insertion.inserted.clear();
  server.requests.clear();
}

class FullDisk implements PartSink {
  FullDisk(this._inner);
  final PartSink _inner;

  @override
  Future<void> add(List<int> bytes) async => throw const FileSystemException(
    'write failed',
    '/secret/path',
    OSError('No space left on device', 28),
  );

  @override
  Future<void> close() => _inner.close();
}

/// Holds every check until the test answers it.
class GatedVerifier implements ModelFileVerifier {
  final checks = <Completer<bool>>[];

  @override
  Future<bool> isModel(File file, ModelFormat format) {
    final check = Completer<bool>();
    checks.add(check);
    return check.future;
  }
}

CatalogHarness fullDiskHarness() {
  late CatalogHarness h;
  h = CatalogHarness(
    overrides: [
      modelDownloaderProvider.overrideWith(
        (ref) => ModelDownloader(
          h.dio,
          const HeaderModelFileVerifier(),
          openSink: (file) async => FullDisk(await FileSink.open(file)),
        ),
      ),
    ],
  );
  return h;
}

void main() {
  setUp(() async => server = await FileServer.start());
  tearDown(() => server.close());

  test('modelCatalog_modelIsDownloadedOnFirstSelection_firstSelectionDownloadsAndHandsOffTheModel', () async {
    final h = CatalogHarness();
    final (model, gate) = stalled(1);
    final list = h.openList(chairs);

    expect(await h.downloads.select(list, model), SelectOutcome.downloading);
    await inProgress(h, model);
    expect(h.state.status(model.id), isA<ModelDownloading>());
    expect(h.insertion.inserted, isEmpty);
    gate.complete(true);
    await idle(h);

    expect(h.insertion.ids, [model.id]);
    expect(h.insertion.inserted.single.file.existsSync(), isTrue);
    expect(h.state.status(model.id), const ModelCardStatus.downloaded());
    expect(h.files(), [stored(model)]);
  });

  test('modelCatalog_modelIsDownloadedOnFirstSelection_anotherModelSelectedDuringDownload', () async {
    final h = CatalogHarness();
    final (first, gate) = stalled(1);
    final second = served(2);
    final list = h.openList(chairs);
    await h.downloads.select(list, first);
    await inProgress(h, first);

    await h.downloads.select(list, second);
    expect(h.state.status(first.id), const ModelCardStatus.notDownloaded());
    gate.complete(true);
    await idle(h);
    await settle();

    expect(h.insertion.ids, [second.id]);
    expect(h.files(), [stored(second)]);
    expect(h.state.failed, isEmpty);
  });

  test('modelCatalog_modelIsDownloadedOnFirstSelection_newSelectionWhileThePreviousOneFinishes', () async {
    final h = CatalogHarness();
    final (first, gate) = stalled(1);
    final second = served(2);
    final list = h.openList(chairs);
    await h.downloads.select(list, first);
    await inProgress(h, first);

    gate.complete(true); // the rest of the first is on its way
    await h.downloads.select(list, second);
    await idle(h);
    await settle();

    // The last tap wins, however far the first one got.
    expect(h.insertion.ids, [second.id]);
    expect(h.files().where((f) => f.startsWith('tmp/')), isEmpty);
  });

  test('modelCatalog_modelIsDownloadedOnFirstSelection_selectionOfADownloadedModelCancelsTheActiveOne', () async {
    final h = CatalogHarness();
    await seed(h, 2);
    final (first, gate) = stalled(1);
    final list = h.openList(chairs);
    await h.downloads.select(list, first);

    expect(await h.downloads.select(list, served(2)), SelectOutcome.inserted);
    gate.complete(true);
    await settle();

    expect(h.insertion.ids, [id(2)]);
    expect(h.state.progress, isEmpty);
  });

  test(
    'modelCatalog_modelIsDownloadedOnFirstSelection_sameModelSelectedTwice',
    () async {
      final h = CatalogHarness();
      final (model, gate) = stalled(1);
      final list = h.openList(chairs);

      final both = [
        h.downloads.select(list, model),
        h.downloads.select(list, model),
      ];
      expect(await Future.wait(both), [
        SelectOutcome.superseded,
        SelectOutcome.downloading,
      ]);
      await inProgress(h, model);
      await h.downloads.select(list, model);
      gate.complete(true);
      await idle(h);

      expect(server.count('/1'), 1);
      expect(h.insertion.ids, [model.id]);
    },
  );

  test('modelCatalog_modelIsDownloadedOnFirstSelection_userLeavesTheCategoryDuringDownload', () async {
    final h = CatalogHarness();
    final (model, gate) = stalled(1);
    final list = h.openList(chairs);
    await h.downloads.select(list, model);
    await inProgress(h, model);

    h.downloads.closeList(list);
    gate.complete(true);
    await idle(h);

    expect(h.insertion.inserted, isEmpty);
    expect(h.files(), [stored(model)]);
  });

  for (final tapAgain in [true, false]) {
    test(
      'modelCatalog_modelIsDownloadedOnFirstSelection_returnDuringDownload_${tapAgain ? 'tapMakesItWantedAgain' : 'withoutATapNothingIsInserted'}',
      () async {
        final h = CatalogHarness();
        final (model, gate) = stalled(1);
        var list = h.openList(chairs);
        await h.downloads.select(list, model);
        await inProgress(h, model);
        h.downloads.closeList(list);

        list = h.openList(chairs);
        expect(h.state.status(model.id), isA<ModelDownloading>());
        if (tapAgain) await h.downloads.select(list, model);
        gate.complete(true);
        await idle(h);

        expect(server.count('/1'), 1, reason: 'no restart');
        expect(h.insertion.ids, tapAgain ? [model.id] : isEmpty);
      },
    );
  }

  test('modelCatalog_modelIsDownloadedOnFirstSelection_backgroundDownloadFailsAfterLeavingTheCategory', () async {
    final h = CatalogHarness();
    final (model, gate) = stalled(1);
    var list = h.openList(chairs);
    await h.downloads.select(list, model);
    await inProgress(h, model);
    h.downloads.closeList(list);
    gate.complete(false);
    await idle(h);

    list = h.openList(chairs);
    expect(h.state.status(model.id), const ModelCardStatus.notDownloaded());
    server.routes['/1'] = FileServer.body(glb(65));
    await h.downloads.select(list, model);
    await idle(h);

    expect(h.insertion.ids, [model.id]);
  });

  test('modelCatalog_modelIsDownloadedOnFirstSelection_selectionInAnotherCategoryKeepsTheBackgroundDownload', () async {
    final h = CatalogHarness();
    final (chair, gate) = stalled(1);
    final table = served(2, category: sofas);
    final first = h.openList(chairs);
    await h.downloads.select(first, chair);
    await inProgress(h, chair);
    h.downloads.closeList(first);

    await h.downloads.select(h.openList(sofas), table);
    await until(() => h.insertion.inserted.isNotEmpty);
    expect(h.state.status(chair.id), isA<ModelDownloading>());
    gate.complete(true);
    await idle(h);

    expect(h.insertion.ids, [table.id]);
    expect(h.files(), [stored(chair), stored(table)]);
  });

  test('modelCatalog_modelIsDownloadedOnFirstSelection_selectionOfflineWithoutTheFile', () async {
    final h = CatalogHarness();
    final model = served(1);
    await h.connect(false);

    expect(
      await h.downloads.select(h.openList(chairs), model),
      SelectOutcome.offline,
    );
    expect(h.state.status(model.id), const ModelCardStatus.notDownloaded());
    expect(server.requests, isEmpty);
    expect(h.insertion.inserted, isEmpty);
  });

  test(
    'modelCatalog_modelDownloadFailuresAreReported_notEnoughStorage',
    () async {
      final h = fullDiskHarness();
      final model = served(1);

      await h.downloads.select(h.openList(chairs), model);
      await idle(h);

      expect(
        h.state.status(model.id),
        const ModelCardStatus.failed(DownloadFailure.storageFull),
      );
      expect(h.files(), isEmpty);
      expect(h.insertion.inserted, isEmpty);
    },
  );

  Future<void> corrupted(
    CatalogModel Function() build, {
    DownloadFailure reason = DownloadFailure.fileCorrupted,
  }) async {
    final h = CatalogHarness();
    final model = build();

    await h.downloads.select(h.openList(chairs), model);
    await idle(h);

    expect(h.state.status(model.id), ModelCardStatus.failed(reason));
    expect(h.files(), isEmpty);
    expect(h.insertion.inserted, isEmpty);
  }

  test(
    'modelCatalog_modelDownloadFailuresAreReported_downloadedFileCannotBeOpenedAsAModel',
    () => corrupted(() => served(1, bytes: List.filled(40, 7))),
  );

  test(
    'modelCatalog_modelDownloadFailuresAreReported_wrongChecksum',
    () => corrupted(() {
      served(1);
      return remoteModel(1, server.url('/1'), glb(65), hash: 'b' * 64);
    }),
  );

  test(
    'modelCatalog_modelDownloadFailuresAreReported_moreBytesThanAnnounced',
    () => corrupted(() {
      served(1, bytes: glb(200000));
      return remoteModel(1, server.url('/1'), glb(200000), size: 100);
    }),
  );

  test(
    'connectivity_interruptedDownloadsEndInARetryableState_truncatedFileIsNotMarkedAsAvailable',
    () => corrupted(() {
      served(1);
      return remoteModel(1, server.url('/1'), glb(65), size: 100);
    }),
  );

  test(
    'connectivity_interruptedDownloadsEndInARetryableState_downloadFailsWithAServerError',
    () => corrupted(() {
      final model = served(1);
      server.routes['/1'] = FileServer.status(500);
      return model;
    }, reason: DownloadFailure.serverError),
  );

  test(
    'connectivity_interruptedDownloadsEndInARetryableState_rateLimitedModelShowsTheErrorState',
    () => corrupted(() {
      final model = served(1);
      server.routes['/1'] = FileServer.status(429);
      return model;
    }, reason: DownloadFailure.serverError),
  );

  test(
    'modelCatalog_modelDownloadFailuresAreReported_fileMissingOnTheServer',
    () => corrupted(() {
      final model = served(1);
      server.routes.clear();
      return model;
    }, reason: DownloadFailure.notFound),
  );

  test('connectivity_interruptedDownloadsEndInARetryableState_connectionBreaksHalfWay', () async {
    final h = CatalogHarness();
    final (model, gate) = stalled(1);
    await h.downloads.select(h.openList(chairs), model);
    await inProgress(h, model);

    gate.complete(false);
    await idle(h);

    expect(
      h.state.status(model.id),
      const ModelCardStatus.failed(DownloadFailure.serverError),
    );
    expect(h.files(), isEmpty);
  });

  test('connectivity_interruptedDownloadsEndInARetryableState_connectionLostDuringModelDownload', () async {
    final h = CatalogHarness();
    final (model, gate) = stalled(1);
    await h.downloads.select(h.openList(chairs), model);
    await inProgress(h, model);

    await h.connect(false); // the socket itself stays silent
    await idle(h);

    expect(
      h.state.status(model.id),
      const ModelCardStatus.failed(DownloadFailure.networkUnavailable),
    );
    expect(h.files(), isEmpty);
    gate.complete(false);
  });

  test('connectivity_interruptedDownloadsEndInARetryableState_connectionLostAfterTheCatalogWasClosed', () async {
    // Nothing watches the downloads once the screens are gone.
    final h = CatalogHarness(watchDownloads: false);
    final (model, gate) = stalled(1);
    final list = h.openList(chairs);
    await h.downloads.select(list, model);
    await inProgress(h, model);
    h.downloads.closeList(list);

    await h.connect(false);
    await idle(h);

    expect(h.files(), isEmpty);
    expect(h.state.failed, isEmpty);
    gate.complete(false);
  });

  Future<(CatalogHarness, CatalogModel, ModelList)> interrupted() async {
    final h = CatalogHarness();
    final (model, gate) = stalled(1);
    final list = h.openList(chairs);
    await h.downloads.select(list, model);
    await inProgress(h, model);
    await h.connect(false);
    await idle(h);
    gate.complete(false);
    server.routes['/1'] = FileServer.body(glb(65));
    await h.connect(true);
    await settle();
    return (h, model, list);
  }

  test('connectivity_interruptedDownloadsEndInARetryableState_noAutomaticRestartOfAnInterruptedDownload', () async {
    final (h, model, _) = await interrupted();

    expect(server.count('/1'), 1);
    expect(h.state.status(model.id), isA<ModelFailed>());
  });

  test('connectivity_interruptedDownloadsEndInARetryableState_retryAfterTheConnectionReturns', () async {
    final (h, model, list) = await interrupted();

    await h.downloads.select(list, model);
    await idle(h);

    expect(server.count('/1'), 2);
    expect(h.state.failed, isEmpty);
    expect(h.insertion.ids, [model.id]);
  });

  test('connectivity_userNetworkActionsGiveFeedbackWhileOffline_tapOnAModelThatIsNotDownloadedWhileOffline', () async {
    final h = CatalogHarness(online: false);
    await h.connect(false);
    final model = served(1);

    final outcome = await h.downloads.select(h.openList(chairs), model);

    expect(outcome, SelectOutcome.offline);
    expect(h.state.status(model.id), const ModelCardStatus.notDownloaded());
  });

  test('connectivity_userNetworkActionsGiveFeedbackWhileOffline_tapOnADownloadedModelWhileOffline', () async {
    final h = CatalogHarness();
    await seed(h, 1);
    await h.connect(false);

    expect(
      await h.downloads.select(h.openList(chairs), served(1)),
      SelectOutcome.inserted,
    );
    expect(server.requests, isEmpty);
  });

  test('connectivity_userNetworkActionsGiveFeedbackWhileOffline_actionSucceedsWithConnection', () async {
    final h = CatalogHarness();
    final model = served(1);

    await h.downloads.select(h.openList(chairs), model);
    expect(h.state.status(model.id), isA<ModelDownloading>());
    await idle(h);

    expect(h.state.status(model.id), const ModelCardStatus.downloaded());
  });

  test('modelCatalog_downloadedModelsAreCachedOnTheDevice_cachedModelSelectedOffline', () async {
    final h = CatalogHarness();
    await seed(h, 1);
    // A new launch over the same directory.
    final next = CatalogHarness(online: false, directory: h.directory);
    await next.connect(false);

    final outcome = await next.downloads.select(
      next.openList(chairs),
      served(1),
    );

    expect(outcome, SelectOutcome.inserted);
    expect(next.insertion.ids, [id(1)]);
  });

  test('modelCatalog_downloadedModelsAreCachedOnTheDevice_twoModelsWithTheSameFileName', () async {
    final h = CatalogHarness();
    final first = served(1, path: '/a/chair.glb');
    final second = served(2, path: '/b/chair.glb');
    final list = h.openList(chairs);
    await h.downloads.select(list, first);
    await idle(h);

    await h.downloads.select(h.openList(chairs), second);
    await idle(h);

    expect(server.count('/b/chair.glb'), 1);
    expect(h.insertion.inserted.map((r) => r.file.lengthSync()), [65, 66]);
  });

  test('modelCatalog_downloadedModelsAreCachedOnTheDevice_cachedFileRemovedByTheSystem', () async {
    final h = CatalogHarness();
    await seed(h, 1);
    File('${h.directory.path}/${id(1)}_1.glb').deleteSync();

    await h.downloads.refresh();
    expect(h.state.status(id(1)), const ModelCardStatus.notDownloaded());
    await h.downloads.select(h.openList(chairs), served(1));
    await idle(h);

    expect(server.count('/1'), 1);
    expect(h.insertion.ids, [id(1)]);
  });

  test('modelCatalog_downloadedModelsAreCachedOnTheDevice_modelRemovedFromTheCatalogKeepsItsFile', () async {
    final h = CatalogHarness();
    await seed(h, 1);
    await h.launch(); // a catalog without this model

    h.container.listen(
      categoryControllerProvider(h.opening(chairs, kitchen)),
      (_, _) {},
    );
    await settle();

    expect(h.files(), ['${id(1)}_1.glb']);
  });

  test('modelCatalog_downloadedModelsAreCachedOnTheDevice_leftoversOfAKilledProcessAreRemoved', () async {
    final h = CatalogHarness();
    h.store.temporary(served(1)).writeAsBytesSync([1, 2, 3]);
    expect(h.files(), hasLength(1));

    await h.store.cleanUp();

    expect(h.files(), isEmpty);
  });

  test(
    'modelCatalog_categoryModelList_downloadedAndNotDownloadedModels',
    () async {
      final h = CatalogHarness();
      await seed(h, 1);
      // A new launch: the marks come from the files.
      final next = CatalogHarness(directory: h.directory);

      await next.downloads.refresh();

      expect(next.state.status(id(1)), const ModelCardStatus.downloaded());
      expect(next.state.status(id(2)), const ModelCardStatus.notDownloaded());
    },
  );

  test(
    'modelCatalog_modelVersionUpdates_newModelVersionWithConnection',
    () async {
      final h = CatalogHarness();
      await seed(h, 1);
      final (next, gate) = stalled(1, version: 2);

      await h.downloads.select(h.openList(chairs), next);
      await inProgress(h, next);
      expect(h.files(), contains('${id(1)}_1.glb'), reason: 'until verified');
      gate.complete(true);
      await idle(h);

      expect(h.files(), [stored(next)]);
      expect(h.insertion.inserted.single.version, 2);
    },
  );

  test('modelCatalog_modelVersionUpdates_newModelVersionOffline', () async {
    final h = CatalogHarness();
    await seed(h, 1);
    await h.connect(false);

    final outcome = await h.downloads.select(
      h.openList(chairs),
      served(1, version: 2),
    );

    expect(outcome, SelectOutcome.inserted);
    expect(h.insertion.inserted.single.version, 1);
    expect(h.state.failed, isEmpty);
  });

  test(
    'modelCatalog_modelVersionUpdates_newModelVersionFailsToDownload',
    () async {
      final h = CatalogHarness();
      await seed(h, 1);
      final next = served(1, version: 2);
      server.routes['/1'] = FileServer.status(500);
      final list = h.openList(chairs);

      await h.downloads.select(list, next);
      await idle(h);

      expect(h.insertion.inserted.single.version, 1);
      expect(h.state.failed, isEmpty);
      expect(h.state.status(id(1)), const ModelCardStatus.downloaded());
      expect(h.files(), ['${id(1)}_1.glb']);
      await h.downloads.select(h.openList(chairs), next);
      await idle(h);
      expect(server.count('/1'), 2, reason: 'tried again');
    },
  );

  test(
    'modelCatalog_modelVersionUpdates_cancelledUpdateInsertsNothing',
    () async {
      final h = CatalogHarness();
      await seed(h, 1);
      final (next, gate) = stalled(1, version: 2);
      final other = served(2);
      final list = h.openList(chairs);
      await h.downloads.select(list, next);
      await inProgress(h, next);

      await h.downloads.select(list, other);
      gate.complete(true);
      await idle(h);

      expect(h.insertion.ids, [other.id]);
      expect(h.files(), ['${id(1)}_1.glb', stored(other)]);
    },
  );

  const firstSelection = 'modelCatalog_modelIsDownloadedOnFirstSelection';

  test('${firstSelection}_newSelectionWhileTheFileIsBeingChecked', () async {
    final verifier = GatedVerifier();
    final h = CatalogHarness(
      overrides: [modelFileVerifierProvider.overrideWithValue(verifier)],
    );
    final list = h.openList(chairs);
    final first = served(1);
    final second = served(2);
    await h.downloads.select(list, first);
    await until(() => verifier.checks.length == 1);

    await h.downloads.select(list, second);
    await settle();
    // The cancelled file is still there: nothing else is written yet.
    expect(server.count('/2'), 0);
    expect(h.files(), hasLength(1));

    verifier.checks.first.complete(true);
    await until(() => verifier.checks.length == 2);
    expect(h.files(), hasLength(1), reason: 'the first file is gone');
    verifier.checks.last.complete(true);
    await idle(h);

    expect(h.insertion.ids, [second.id]);
    expect(h.files(), [stored(second)]);
  });

  test('${firstSelection}_noInsertionAfterBackWhileTheStorageOpens', () async {
    final h = CatalogHarness();
    await seed(h, 1);
    final list = h.openList(chairs);

    final tap = h.downloads.select(list, served(1));
    h.downloads.closeList(list);

    expect(await tap, SelectOutcome.superseded);
    expect(h.insertion.inserted, isEmpty);
    expect(await h.downloads.select(list, served(1)), SelectOutcome.superseded);
  });

  test('${firstSelection}_oneInsertionPerOpening', () async {
    final h = CatalogHarness();
    await seed(h, 1);
    await seed(h, 2);
    final list = h.openList(chairs);

    await h.downloads.select(list, served(1));
    final again = await h.downloads.select(list, served(2));
    final update = await h.downloads.select(list, served(3));

    expect(h.insertion.ids, [id(1)]);
    expect([again, update], everyElement(SelectOutcome.superseded));
    expect(server.requests, isEmpty);
  });

  test('${firstSelection}_everyOpeningHasItsOwnReceiver', () async {
    final h = CatalogHarness();
    await seed(h, 1);
    final other = RecordingInsertion();

    await h.downloads.select(h.downloads.openList(chairs, other), served(1));

    expect(other.ids, [id(1)]);
    expect(h.insertion.inserted, isEmpty);
  });

  test(
    'modelCatalog_modelDownloadFailuresAreReported_redirectIsNotFollowed',
    () => corrupted(() {
      final model = served(1);
      served(2);
      server.routes['/1'] = (request) =>
          request.response.redirect(server.url('/2'));
      return model;
    }, reason: DownloadFailure.serverError),
  );

  test(
    'modelCatalog_modelVersionUpdates_connectionLostDuringTheUpdate',
    () async {
      final h = CatalogHarness();
      await seed(h, 1);
      final (next, gate) = stalled(1, version: 2);
      await h.downloads.select(h.openList(chairs), next);
      await inProgress(h, next);

      await h.connect(false);
      await idle(h);

      expect(h.insertion.inserted.single.version, 1);
      expect(h.state.failed, isEmpty);
      expect(h.files(), ['${id(1)}_1.glb']);
      gate.complete(false);
    },
  );

  test('${firstSelection}_appClosedDuringADownload', () async {
    final h = CatalogHarness();
    final (model, gate) = stalled(1);
    await h.downloads.select(h.openList(chairs), model);
    await inProgress(h, model);

    h.container.dispose();
    await until(() => h.files().isEmpty, 'the temporary file to go');
    gate.complete(false);

    expect(h.insertion.inserted, isEmpty);
  });

  test('modelCatalog_downloadedModelsAreCachedOnTheDevice_providerRemovesLeftovers', () async {
    final h = CatalogHarness(realStorage: true);
    final left = File('${h.directory.path}/models/tmp/0-x_1.glb')
      ..createSync(recursive: true);

    final store = await h.container.read(modelFileStoreProvider.future);

    expect(store.directory.path, '${h.directory.path}/models');
    expect(left.existsSync(), isFalse);
  });

  test('connectivity_userNetworkActionsGiveFeedbackWhileOffline_unusableStorageAnswersAtOnce', () async {
    final h = CatalogHarness(realStorage: true);
    var calls = 0;
    var broken = true;
    mockStorageChannel((_) {
      calls++;
      return broken ? null : h.directory.path;
    });
    final model = served(1);
    final list = h.openList(chairs);

    await h.downloads.select(list, model);
    expect(h.state.status(model.id), isA<ModelFailed>());
    await Future<void>.delayed(const Duration(milliseconds: 500));
    expect(calls, 1, reason: 'no automatic retries');

    broken = false;
    await h.downloads.select(list, model);
    await idle(h);
    expect(h.insertion.ids, [model.id]);
  });

  test('${firstSelection}_noErrorIsKeptForALeftCategory', () async {
    final h = CatalogHarness(realStorage: true);
    mockStorageChannel((_) => null);
    final list = h.openList(chairs);

    final tap = h.downloads.select(list, served(1));
    h.downloads.closeList(list);
    await tap;

    expect(h.state.failed, isEmpty);
  });

  test('modelCatalog_catalogItemsWithoutRequiredDataAreHidden_usdzFromTheCatalogToTheScene', () async {
    final file = usdz();
    final models = modelsJson(
      models: [
        modelJson(101, chairs, tags: [tKitchen])
          ..['files'] = {
            'ios': fileJson('101.usdz', size: file.length, sha: sha(file)),
          },
      ],
    );
    final h = CatalogHarness(
      platform: AppPlatform.ios,
      bodies: catalogBodies(models: models),
    );
    server.routes['/101.usdz'] = FileServer.body(file);
    // The catalog only takes HTTPS; the test server speaks HTTP.
    h.dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (options, next) {
          options.path = server.url(Uri.parse(options.path).path).toString();
          next.next(options);
        },
      ),
    );
    await h.launch();
    final provider = categoryControllerProvider(h.opening(chairs));
    h.container.listen(provider, (_, _) {});
    final open = h.container.read(provider) as CategoryOpen;

    await h.container.read(provider.notifier).select(open.models.single);
    await idle(h);

    expect(h.insertion.inserted.single.file.path, endsWith('_1.usdz'));
    expect(h.insertion.inserted.single.file.readAsBytesSync(), file);
  });
}
