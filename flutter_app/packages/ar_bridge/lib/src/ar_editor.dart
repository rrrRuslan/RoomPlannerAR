import 'dart:async';

import 'package:flutter/services.dart';

import 'ar_bridge_channels.dart';
import 'ar_editor_state.dart';

/// The editor of an `ArSession`: placing catalog models in the room. It works
/// from `SetupReadyForPlacement` on; before that the commands do nothing.
///
/// Selecting (long press), moving (one finger) and rotating (two fingers) are
/// gestures inside of `ArView`; Dart gets their results. A command that does
/// not fit the [state] does nothing, and no command throws. With limited
/// tracking the native side hides the models and ignores the gestures, and the
/// state stays. In tests use `FakeArSession.editor`.
abstract interface class ArEditor {
  /// The latest state. After a failure of the session it still has the models,
  /// for the warning before Retry; `ArSession.retry` clears it.
  ArEditorState get state;

  /// Changes of [state], without the current value.
  Stream<ArEditorState> get states;

  Stream<ArEditorEvent> get events;

  /// From [EditorIdle]: opens the file and puts the model on the reticle.
  /// A failure is a [ModelLoadFailed].
  Future<void> addModel(ArModel model);

  /// Places the pending model where the reticle is. False when it was not
  /// possible: show the hint to find a surface.
  Future<bool> confirmPlacement();

  /// Removes the pending model, also one that is still loading.
  Future<void> cancelPlacement();

  /// "Done": nothing is selected any more.
  Future<void> done();

  /// Deletes the selected model, without a question.
  Future<void> deleteSelected();
}

/// [ArEditor] over the plugin channels; belongs to one `ChannelArSession`,
/// which passes the messages of the native side to [onUpdate].
class ChannelArEditor implements ArEditor {
  ChannelArEditor(this._methods);

  final MethodChannel _methods;
  final _states = StreamController<ArEditorState>.broadcast();
  final _events = StreamController<ArEditorEvent>.broadcast();
  ArEditorState _state = const ArEditorState();

  @override
  ArEditorState get state => _state;

  @override
  Stream<ArEditorState> get states => _states.stream;

  @override
  Stream<ArEditorEvent> get events => _events.stream;

  /// One message has the whole state and at most one event.
  void onUpdate(Object? wire) {
    if (wire is! Map) return;
    final state = ArEditorState.fromWire(wire);
    if (state != null) _update(state);
    final event = ArEditorEvent.fromWire(wire['event']);
    if (event != null) _emit(event);
  }

  void reset() => _update(const ArEditorState());

  void close() {
    unawaited(_states.close());
    unawaited(_events.close());
  }

  void _update(ArEditorState state) {
    if (_states.isClosed || state == _state) return;
    _state = state;
    _states.add(state);
  }

  void _emit(ArEditorEvent event) {
    if (!_events.isClosed) _events.add(event);
  }

  @override
  Future<void> addModel(ArModel model) async {
    if (_states.isClosed) return;
    void fail(ModelLoadError error) => _emit(
      ModelLoadFailed(
        modelId: model.modelId,
        version: model.version,
        error: error,
      ),
    );
    try {
      await _methods.invokeMethod<void>(
        ArBridgeMethods.addModel,
        model.toWire(),
      );
    } on MissingPluginException {
      fail(ModelLoadError.notSupported);
    } on PlatformException catch (error) {
      fail(
        ModelLoadError.values.asNameMap()[error.code] ?? ModelLoadError.unknown,
      );
    }
  }

  @override
  Future<bool> confirmPlacement() async =>
      await _send<bool>(ArBridgeMethods.confirmPlacement) ?? false;

  @override
  Future<void> cancelPlacement() =>
      _send<void>(ArBridgeMethods.cancelPlacement);

  @override
  Future<void> done() => _send<void>(ArBridgeMethods.done);

  @override
  Future<void> deleteSelected() => _send<void>(ArBridgeMethods.deleteSelected);

  Future<T?> _send<T>(String method) async {
    if (_states.isClosed) return null;
    try {
      return await _methods.invokeMethod<T>(method);
    } on Exception {
      return null;
    }
  }
}
