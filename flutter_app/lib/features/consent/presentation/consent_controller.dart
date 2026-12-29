import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/analytics/collection.dart';
import 'package:room_planner_ar/features/consent/data/consent_store.dart';
import 'package:room_planner_ar/features/consent/domain/consent.dart';

part 'consent_controller.g.dart';

/// The consent decision: read once per process, changed by the consent screen
/// and the "Privacy" switch.
@Riverpod(keepAlive: true)
class Consent extends _$Consent {
  ConsentRecord? _record;
  bool _saving = false;

  /// The writes of the record, one after another.
  Future<void> _writes = Future.value();

  /// Saved withdrawals. A start asked for before one of them is not run.
  int _withdrawals = 0;

  /// The cleanup threw: nothing is collected until the next launch.
  bool _cleanupFailed = false;

  /// The mark stayed only because it could not be removed: nothing is left.
  bool _staleMark = false;

  /// The calls of the collection, one after another. They are not awaited by
  /// the screens: the app does not wait for an SDK.
  Future<void> _collection = Future.value();

  CollectionControl get _control => ref.read(collectionControlProvider);

  @override
  Future<ConsentDecision> build() async {
    _record = await ref.read(consentStoreProvider).read();
    final launch = _record;
    _queue(() => _resume(launch));
    return _decision;
  }

  ConsentDecision get _decision => switch (_record) {
    null => ConsentDecision.unanswered,
    ConsentRecord(granted: true) => ConsentDecision.granted,
    _ => ConsentDecision.denied,
  };

  /// Saves the answer and starts or stops the collection. `false` when it is
  /// not saved: the decision before it then holds, and without one nothing is
  /// collected.
  Future<bool> save({required bool granted}) async {
    await future;
    if (_saving) return false;
    _saving = true;
    final withdrawn = !granted && (_record?.granted ?? false);
    // At once, before anything is written.
    if (withdrawn) _control.accept(accepted: false);
    final bool wasGranted;
    final bool saved;
    try {
      (wasGranted, saved) = await _exclusively(() async {
        final before = _record;
        final next = ConsentRecord(
          granted: granted,
          cleanupPending: withdrawn || (before?.cleanupPending ?? false),
        );
        try {
          await ref.read(consentStoreProvider).write(next);
        } on Exception catch (error) {
          debugPrint('consent: not saved: ${error.runtimeType}');
          return (false, false);
        }
        _record = next;
        if (withdrawn) {
          _withdrawals++;
          _staleMark = false;
        }
        return (before?.granted ?? false, true);
      });
    } finally {
      _saving = false;
    }
    if (!saved) {
      if (withdrawn && !_cleanupFailed) _control.accept(accepted: true);
      return false;
    }
    state = AsyncData(_decision);
    if (granted && !wasGranted) {
      _start(fresh: true);
    } else if (withdrawn) {
      _queue(_control.stop);
    }
    return true;
  }

  /// At launch: what an earlier withdrawal left is deleted, then a saved
  /// consent starts the collection.
  Future<void> _resume(ConsentRecord? launch) async {
    if (launch == null) return;
    if (launch.cleanupPending) await _cleanUp();
    // An answer given meanwhile starts or stops by itself.
    if (launch.granted) await _startIfStillGranted(fresh: false, after: 0);
  }

  Future<void> _cleanUp() async {
    final bool clean;
    try {
      clean = await _control.cleanUp();
    } on Object catch (error) {
      // ADR-013 does not say: the mark stays and nothing is collected.
      _cleanupFailed = true;
      debugPrint('consent: cleanup: ${error.runtimeType}');
      return;
    }
    if (!clean) return;
    await _exclusively(() async {
      // A withdrawal made meanwhile needs a cleanup of its own.
      if (_withdrawals > 0) return;
      final record = ConsentRecord(granted: _record!.granted);
      try {
        await ref.read(consentStoreProvider).write(record);
        _record = record;
      } on Exception catch (error) {
        // Cleaned again at the next launch.
        _staleMark = true;
        debugPrint('consent: mark not removed: ${error.runtimeType}');
      }
    });
  }

  void _start({required bool fresh}) {
    final after = _withdrawals;
    _queue(() => _startIfStillGranted(fresh: fresh, after: after));
  }

  /// Starts unless there was a withdrawal since [after] of them.
  Future<void> _startIfStillGranted({
    required bool fresh,
    required int after,
  }) async {
    // A withdrawal that is being written is waited for, also one that began
    // while waiting.
    Future<void> writes;
    do {
      writes = _writes;
      await writes;
    } while (!identical(writes, _writes));
    if (_cleanupFailed || _withdrawals != after) return;
    if (!(_record?.granted ?? false)) return;
    // At launch `start` alone takes what it takes.
    if (fresh) _control.accept(accepted: true);
    await _control.start(
      fresh: fresh,
      cleanupPending: _record!.cleanupPending && !_staleMark,
    );
  }

  Future<T> _exclusively<T>(Future<T> Function() write) {
    final done = _writes.then((_) => write());
    _writes = done.then((_) {}, onError: (Object _) {});
    return done;
  }

  void _queue(Future<void> Function() call) {
    _collection = _collection.then((_) async {
      try {
        await call();
      } on Object catch (error) {
        debugPrint('consent: collection: ${error.runtimeType}');
      }
    });
  }
}
