import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/launch/domain/app_version.dart';
import 'package:room_planner_ar/features/launch/domain/later_record.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';
import 'package:room_planner_ar/features/launch/domain/launch_stage.dart';
import 'package:room_planner_ar/features/launch/domain/update_decision.dart';

LaunchStage _stage(LaunchFlowState flow, LaunchSnapshot snapshot) =>
    computeLaunchStage(
      flow,
      snapshot,
      client: ClientKind.flutterIos,
      now: DateTime.utc(2026, 12, 22),
    );

void main() {
  const ready = LaunchFlowState(bootstrapped: true, splashDone: true);
  const running = LaunchSnapshot(attempt: AttemptStatus.running);
  const catalogPart = PartState(
    freshness: PartFreshness.fresh,
    json: <String, dynamic>{},
  );
  const finished = LaunchSnapshot(
    attempt: AttemptStatus.finished,
    attemptsFinished: 1,
    parts: {LaunchPart.menu: catalogPart, LaunchPart.models: catalogPart},
  );

  test('appLaunch_launchRouting_splashPrecedesEverythingElse', () {
    expect(_stage(const LaunchFlowState(), running), isA<LaunchStarting>());
    const playing = LaunchFlowState(bootstrapped: true, firstLaunch: true);
    final stage = _stage(playing, finished);
    expect(stage, isA<LaunchSplash>());
    expect((stage as LaunchSplash).firstLaunch, isTrue);
  });

  test('appLaunch_launchLoadingState_loadingWhileTheAttemptRuns', () {
    expect(_stage(ready, running), isA<LaunchLoading>());
    expect(_stage(ready, const LaunchSnapshot()), isA<LaunchLoading>());
  });

  test('appLaunch_launchLoadingState_dataReadyBySplashEndSkipsLoading', () {
    expect(_stage(ready, finished), isA<LaunchProceed>());
  });

  test(
    'appLaunch_cachedLaunchDataIsRefreshedInSession_noStageAfterHandOver',
    () {
      final handedOver = ready.copyWith(proceeded: true);
      expect(_stage(handedOver, running), isA<LaunchProceed>());
    },
  );

  PartState gone(PartFailure why) => PartState(failure: why);
  LaunchSnapshot noCatalog(PartFailure menu, PartFailure models) =>
      LaunchSnapshot(
        attempt: AttemptStatus.finished,
        attemptsFinished: 1,
        parts: {LaunchPart.menu: gone(menu), LaunchPart.models: gone(models)},
      );

  test(
    'appLaunch_launchErrorStateWithoutCachedCatalog_serverFailureShowsError',
    () {
      final stage = _stage(
        ready,
        noCatalog(PartFailure.server, PartFailure.server),
      );
      expect(stage, isA<LaunchError>());
    },
  );

  test('appLaunch_launchOfflineStateWithoutCachedCatalog_offlineFailureShowsOffline', () {
    expect(
      _stage(ready, noCatalog(PartFailure.offline, PartFailure.offline)),
      isA<LaunchOffline>(),
    );
  });

  test(
    'appLaunch_launchOfflineStateWithoutCachedCatalog_mixedCausesPreferOffline',
    () {
      // A13: offline prevails when the causes of the missing parts differ.
      expect(
        _stage(ready, noCatalog(PartFailure.server, PartFailure.offline)),
        isA<LaunchOffline>(),
      );
    },
  );

  test('appLaunch_launchRouting_continueWithoutCatalogProceeds', () {
    final stage = _stage(
      ready.copyWith(continued: true),
      noCatalog(PartFailure.server, PartFailure.server),
    );
    expect(stage, isA<LaunchProceed>());
  });

  group('update stages', () {
    Map<String, dynamic> config({String? min, String? recommended}) => {
      'clients': {
        'flutterIos': {'minVersion': ?min, 'recommendedVersion': ?recommended},
      },
    };

    LaunchSnapshot withConfig(
      Map<String, dynamic> json, {
      PartFreshness freshness = PartFreshness.fresh,
      bool catalog = true,
      PartFailure? catalogFailure,
    }) => LaunchSnapshot(
      attempt: AttemptStatus.finished,
      attemptsFinished: 1,
      parts: {
        LaunchPart.clientConfig: PartState(freshness: freshness, json: json),
        if (catalog) ...{
          LaunchPart.menu: catalogPart,
          LaunchPart.models: catalogPart,
        } else ...{
          LaunchPart.menu: PartState(failure: catalogFailure),
          LaunchPart.models: PartState(failure: catalogFailure),
        },
      },
    );

    final installed = ready.copyWith(installedVersion: '2.0.5');

    test(
      'appLaunch_forcedUpdateBlocksTheApp_versionBelowMinimumBlocksTheLaunch',
      () {
        expect(
          _stage(installed, withConfig(config(min: '2.1.0'))),
          isA<LaunchForcedUpdate>(),
        );
      },
    );

    test('appLaunch_forcedUpdateBlocksTheApp_withoutCatalogTheErrorScreenComesFirstThenTheBlock', () {
      final snapshot = withConfig(
        config(min: '2.1.0'),
        catalog: false,
        catalogFailure: PartFailure.server,
      );
      expect(_stage(installed, snapshot), isA<LaunchError>());
      expect(
        _stage(installed.copyWith(continued: true), snapshot),
        isA<LaunchForcedUpdate>(),
      );
    });

    test(
      'appLaunch_forcedUpdateBlocksTheApp_cachedMinimumBlocksWithFreshCatalog',
      () {
        final snapshot = withConfig(
          config(min: '2.1.0'),
          freshness: PartFreshness.cached,
        );
        expect(_stage(installed, snapshot), isA<LaunchForcedUpdate>());
      },
    );

    test('appLaunch_forcedUpdateBlocksTheApp_freshConfigurationLiftsTheBlockWithoutTheSoftDialog', () {
      final lifted = installed.copyWith(forcedShown: true);
      final snapshot = withConfig(config(min: '2.0.0', recommended: '2.5.0'));
      expect(_stage(lifted, snapshot), isA<LaunchProceed>());
      // Without the earlier block the same data shows the soft dialog.
      expect(_stage(installed, snapshot), isA<LaunchSoftUpdate>());
    });

    test(
      'appLaunch_softUpdateCanBePostponed_freshRecommendationShowsTheDialog',
      () {
        expect(
          _stage(installed, withConfig(config(recommended: '2.1.0'))),
          isA<LaunchSoftUpdate>(),
        );
      },
    );

    test('appLaunch_softUpdateCanBePostponed_resolvedDialogGoesOn', () {
      final resolved = installed.copyWith(softResolved: true);
      expect(
        _stage(resolved, withConfig(config(recommended: '2.1.0'))),
        isA<LaunchProceed>(),
      );
    });

    test('appLaunch_softUpdateCanBePostponed_postponedVersionIsNotShown', () {
      final postponed = installed.copyWith(
        later: LaterRecord(
          version: AppVersion.tryParse('2.1.0')!,
          postponedAt: DateTime.utc(2026, 12, 20),
        ),
      );
      expect(
        _stage(postponed, withConfig(config(recommended: '2.1.0'))),
        isA<LaunchProceed>(),
      );
    });

    test('appLaunch_softUpdateCanBePostponed_freshCatalogWithCachedConfigurationShowsNoDialog', () {
      final snapshot = withConfig(
        config(min: '2.0.0', recommended: '2.5.0'),
        freshness: PartFreshness.cached,
      );
      expect(_stage(installed, snapshot), isA<LaunchProceed>());
    });

    test('appLaunch_softUpdateCanBePostponed_noConfigurationGoesOn', () {
      expect(_stage(installed, finished), isA<LaunchProceed>());
    });

    LaunchSnapshot backgroundRun(LaunchSnapshot last) =>
        last.copyWith(attempt: AttemptStatus.running);

    test('appLaunch_forcedUpdateBlocksTheApp_blockingScreenStaysWhileABackgroundAttemptRuns', () {
      final cached = withConfig(
        config(min: '2.1.0'),
        freshness: PartFreshness.cached,
      );
      expect(_stage(installed, cached), isA<LaunchForcedUpdate>());
      expect(
        _stage(installed, backgroundRun(cached)),
        isA<LaunchForcedUpdate>(),
        reason: 'no loading screen over the blocking screen',
      );
    });

    test('appLaunch_forcedUpdateBlocksTheApp_blockingScreenAfterContinueNeverShowsLoading', () {
      final noCatalog = withConfig(
        config(min: '2.1.0'),
        catalog: false,
        catalogFailure: PartFailure.offline,
      );
      final continued = installed.copyWith(continued: true);
      expect(
        _stage(continued, backgroundRun(noCatalog)),
        isA<LaunchForcedUpdate>(),
      );
    });

    test(
      'appLaunch_launchLoadingState_retryOnTheErrorScreenShowsLoadingAgain',
      () {
        final failed = withConfig(
          config(),
          catalog: false,
          catalogFailure: PartFailure.server,
        );
        expect(_stage(installed, failed), isA<LaunchError>());
        expect(_stage(installed, backgroundRun(failed)), isA<LaunchLoading>());
      },
    );
  });
}
