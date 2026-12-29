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

  /// The calls of the collection, one after another. They are not awaited by
  /// the screens: the app does not wait for an SDK.
  Future<void> _collection = Future.value();

  CollectionControl get _control => ref.read(collectionControlProvider);

  @override
  Future<ConsentDecision> build() async {
    _record = await ref.read(consentStoreProvider).read();
    _queue(_resume);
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
    final before = _record;
    final withdrawn = !granted && (before?.granted ?? false);
    if (withdrawn) _control.accept(accepted: false);
    final next = ConsentRecord(
      granted: granted,
      cleanupPending: withdrawn || (before?.cleanupPending ?? false),
    );
    try {
      await ref.read(consentStoreProvider).write(next);
    } on Exception catch (error) {
      debugPrint('consent: not saved: ${error.runtimeType}');
      if (withdrawn) _control.accept(accepted: true);
      return false;
    } finally {
      _saving = false;
    }
    _record = next;
    state = AsyncData(_decision);
    if (granted && !(before?.granted ?? false)) {
      _queue(() async {
        _control.accept(accepted: true);
        await _control.start(fresh: true, cleanupPending: next.cleanupPending);
      });
    } else if (withdrawn) {
      _queue(_control.stop);
    }
    return true;
  }

  /// At launch: what an earlier withdrawal left is deleted, then a saved
  /// consent starts the collection.
  Future<void> _resume() async {
    final launch = _record;
    if (launch == null) return;
    var pending = launch.cleanupPending;
    if (pending && await _control.cleanUp()) {
      pending = false;
      // The answer may have changed meanwhile: only the mark goes.
      final record = ConsentRecord(granted: _record!.granted);
      _record = record;
      await ref.read(consentStoreProvider).write(record);
    }
    // An answer given meanwhile starts or stops by itself.
    if (launch.granted && _record!.granted) {
      await _control.start(fresh: false, cleanupPending: pending);
    }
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
