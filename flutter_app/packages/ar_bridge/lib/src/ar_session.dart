import 'dart:async';

import 'package:flutter/services.dart';

import 'ar_bridge_channels.dart';
import 'ar_editor.dart';
import 'ar_session_state.dart';

/// The AR session of one design screen, opened by `ArBridge.openSession`. Show
/// an `ArView` while it is open: the native side draws the camera and the grid
/// there.
///
/// The native side keeps the step and the progress through the background and
/// calls, and keeps the screen on until [close]. Commands that do not fit the
/// current step do nothing. In tests and without a phone use `FakeArSession`
/// (`package:ar_bridge/testing.dart`).
abstract interface class ArSession {
  /// The latest state; starts as [ArSessionStarting].
  ArSessionState get state;

  /// Changes of [state], without the current value. Ends with [close].
  Stream<ArSessionState> get states;

  /// Placing models, from `SetupReadyForPlacement` on.
  ArEditor get editor;

  /// Instruction for 5 seconds, then the grid.
  Future<void> scan();

  /// The grid at once.
  Future<void> skip();

  /// OK after "Success".
  Future<void> confirm();

  /// From the instruction or the scan back to the start position with 0 %. The
  /// editor has no restart.
  Future<void> restart();

  /// After [ArSessionFailed]: a new session from the start position.
  Future<void> retry();

  /// JPEG of what the camera saw when the user left the start position, or null.
  /// It lives only in memory and is gone after [restart], [retry], a failure
  /// and [close]: never write it to a file, a log or a report.
  Future<Uint8List?> startViewSnapshot();

  /// Stops the camera and deletes the snapshot. Safe to call twice.
  Future<void> close();
}

/// [ArSession] over the plugin channels. The native side has one session, so
/// opening another closes this one.
class ChannelArSession implements ArSession {
  ChannelArSession(this._methods, EventChannel events) {
    unawaited(_current?.close());
    _current = this;
    // The native side handles "listen" before "openSession", so no state is lost.
    _events = events.receiveBroadcastStream().listen(
      (event) {
        if (event case {'editor': final update}) {
          return _editor.onUpdate(update);
        }
        final state = ArSessionState.fromWire(event);
        if (state != null) _update(state);
      },
      onError: (Object _) =>
          _update(const ArSessionFailed(ArSessionError.unknown)),
    );
    unawaited(_open());
  }

  static ChannelArSession? _current;

  final MethodChannel _methods;
  final _states = StreamController<ArSessionState>.broadcast();
  late final _editor = ChannelArEditor(_methods);
  late final StreamSubscription<Object?> _events;
  ArSessionState _state = const ArSessionStarting();

  @override
  ArSessionState get state => _state;

  @override
  Stream<ArSessionState> get states => _states.stream;

  @override
  ArEditor get editor => _editor;

  void _update(ArSessionState state) {
    if (_states.isClosed || state == _state) return;
    _state = state;
    _states.add(state);
  }

  Future<void> _open() async {
    try {
      await _methods.invokeMethod<void>(ArBridgeMethods.openSession);
    } on Exception {
      // Also a platform without a session yet (MissingPluginException).
      _update(const ArSessionFailed(ArSessionError.unknown));
    }
  }

  @override
  Future<void> scan() => _send(ArBridgeMethods.scan);

  @override
  Future<void> skip() => _send(ArBridgeMethods.skip);

  @override
  Future<void> confirm() => _send(ArBridgeMethods.confirm);

  @override
  Future<void> restart() => _send(ArBridgeMethods.restart);

  @override
  Future<void> retry() async {
    if (_states.isClosed || _state is! ArSessionFailed) return;
    _editor.reset();
    _update(const ArSessionStarting());
    await _open();
  }

  @override
  Future<Uint8List?> startViewSnapshot() =>
      _send<Uint8List>(ArBridgeMethods.startViewSnapshot);

  @override
  Future<void> close() async {
    if (_states.isClosed) return;
    if (_current == this) _current = null;
    // Both start before the first await: later they would hit the session that
    // is opened right after this one.
    final done = [_events.cancel(), _send<void>(ArBridgeMethods.closeSession)];
    unawaited(_states.close());
    _editor.close();
    await Future.wait(done);
  }

  Future<T?> _send<T>(String method) async {
    if (_states.isClosed) return null;
    try {
      return await _methods.invokeMethod<T>(method);
    } on Exception {
      // The state tells what is wrong; a command has nothing to add.
      return null;
    }
  }
}
