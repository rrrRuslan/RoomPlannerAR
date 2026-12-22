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
/// State: the keys waiting for the next restore.
@Riverpod(keepAlive: true)
class ReconnectRetry extends _$ReconnectRetry {
  final _pending = <String, FutureOr<void> Function()>{};
  final _running = <String>{};
  bool _flushWhenForeground = false;

  @override
  Set<String> build() {
    ref.listen(isOnlineProvider, (previous, next) {
      final wasOffline = previous?.value == false;
      if (wasOffline && next.value == true) _onRestored();
    });
    ref.listen(appLifecycleProvider, (_, next) {
      if (next == AppLifecycleState.resumed && _flushWhenForeground) {
        _flushWhenForeground = false;
        unawaited(flush());
      }
    });
    return const {};
  }

  /// Registers [retry] for the next restore, replacing a callback with the
  /// same [key].
  void register(String key, FutureOr<void> Function() retry) {
    _pending[key] = retry;
    state = {..._pending.keys};
  }

  /// Drops [key], e.g. when the data was loaded another way meanwhile.
  void unregister(String key) {
    if (_pending.remove(key) != null) state = {..._pending.keys};
  }

  void _onRestored() {
    if (ref.read(appLifecycleProvider) == AppLifecycleState.resumed) {
      unawaited(flush());
    } else {
      _flushWhenForeground = true;
    }
  }

  /// Runs and clears everything registered. Public for tests.
  Future<void> flush() async {
    final batch = {..._pending}
      ..removeWhere((key, _) => _running.contains(key));
    if (batch.isEmpty) return;
    batch.keys.forEach(_pending.remove);
    state = {..._pending.keys};
    await Future.wait(
      batch.entries.map((entry) async {
        _running.add(entry.key);
        try {
          await entry.value();
        } on Object catch (error) {
          // The loader owns its error state; a failure here is not retried.
          debugPrint(
            'reconnect retry "${entry.key}" failed: ${error.runtimeType}',
          );
        } finally {
          _running.remove(entry.key);
        }
      }),
    );
  }
}
