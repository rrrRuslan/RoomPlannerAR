import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/launch/domain/later_record.dart';
import 'package:room_planner_ar/app/router.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_controller.dart';
import 'package:room_planner_ar/features/consent/domain/consent.dart';
import 'package:room_planner_ar/features/consent/presentation/consent_controller.dart';
import 'package:room_planner_ar/features/onboarding/data/onboarding_mark.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/features/launch/data/launch_providers.dart';
import 'package:room_planner_ar/features/launch/data/update_platform.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/update_decision.dart';
import 'package:room_planner_ar/features/launch/domain/launch_stage.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

part 'launch_flow.g.dart';

/// Where the app goes when the launch is over (spec app-launch, "Launch
/// routing"): the consent request while there is no saved answer, then as
/// [routeAfterConsent] says.
@Riverpod(keepAlive: true)
Future<String> Function() launchNextRoute(Ref ref) => () async {
  final consent = await ref.read(consentProvider.future);
  if (consent == ConsentDecision.unanswered) return AppRoutes.consent;
  return ref.read(routeAfterConsentProvider)();
};

/// The onboarding until it is completed, then the main screen. A mark that
/// cannot be read is not there.
@Riverpod(keepAlive: true)
Future<String> Function() routeAfterConsent(Ref ref) =>
    () async => await ref.read(onboardingMarkProvider).isSet()
    ? AppRoutes.gallery
    : AppRoutes.onboarding;

/// The launch sequence: splash, loading and the hand-over to the app.
@Riverpod(keepAlive: true)
class LaunchFlow extends _$LaunchFlow {
  bool _begun = false;

  @override
  LaunchFlowState build() => const LaunchFlowState();

  /// Cold start: starts the data attempt next to the splash, and reads the
  /// first-launch mark. Once per process, whatever the screen does.
  Future<void> begin() async {
    if (_begun) return;
    _begun = true;
    ref.read(bannerSuppressionProvider.notifier).suppress();
    unawaited(ref.read(launchLoaderProvider.notifier).start());
    // Read next to the splash: with a saved consent the collection starts now.
    unawaited(ref.read(consentProvider.future));
    var firstLaunch = true;
    LaterRecord? later;
    try {
      final prefs = await ref.read(launchPrefsProvider.future);
      firstLaunch = !await prefs.isFirstLaunchDone();
      later = await prefs.readLater();
    } on Object {
      // Unreadable mark: this launch counts as the first one; no "Later".
    }
    final installed = await ref.read(installedVersionProvider.future);
    state = state.copyWith(
      bootstrapped: true,
      firstLaunch: firstLaunch,
      installedVersion: installed,
      later: later,
    );
  }

  /// The splash is over (played, skipped or timed out). Only a fully played
  /// splash ends the "first launch" (spec: "Interrupted first splash stays
  /// unskippable").
  Future<void> splashFinished({required bool played}) async {
    if (state.splashDone) return;
    state = state.copyWith(splashDone: true);
    ref.read(bannerSuppressionProvider.notifier).release();
    if (played && state.firstLaunch) {
      try {
        final prefs = await ref.read(launchPrefsProvider.future);
        await prefs.markFirstLaunchDone();
      } on Object catch (error) {
        debugPrint('launch: first-launch mark not saved: ${error.runtimeType}');
      }
    }
  }

  /// "Retry": one new attempt (or the one already running).
  Future<void> retry() => ref.read(launchLoaderProvider.notifier).retry();

  /// "Continue" without a catalog: the launch goes on with what exists.
  void continueWithoutCatalog() {
    if (!state.continued) state = state.copyWith(continued: true);
  }

  /// The blocking screen is on: a later lifted one (fresh configuration)
  /// continues without the soft dialog.
  void forcedUpdateShown() {
    if (!state.forcedShown) state = state.copyWith(forcedShown: true);
  }

  /// "Later" (also system back on Android): silences this recommended version
  /// for 7 days and goes on. A failed write only means the dialog returns on
  /// the next launch.
  Future<void> postponeSoftUpdate() async {
    final config = ref
        .read(launchLoaderProvider)
        .part(LaunchPart.clientConfig)
        .json;
    final client = ref.read(clientKindProvider);
    final recommended = recommendedVersionOf(config, client);
    state = state.copyWith(softResolved: true);
    if (recommended == null) return;
    final record = LaterRecord(
      version: recommended,
      postponedAt: ref.read(launchNowProvider)().toUtc(),
    );
    state = state.copyWith(later: record);
    try {
      final prefs = await ref.read(launchPrefsProvider.future);
      await prefs.writeLater(record);
    } on Object catch (error) {
      debugPrint('launch: "Later" not saved: ${error.runtimeType}');
    }
  }

  /// The route after the launch has been opened.
  void handedOver() {
    if (!state.proceeded) state = state.copyWith(proceeded: true);
  }
}

/// The Flutter client of this platform in the client configuration.
@Riverpod(keepAlive: true)
ClientKind clientKind(Ref ref) =>
    ref.watch(appPlatformProvider) == AppPlatform.ios
    ? ClientKind.flutterIos
    : ClientKind.flutterAndroid;

@Riverpod(keepAlive: true)
LaunchStage launchStage(Ref ref) => computeLaunchStage(
  ref.watch(launchFlowProvider),
  ref.watch(launchLoaderProvider),
  client: ref.watch(clientKindProvider),
  now: ref.read(launchNowProvider)(),
);
