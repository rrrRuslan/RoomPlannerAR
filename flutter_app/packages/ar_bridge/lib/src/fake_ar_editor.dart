import 'dart:async';

import 'ar_editor.dart';
import 'ar_editor_state.dart';

/// [ArEditor] without a phone. Commands change the state like the native side
/// and are recorded in [commands]; what the user does with the phone is played
/// with [aim], [longPress], [move] and [rotate], anything else with [emit].
class FakeArEditor implements ArEditor {
  FakeArEditor({this._state = const ArEditorState()});

  /// Names of the called commands, in order.
  final List<String> commands = [];

  /// The models of all [addModel] calls, in order, also of the ignored ones.
  final List<ArModel> addedModels = [];

  /// Every following [addModel] ends with it instead of a pending model.
  ModelLoadError? loadError;

  /// Leaves the next models in [EditorLoading] until [finishLoading].
  bool holdLoading = false;

  final _states = StreamController<ArEditorState>.broadcast();
  final _events = StreamController<ArEditorEvent>.broadcast();
  ArEditorState _state;
  ArModel? _model;
  int _lastItem = 0;

  @override
  ArEditorState get state => _state;

  @override
  Stream<ArEditorState> get states => _states.stream;

  @override
  Stream<ArEditorEvent> get events => _events.stream;

  void emit(ArEditorState state, [ArEditorEvent? event]) {
    if (_states.isClosed) return;
    if (state != _state) {
      _state = state;
      _states.add(state);
    }
    if (event != null) _events.add(event);
  }

  /// The camera looks at a surface that fits or not; [canConfirm] is false for
  /// the first moments on it.
  void aim({required bool surfaceFits, bool? canConfirm}) {
    if (_state.mode case EditorPending(:final modelId, :final surface)) {
      _mode(
        EditorPending(
          modelId: modelId,
          surface: surface,
          surfaceFits: surfaceFits,
          canConfirm: canConfirm ?? surfaceFits,
        ),
      );
    }
  }

  void longPress(String itemId) {
    if (_state.mode is EditorIdle && _find(itemId) != null) {
      _mode(EditorSelected(itemId: itemId));
    }
  }

  /// The user moved a model and lifted the finger.
  void move(String itemId) {
    final model = _find(itemId);
    if (_state.mode is EditorIdle && model != null) {
      emit(_state, ModelMoved(model));
    }
  }

  /// The user rotated a model and lifted the fingers.
  void rotate(String itemId) {
    final model = _find(itemId);
    if (_state.mode is EditorIdle && model != null) {
      emit(_state, ModelRotated(model));
    }
  }

  void finishLoading() {
    final model = _model;
    if (_state.mode is! EditorLoading || model == null) return;
    final error = loadError;
    if (error == null) {
      return _mode(
        EditorPending(
          modelId: model.modelId,
          surface: model.surface,
          surfaceFits: false,
          canConfirm: false,
        ),
      );
    }
    emit(
      ArEditorState(placed: _state.placed),
      ModelLoadFailed(
        modelId: model.modelId,
        version: model.version,
        error: error,
      ),
    );
  }

  /// The scene of a new session.
  void reset() => emit(const ArEditorState());

  void close() {
    unawaited(_states.close());
    unawaited(_events.close());
  }

  @override
  Future<void> addModel(ArModel model) async {
    commands.add('addModel');
    addedModels.add(model);
    if (_state.mode is! EditorIdle) return;
    _model = model;
    _mode(EditorLoading(modelId: model.modelId));
    if (!holdLoading) finishLoading();
  }

  @override
  Future<bool> confirmPlacement() async {
    commands.add('confirmPlacement');
    if (_state.mode case EditorPending(canConfirm: true)) {
      final placed = PlacedModel(
        itemId: 'item-${++_lastItem}',
        modelId: (_state.mode as EditorPending).modelId,
        version: _model?.version ?? 1,
      );
      emit(
        ArEditorState(placed: [..._state.placed, placed]),
        ModelPlaced(placed),
      );
      return true;
    }
    return false;
  }

  @override
  Future<void> cancelPlacement() async {
    commands.add('cancelPlacement');
    if (_state.mode is EditorPending || _state.mode is EditorLoading) {
      _mode(const EditorIdle());
    }
  }

  @override
  Future<void> done() async {
    commands.add('done');
    if (_state.mode is EditorSelected) _mode(const EditorIdle());
  }

  @override
  Future<void> deleteSelected() async {
    commands.add('deleteSelected');
    if (_state.mode case EditorSelected(:final itemId)) {
      final model = _find(itemId);
      emit(
        ArEditorState(
          placed: [
            for (final other in _state.placed)
              if (other.itemId != itemId) other,
          ],
        ),
        model == null ? null : ModelDeleted(model),
      );
    }
  }

  PlacedModel? _find(String itemId) =>
      _state.placed.where((model) => model.itemId == itemId).firstOrNull;

  void _mode(EditorMode mode) =>
      emit(ArEditorState(placed: _state.placed, mode: mode));
}
