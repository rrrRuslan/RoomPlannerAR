import 'package:ar_bridge/ar_bridge.dart';
import 'package:freezed_annotation/freezed_annotation.dart';

part 'ar_screen_state.freezed.dart';

/// What the AR screen shows: the state of the session and what the screen
/// itself holds for a moment.
@freezed
abstract class ArScreenState with _$ArScreenState {
  const ArScreenState._();

  const factory ArScreenState({
    required ArSessionState session,

    /// The tracking hint on screen; it stays for at least a second.
    ArTracking? hint,

    /// The same hint was on screen moments ago: not announced again.
    @Default(false) bool quietHint,

    /// "Your scene is ready" is on screen.
    @Default(false) bool readyNotice,
  }) = _ArScreenState;

  SceneSetup? get setup => switch (session) {
    ArSessionRunning(:final setup) => setup,
    _ => null,
  };
}
