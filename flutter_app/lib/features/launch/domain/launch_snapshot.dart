import 'package:freezed_annotation/freezed_annotation.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';

part 'launch_snapshot.freezed.dart';

enum PartFreshness {
  /// Received in this session with 200, or confirmed with 304.
  fresh,

  /// Taken from storage without confirmation.
  cached,

  /// Neither.
  missing,
}

enum AttemptStatus { idle, running, finished }

@freezed
abstract class PartState with _$PartState {
  const factory PartState({
    @Default(PartFreshness.missing) PartFreshness freshness,

    /// Why the part is not fresh (`null` for fresh parts and for parts that
    /// were never requested).
    PartFailure? failure,

    /// The validated document; `null` for a missing part.
    Map<String, dynamic>? json,
  }) = _PartState;
}

/// What the launch data looks like right now: five parts, each fresh, cached
/// or missing, and the state of the attempt (`design.md`, section 2).
@freezed
abstract class LaunchSnapshot with _$LaunchSnapshot {
  const factory LaunchSnapshot({
    @Default({}) Map<LaunchPart, PartState> parts,
    @Default(AttemptStatus.idle) AttemptStatus attempt,

    /// How many attempts have finished in this session.
    @Default(0) int attemptsFinished,
  }) = _LaunchSnapshot;
  const LaunchSnapshot._();

  PartState part(LaunchPart part) => parts[part] ?? const PartState();

  /// The catalog exists when both `menu` and `models` do (A1).
  bool get hasCatalog =>
      part(LaunchPart.menu).json != null &&
      part(LaunchPart.models).json != null;

  /// Row 5 of the launch result table (A13): `offline` prevails.
  bool get catalogMissingBecauseOffline => [
    LaunchPart.menu,
    LaunchPart.models,
  ].any((p) => part(p).json == null && part(p).failure == PartFailure.offline);

  /// A part that is not fresh and failed because there was no connection:
  /// the reason to retry once the connection returns.
  bool get hasOfflineGap => LaunchPart.values.any(
    (p) =>
        part(p).freshness != PartFreshness.fresh &&
        part(p).failure == PartFailure.offline,
  );

  /// Whether the connection returning should start one more attempt on its
  /// own (`design.md`, section 2, row 6): a part is missing because there was
  /// no connection AND the catalog exists (fresh or from the cache) or its
  /// missing `menu`/`models` failed offline. A server failure of the catalog
  /// (the error screen) never retries by itself, even if other parts failed
  /// offline.
  bool get retriesAfterReconnect =>
      hasOfflineGap && (hasCatalog || catalogMissingBecauseOffline);

  bool get running => attempt == AttemptStatus.running;
}
