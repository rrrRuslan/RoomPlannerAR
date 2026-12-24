import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/ar_session/data/ar_session_provider.dart';
import 'package:room_planner_ar/features/ar_session/domain/ar_screen_state.dart';

part 'ar_screen_controller.g.dart';

const kHintMinimum = Duration(seconds: 1);
const kHintQuiet = Duration(seconds: 5);
const kReadyNotice = Duration(seconds: 3);

/// Turns the session states into what the screen shows. The steps and their
/// timers belong to the native side; here are only the times of the screen
/// itself.
@riverpod
class ArScreen extends _$ArScreen {
  late ArSession _session;
  Timer? _holding;
  Timer? _notice;
  final Map<ArTracking, Timer> _quiet = {};

  @override
  ArScreenState build() {
    _session = ref.watch(arSessionProvider);
    final changes = _session.states.listen(_onSession);
    ref.onDispose(() {
      unawaited(changes.cancel());
      _holding?.cancel();
      _notice?.cancel();
      for (final timer in _quiet.values) {
        timer.cancel();
      }
    });
    final hint = _trackingHint(_session.state);
    if (hint != null) _hold();
    return ArScreenState(session: _session.state, hint: hint);
  }

  Future<void> scan() => _session.scan();
  Future<void> skip() => _session.skip();
  Future<void> confirm() => _session.confirm();
  Future<void> restart() => _session.restart();
  Future<void> retry() => _session.retry();

  ArTracking? _trackingHint(ArSessionState session) => switch (session) {
    ArSessionRunning(:final tracking) when tracking != ArTracking.normal =>
      tracking,
    _ => null,
  };

  void _onSession(ArSessionState next) {
    final before = state.setup;
    state = state.copyWith(session: next);
    if (next is ArSessionFailed || next is ArSessionStarting) {
      _holding?.cancel();
      _holding = null;
      _notice?.cancel();
      state = state.copyWith(hint: null, readyNotice: false);
      return;
    }
    if (state.setup is SetupReadyForPlacement && before is SetupCompleted) {
      state = state.copyWith(readyNotice: true);
      _notice = Timer(
        kReadyNotice,
        () => state = state.copyWith(readyNotice: false),
      );
    }
    if (_holding == null) _showHint(_trackingHint(next));
  }

  void _showHint(ArTracking? hint) {
    final shown = state.hint;
    if (hint == shown) return;
    if (shown != null) {
      _quiet[shown]?.cancel();
      _quiet[shown] = Timer(kHintQuiet, () => _quiet.remove(shown));
    }
    state = state.copyWith(hint: hint, quietHint: _quiet.containsKey(hint));
    if (hint != null) _hold();
  }

  /// A hint is not replaced before [kHintMinimum]; then the latest one counts.
  void _hold() {
    _holding = Timer(kHintMinimum, () {
      _holding = null;
      _showHint(_trackingHint(_session.state));
    });
  }
}
