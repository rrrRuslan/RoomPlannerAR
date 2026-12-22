import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:room_planner_ar/features/launch/domain/later_record.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/update_decision.dart';

part 'launch_stage.freezed.dart';

/// What the launch shows now (spec `app-launch`, "Launch routing" and the
/// result table in `design.md`, 2.2).
@freezed
sealed class LaunchStage with _$LaunchStage {
  /// Reading the first-launch mark; the screen is plain black like the
  /// system launch screen.
  const factory LaunchStage.starting() = LaunchStarting;

  const factory LaunchStage.splash({required bool firstLaunch}) = LaunchSplash;

  const factory LaunchStage.loading() = LaunchLoading;

  /// No catalog (network or cache), the cause is not a missing connection:
  /// "Retry" and "Continue", no automatic retry.
  const factory LaunchStage.error() = LaunchError;

  /// No catalog because there was no connection: "Retry", "Continue" and one
  /// automatic retry when the connection returns.
  const factory LaunchStage.offline() = LaunchOffline;

  /// Installed version below the minimum: blocking screen with "Update".
  const factory LaunchStage.forcedUpdate() = LaunchForcedUpdate;

  /// Below the recommended version: dialog with "Update" and "Later".
  const factory LaunchStage.softUpdate() = LaunchSoftUpdate;

  /// The launch is over: the next route (onboarding or main) opens.
  const factory LaunchStage.proceed() = LaunchProceed;
}

/// What the flow remembers between rebuilds (in memory, per session).
@freezed
abstract class LaunchFlowState with _$LaunchFlowState {
  const factory LaunchFlowState({
    /// The first-launch mark has been read.
    @Default(false) bool bootstrapped,
    @Default(false) bool firstLaunch,
    @Default(false) bool splashDone,

    /// Installed version (`null`: unreadable) and the "Later" record, read at
    /// the start.
    String? installedVersion,
    LaterRecord? later,

    /// "Later" or system back was used on the soft dialog in this launch.
    @Default(false) bool softResolved,

    /// The blocking screen was shown in this launch: a lifted forced update
    /// continues without the soft dialog (A11).
    @Default(false) bool forcedShown,

    /// The user chose "Continue" on the error or offline screen.
    @Default(false) bool continued,

    /// The launch has been handed over to the app (route opened). From now
    /// on launch data is refreshed in the background and shows no stage.
    @Default(false) bool proceeded,
  }) = _LaunchFlowState;
}

/// Pure decision (row order of `design.md` 2.2).
LaunchStage computeLaunchStage(
  LaunchFlowState flow,
  LaunchSnapshot snapshot, {
  required ClientKind client,
  required DateTime now,
}) {
  if (flow.proceeded) return const LaunchStage.proceed();
  if (!flow.bootstrapped) return const LaunchStage.starting();
  if (!flow.splashDone) {
    return LaunchStage.splash(firstLaunch: flow.firstLaunch);
  }
  // Loading: no result yet, or "Retry" on the error/offline screen. A running
  // background attempt (after the connection returned) does not replace a
  // blocking or soft update screen built from the last result: they stay
  // until the new snapshot. After "Continue" loading never shows.
  if (snapshot.attemptsFinished == 0) return const LaunchStage.loading();
  final showsFailure = !snapshot.hasCatalog && !flow.continued;
  if (snapshot.running && showsFailure) return const LaunchStage.loading();
  if (showsFailure) {
    return snapshot.catalogMissingBecauseOffline
        ? const LaunchStage.offline()
        : const LaunchStage.error();
  }
  final decision = decideUpdate(
    clientConfig: snapshot.part(LaunchPart.clientConfig).json,
    client: client,
    installedVersion: flow.installedVersion,
    configFresh:
        snapshot.part(LaunchPart.clientConfig).freshness == PartFreshness.fresh,
    allowSoft: !flow.forcedShown && !flow.softResolved,
    later: flow.later,
    now: now,
  );
  return switch (decision) {
    UpdateDecision.forced => const LaunchStage.forcedUpdate(),
    UpdateDecision.soft => const LaunchStage.softUpdate(),
    UpdateDecision.none => const LaunchStage.proceed(),
  };
}
