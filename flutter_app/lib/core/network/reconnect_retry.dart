import 'dart:async';

import 'package:flutter/widgets.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/app_lifecycle.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';

part 'reconnect_retry.g.dart';

/// Shared "retry once after the connection is restored" mechanism (spec
/// `connectivity`, "Failed loads are retried after the connection is
/// restored").
///
/// A loader that failed **while offline** calls [register] with a key that
/// identifies the *data* (not the screen), e.g. `'catalog'`. When the
/// connection comes back (and the app is in the foreground; if the restore
/// happened in the background, after the return to the foreground) every
/// registered callback runs once, after which the registry is empty:
/// - the same key registered by several screens runs once (no duplicates);
/// - successful loads are never registered, so they are not repeated;
/// - a retry that fails while connected must show an error state and not
///   register again, so there is no loop; a retry that fails because the
///   connection dropped again registers itself for the next restore;
/// - user-started file downloads must not be registered.
///
/// One restore allows one attempt per key:
/// - if a loader fails while offline *after* the connection already came back
///   (the restore happened while its request was in flight), [register] starts
///   the retry at once, as long as this key has not had an attempt since that
///   restore; a second failure in the same restore waits for the next one;
/// - if a restore happens while a key's attempt is still running, the key is
///   not lost: it runs right after the current attempt ends.
///
/// State: the keys waiting for the next attempt.
@Riverpod(keepAlive: true)
class ReconnectRetry extends _$ReconnectRetry {
  final _pending = <String, FutureOr<void> Function()>{};
  final _running = <String>{};
  final _deferred = <String>{};
  final _attemptedInEpoch = <String, int>{};

  /// Number of restores seen in this session.
  int _epoch = 0;
  bool _runWhenForeground = false;

  @override
  Set<String> build() {
    ref.listen(isOnlineProvider, (previous, next) {
      final wasOffline = previous?.value == false;
      if (wasOffline && next.value == true) {
        _epoch++;
        _runOrWaitForForeground();
      }
    });
    ref.listen(appLifecycleProvider, (_, next) {
      if (next == AppLifecycleState.resumed && _runWhenForeground) {
        _runWhenForeground = false;
        _runPending();
      }
    });
    return const {};
  }

  bool get _foreground =>
      ref.read(appLifecycleProvider) == AppLifecycleState.resumed;

  /// Registers [retry] for the next restore, replacing a callback with the
  /// same [key]. If the connection is already back and this key has not been
  /// retried since the last restore, it starts immediately.
  void register(String key, FutureOr<void> Function() retry) {
    _pending[key] = retry;
    state = {..._pending.keys};
    final online = ref.read(isOnlineProvider).value ?? false;
    if (online && _epoch > 0 && _attemptedInEpoch[key] != _epoch) {
      _runOrWaitForForeground();
    }
  }

  /// Drops [key], e.g. when the data was loaded another way meanwhile.
  void unregister(String key) {
    _deferred.remove(key);
    if (_pending.remove(key) != null) state = {..._pending.keys};
  }

  void _runOrWaitForForeground() {
    if (_foreground) {
      _runPending();
    } else {
      _runWhenForeground = true;
    }
  }

  /// Runs what has not had an attempt in the current epoch. Public for tests.
  Future<void> flush() async => _runPending();

  void _runPending() {
    for (final key in [..._pending.keys]) {
      if (_attemptedInEpoch[key] != _epoch) _start(key);
    }
  }

  void _start(String key) {
    final retry = _pending[key];
    if (retry == null) return;
    if (_running.contains(key)) {
      _deferred.add(key); // runs when the current attempt ends
      return;
    }
    _pending.remove(key);
    state = {..._pending.keys};
    _attemptedInEpoch[key] = _epoch;
    _running.add(key);
    unawaited(_run(key, retry));
  }

  Future<void> _run(String key, FutureOr<void> Function() retry) async {
    try {
      await retry();
    } on Object catch (error) {
      // The loader owns its error state; a failure here is not retried.
      debugPrint('reconnect retry "$key" failed: ${error.runtimeType}');
    } finally {
      _running.remove(key);
      if (ref.mounted &&
          _deferred.remove(key) &&
          _attemptedInEpoch[key] != _epoch) {
        if (_foreground) {
          _start(key);
        } else {
          _runWhenForeground = true;
        }
      }
    }
  }
}
