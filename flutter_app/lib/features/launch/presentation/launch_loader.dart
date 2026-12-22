import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/core/platform/app_lifecycle.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/features/launch/data/launch_cache.dart';
import 'package:room_planner_ar/features/launch/data/launch_providers.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/domain/launch_snapshot.dart';
import 'package:room_planner_ar/features/launch/domain/part_validator.dart';

part 'launch_loader.g.dart';

/// Attempt deadline (`app-launch`, "Launch loading state").
const launchAttemptTimeout = Duration(seconds: 10);

/// How long the first connection verdict and a late "connection lost" event
/// are awaited (`design.md`, A2).
const connectionWait = Duration(seconds: 1);

/// Key of the launch data in the shared reconnect-retry mechanism.
const launchReconnectKey = 'launch-data';

/// The one loader of the launch data (`design.md`, sections 2 and 6): one
/// active attempt per app, shared by the launch screens, the catalog and the
/// guide ("Retry" while an attempt runs joins it).
///
/// Per attempt every part that is not fresh yet is requested once, with a
/// deadline of 10 s on the monotonic clock. All results are applied together.
@Riverpod(keepAlive: true)
class LaunchLoader extends _$LaunchLoader {
  Future<void>? _active;
  bool _started = false;

  /// Valid stored copy of each part with its parsed document, read once per
  /// session. A request waits only for the record of its own part.
  final _storedReads = <LaunchPart, Future<_Stored?>>{};

  /// The reads that have finished, for the moments when waiting is not allowed.
  final _storedDone = <LaunchPart, _Stored?>{};

  @override
  LaunchSnapshot build() => const LaunchSnapshot();

  /// Cold start: the first attempt, once per process.
  Future<void> start() {
    if (_started) return _active ?? Future.value();
    return _run();
  }

  /// "Retry" (or the automatic retry): a new attempt, or the running one.
  /// Both entries share [_run], so at most one attempt is active.
  Future<void> retry() => _run();

  Future<void> _run() {
    final running = _active;
    if (running != null) return running; // join, never a second attempt
    // A "Retry" that comes before `start` is the first attempt of the session.
    _started = true;
    late final Future<void> attempt;
    attempt = _attempt().whenComplete(() {
      // Only the attempt that owns the slot clears it, and the slot is free
      // before the reconnect registration below can start the next one.
      if (identical(_active, attempt)) _active = null;
      if (ref.mounted) _registerReconnect();
    });
    return _active = attempt;
  }

  /// One more attempt after the connection returns, only by the rule of
  /// `design.md` (section 2, row 6 of the result table): some part is missing
  /// because there was no connection, and there is a catalog or its missing
  /// parts failed offline. Anything else (a server failure) waits for
  /// "Retry". Decided again after every attempt, also a manual one.
  void _registerReconnect() {
    final retries = ref.read(reconnectRetryProvider.notifier);
    if (state.retriesAfterReconnect) {
      retries.register(launchReconnectKey, _run);
    } else {
      retries.unregister(launchReconnectKey);
    }
  }

  Future<void> _attempt() async {
    // The old registration is obsolete: the outcome of this attempt decides.
    ref.read(reconnectRetryProvider.notifier).unregister(launchReconnectKey);
    final monotonic = ref.read(monotonicClockProvider);
    final startedAt = monotonic();
    bool pastDeadline() => monotonic() - startedAt >= launchAttemptTimeout;
    state = state.copyWith(attempt: AttemptStatus.running);

    final deadline = Completer<void>();
    void expireIfDue() {
      if (!deadline.isCompleted && pastDeadline()) deadline.complete();
    }

    final timer = Timer(launchAttemptTimeout, () {
      if (!deadline.isCompleted) deadline.complete();
    });
    // The timer may not fire while the app sleeps; the clock does not stop,
    // so check it again on the return to the foreground.
    final lifecycle = ref.listen(appLifecycleProvider, (_, next) {
      if (next == AppLifecycleState.resumed) expireIfDue();
    });
    final watch = _ConnectionWatch(ref.read(isOnlineProvider).value == false);
    final connection = ref.listen(isOnlineProvider, (_, next) {
      watch.onState(next.value);
    });

    final cancel = CancelToken();
    final fresh = {
      for (final part in LaunchPart.values)
        if (state.part(part).freshness == PartFreshness.fresh)
          part: state.part(part),
    };
    final todo = [
      for (final part in LaunchPart.values)
        if (!fresh.containsKey(part)) part,
    ];
    try {
      final results = <LaunchPart, _Outcome>{};

      Future<void> work() async {
        final online = await _online();
        watch.onState(online);
        if (!online) {
          for (final part in todo) {
            watch.fail(part);
            results[part] = const _Failed();
          }
          return;
        }
        await Future.wait([
          for (final part in todo)
            _loadPart(part, cancel, watch).then((outcome) {
              // An answer that came after the deadline is discarded even if
              // the timer has not fired yet (a sleeping app).
              if (pastDeadline()) {
                watch.fail(part);
                results[part] = const _Failed();
              } else {
                results[part] = outcome;
              }
            }),
        ]);
      }

      await Future.any([work(), deadline.future]);
      cancel.cancel();
      // A read that is still going after the deadline does not hold the
      // attempt: that part simply has no copy.
      final stored = {
        for (final part in LaunchPart.values)
          part: await Future.any([
            _storedOf(part),
            deadline.future.then((_) => _storedDone[part]),
          ]),
      };

      final parts = <LaunchPart, PartState>{...fresh};
      for (final part in todo) {
        var outcome = results[part];
        if (outcome == null) {
          // Did not finish by the deadline.
          watch.fail(part);
          outcome = const _Failed();
        }
        switch (outcome) {
          case _Fresh(:final body, :final json, :final etag):
            parts[part] = PartState(freshness: PartFreshness.fresh, json: json);
            final copy = _Stored(CachedPart(body: body, etag: etag), json);
            _storedReads[part] = Future.value(copy);
            _storedDone[part] = copy;
            _persist(part, body, etag);
          case _NotModified():
            parts[part] = PartState(
              freshness: PartFreshness.fresh,
              json: stored[part]!.json,
            );
          case _Failed(:final answered):
            // Without an answer decided now: "from the failure of the part to
            // the end of the attempt" (design.md, section 6).
            parts[part] = _fallback(
              stored[part],
              answered ? PartFailure.server : watch.reasonFor(part),
            );
        }
      }
      state = state.copyWith(
        parts: parts,
        attempt: AttemptStatus.finished,
        attemptsFinished: state.attemptsFinished + 1,
      );
    } on Object catch (error) {
      // Whatever went wrong, the attempt ends and says so: the parts that are
      // not fresh fail with `server`, their stored copies are kept.
      if (kDebugMode) debugPrint('launch attempt failed: ${error.runtimeType}');
      cancel.cancel();
      state = state.copyWith(
        parts: {
          ...fresh,
          for (final part in todo)
            part: _fallback(_storedDone[part], PartFailure.server),
        },
        attempt: AttemptStatus.finished,
        attemptsFinished: state.attemptsFinished + 1,
      );
    } finally {
      timer.cancel();
      lifecycle.close();
      connection.close();
      watch.close();
    }
  }

  PartState _fallback(_Stored? stored, PartFailure why) => PartState(
    freshness: stored == null ? PartFreshness.missing : PartFreshness.cached,
    failure: why,
    json: stored?.json,
  );

  Future<bool> _online() async {
    final known = ref.read(isOnlineProvider);
    if (known.hasValue) return known.requireValue;
    try {
      return await ref
          .read(isOnlineProvider.future)
          .timeout(connectionWait, onTimeout: () => true);
    } on Object {
      return true;
    }
  }

  Future<_Stored?> _storedOf(LaunchPart part) =>
      _storedReads[part] ??= _readStored(part).then((value) {
        _storedDone[part] = value;
        return value;
      });

  Future<_Stored?> _readStored(LaunchPart part) async {
    try {
      final cache = await ref.read(launchCacheProvider.future);
      final value = await cache.read(part);
      if (value == null) return null;
      // A damaged record is as good as none (and has no ETag). Parsed once
      // here; the result is reused for 304 and for fallbacks.
      final check = await validatePartOffMainIsolate(part, value.body);
      return check.json == null ? null : _Stored(value, check.json!);
    } on Object catch (error) {
      if (kDebugMode) {
        debugPrint('launch cache unreadable: ${error.runtimeType}');
      }
      return null;
    }
  }

  Future<_Outcome> _loadPart(
    LaunchPart part,
    CancelToken cancel,
    _ConnectionWatch watch,
  ) async {
    final stored = await _storedOf(part);
    final RemoteResult result;
    try {
      result = await ref
          .read(launchRemoteProvider)
          .fetch(part, etag: stored?.cached.etag, cancelToken: cancel);
    } on Object {
      watch.fail(part);
      return const _Failed();
    }
    switch (result) {
      case RemoteOk(:final body, :final etag):
        final check = await validatePartOffMainIsolate(part, body);
        if (check.json == null) return const _Failed(answered: true);
        return _Fresh(body, check.json!, etag);
      case RemoteNotModified():
        // Only a request with `If-None-Match` and a stored copy can end here.
        if (stored?.cached.etag != null) return const _NotModified();
        return const _Failed(answered: true);
      case RemoteStatus(:final status, :final retryAfter):
        if (kDebugMode) {
          debugPrint(
            'launch ${part.operationId}: status $status'
            '${retryAfter == null ? '' : ', retry-after $retryAfter'}',
          );
        }
        // The server answered: the cause is `server` whatever the connection
        // does later in this attempt (`design.md`, table 2.1).
        return const _Failed(answered: true);
      case RemoteOversize():
        return const _Failed(answered: true);
      case RemoteCancelled():
        watch.fail(part);
        return const _Failed();
      case RemoteNetworkError():
        // The socket error often arrives before the platform reports the
        // lost connection: wait a moment for it. The verdict is taken at the
        // end of the attempt, so a later change still counts.
        watch.fail(part);
        await watch.waitForOffline(part, connectionWait);
        return const _Failed();
    }
  }

  /// Writing does not delay the launch; a failure leaves the old record.
  void _persist(LaunchPart part, Uint8List body, String? etag) {
    unawaited(() async {
      try {
        final cache = await ref.read(launchCacheProvider.future);
        await cache.write(part, body, etag);
      } on Object catch (error) {
        if (kDebugMode) {
          debugPrint(
            'launch ${part.operationId}: cache_write_failed '
            '${error.runtimeType}',
          );
        }
      }
    }());
  }
}

/// A stored copy that passed the check, with its parsed document.
final class _Stored {
  const _Stored(this.cached, this.json);
  final CachedPart cached;
  final Map<String, dynamic> json;
}

/// The connection state against the failures of one attempt: a part is
/// `offline` when the state was "none" at its failure, or became "none" after
/// it and before the end of the attempt (`design.md`, section 6). A loss that
/// ended before the failure does not count.
class _ConnectionWatch {
  _ConnectionWatch(this._offlineNow);

  bool _offlineNow;
  final _failed = <LaunchPart>{};
  final _offline = <LaunchPart>{};
  final _waiters = <Completer<void>>[];

  void onState(bool? online) {
    if (online == null) return;
    _offlineNow = !online;
    if (!online) {
      _offline.addAll(_failed);
      for (final waiter in _waiters) {
        if (!waiter.isCompleted) waiter.complete();
      }
      _waiters.clear();
    }
  }

  void fail(LaunchPart part) {
    _failed.add(part);
    if (_offlineNow) _offline.add(part);
  }

  /// Waits until the part is known to be offline, but not longer than [max].
  Future<void> waitForOffline(LaunchPart part, Duration max) async {
    if (_offline.contains(part)) return;
    final waiter = Completer<void>();
    _waiters.add(waiter);
    final timer = Timer(max, () {
      if (!waiter.isCompleted) waiter.complete();
    });
    await waiter.future;
    timer.cancel();
  }

  PartFailure reasonFor(LaunchPart part) =>
      _offline.contains(part) ? PartFailure.offline : PartFailure.server;

  void close() {
    for (final waiter in _waiters) {
      if (!waiter.isCompleted) waiter.complete();
    }
    _waiters.clear();
  }
}

sealed class _Outcome {
  const _Outcome();
}

final class _Fresh extends _Outcome {
  const _Fresh(this.body, this.json, this.etag);
  final Uint8List body;
  final Map<String, dynamic> json;
  final String? etag;
}

final class _NotModified extends _Outcome {
  const _NotModified();
}

/// [answered]: a complete HTTP answer (or its body) was unusable. Then the
/// cause is always `server`. Without an answer (socket error, deadline, no
/// connection) the connection state decides.
final class _Failed extends _Outcome {
  const _Failed({this.answered = false});
  final bool answered;
}
