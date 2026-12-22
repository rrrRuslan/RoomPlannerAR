import 'package:flutter_test/flutter_test.dart';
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
}
