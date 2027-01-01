import 'dart:async';

import 'package:flutter/services.dart';

import 'ar_bridge_channels.dart';
import 'guided_capture.dart';
import 'guided_scan.dart';
import 'room_scan_state.dart';

/// One visit of the scan screen, opened by `ArBridge.openRoomScan`. Show an
/// `ArView` while it is open: the native side draws the camera there.
///
/// The native side keeps the screen on until the scan is completed or closed.
/// A command that does not fit the [state] does nothing, and none throws. In
/// tests and without a phone use `FakeRoomScan`
/// (`package:ar_bridge/testing.dart`).
abstract interface class RoomScan {
  /// The latest state; starts as [RoomScanStarting].
  RoomScanState get state;

  /// Changes of [state], without the current value. Ends with [close].
  Stream<RoomScanState> get states;

  /// The commands of the scan by corners; they do nothing in an automatic one.
  GuidedScan get guided;

  /// "Start" on the tips.
  Future<void> start();

  /// "Get Scan" or "Finish", while `RoomCapture.canFinish`. The result comes as a state.
  Future<void> finish();

  /// Retry and Restart: after a failure, an interruption or from the preview,
  /// a new scan from nothing. The tips come only if [start] was never used.
  Future<void> restart();

  /// Cancel, and every other exit: stops the camera and drops the scan. Safe to
  /// call twice.
  Future<void> close();
}

/// [RoomScan] over the plugin channels. The native side has one scan, so
/// opening another closes this one.
class ChannelRoomScan implements RoomScan {
  ChannelRoomScan(this._methods, EventChannel events, this._units) {
    unawaited(_current?.close());
    _current = this;
    // The native side handles "listen" before "openScan", so no state is lost.
    _events = events.receiveBroadcastStream().listen(
      (event) {
        final state = RoomScanState.fromWire(event);
        if (state != null) _update(state);
      },
      onError: (Object _) =>
          _update(const RoomScanStartFailed(RoomScanStartError.unknown)),
    );
    unawaited(_open());
  }

  static ChannelRoomScan? _current;

  final MethodChannel _methods;
  final ScanUnits _units;
  final _states = StreamController<RoomScanState>.broadcast();
  late final StreamSubscription<Object?> _events;
  RoomScanState _state = const RoomScanStarting();
  bool _tipsDone = false;

  @override
  late final GuidedScan guided = ChannelGuidedScan(_send);

  @override
  RoomScanState get state => _state;

  @override
  Stream<RoomScanState> get states => _states.stream;

  void _update(RoomScanState state) {
    if (_states.isClosed || state == _state) return;
    _state = state;
    _states.add(state);
  }

  Future<void> _open() async {
    try {
      await _methods.invokeMethod<void>(ArBridgeMethods.openScan, {
        'withTips': !_tipsDone,
        'units': _units.name,
      });
    } on MissingPluginException {
      _update(const RoomScanStartFailed(RoomScanStartError.notSupported));
    } on PlatformException catch (error) {
      _update(RoomScanStartFailed(RoomScanStartError.fromWire(error.code)));
    }
  }

  @override
  Future<void> start() async {
    if (_state is! RoomScanReady) return;
    _tipsDone = true;
    await _send(ArBridgeMethods.startScan);
  }

  @override
  Future<void> finish() => _send(ArBridgeMethods.finishScan);

  @override
  Future<void> restart() async {
    switch (_state) {
      case RoomScanStartFailed() ||
          RoomScanInterrupted() ||
          RoomScanProcessingFailed() ||
          RoomScanCompleted():
        if (_states.isClosed) return;
        _update(const RoomScanStarting());
        await _open();
      case RoomScanStarting() ||
          RoomScanReady() ||
          RoomScanRunning() ||
          RoomScanProcessing():
    }
  }

  @override
  Future<void> close() async {
    if (_states.isClosed) return;
    if (_current == this) _current = null;
    // Both start before the first await: later they would hit the scan that is
    // opened right after this one.
    final done = [_events.cancel(), _send(ArBridgeMethods.closeScan)];
    unawaited(_states.close());
    await Future.wait(done);
  }

  Future<Object?> _send(String method, [Object? arguments]) async {
    if (_states.isClosed) return null;
    try {
      return await _methods.invokeMethod<Object?>(method, arguments);
    } on Exception {
      // The state tells what is wrong; a command has nothing to add.
      return null;
    }
  }
}
