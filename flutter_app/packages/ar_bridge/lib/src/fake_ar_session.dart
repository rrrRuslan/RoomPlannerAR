import 'dart:async';
import 'dart:typed_data';

import 'ar_session.dart';
import 'ar_session_state.dart';
import 'fake_ar_editor.dart';

/// [ArSession] without a camera. Commands move the steps like the native side
/// and are recorded in [commands]; everything the phone decides (start,
/// tracking, progress, failures) is set with [emit].
///
/// Nothing happens by itself: after [scan] emit [SetupScanning] to end the
/// instruction.
class FakeArSession implements ArSession {
  FakeArSession({
    this._state = const ArSessionStarting(),
    this.snapshot,
    FakeArEditor? editor,
  }) : editor = editor ?? FakeArEditor();

  @override
  final FakeArEditor editor;

  /// Names of the called commands, in order.
  final List<String> commands = [];

  /// The answer of [startViewSnapshot] until the session drops it.
  Uint8List? snapshot;

  final _states = StreamController<ArSessionState>.broadcast();
  ArSessionState _state;

  bool get isClosed => _states.isClosed;

  @override
  ArSessionState get state => _state;

  @override
  Stream<ArSessionState> get states => _states.stream;

  void emit(ArSessionState state) {
    if (isClosed || state == _state) return;
    if (state is ArSessionFailed) snapshot = null;
    _state = state;
    _states.add(state);
  }

  /// A running session at [setup] with normal tracking.
  void emitSetup(SceneSetup setup, {ArTracking tracking = ArTracking.normal}) =>
      emit(ArSessionRunning(tracking: tracking, setup: setup));

  @override
  Future<void> scan() async {
    commands.add('scan');
    if (_canStart) emitSetup(const SetupInstruction());
  }

  @override
  Future<void> skip() async {
    commands.add('skip');
    if (_canStart) emitSetup(const SetupScanning(progressPercent: 0));
  }

  @override
  Future<void> confirm() async {
    commands.add('confirm');
    if (_state case ArSessionRunning(
      setup: SetupCompleted(),
      :final tracking,
    )) {
      emitSetup(const SetupReadyForPlacement(), tracking: tracking);
    }
  }

  @override
  Future<void> restart() async {
    commands.add('restart');
    if (_state case ArSessionRunning(
      setup: SetupInstruction() || SetupScanning(),
      :final tracking,
    )) {
      snapshot = null;
      emitSetup(
        SetupStartPosition(actionsEnabled: tracking == ArTracking.normal),
        tracking: tracking,
      );
    }
  }

  @override
  Future<void> retry() async {
    commands.add('retry');
    if (_state is! ArSessionFailed) return;
    editor.reset();
    emit(const ArSessionStarting());
  }

  @override
  Future<Uint8List?> startViewSnapshot() async => snapshot;

  @override
  Future<void> close() async {
    commands.add('close');
    snapshot = null;
    if (!isClosed) unawaited(_states.close());
    editor.close();
  }

  bool get _canStart => switch (_state) {
    ArSessionRunning(setup: SetupStartPosition(:final actionsEnabled)) =>
      actionsEnabled,
    _ => false,
  };
}
