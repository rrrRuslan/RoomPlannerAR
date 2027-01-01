import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/ar_placement/domain/editor_state.dart';
import 'package:room_planner_ar/features/ar_session/data/ar_session_provider.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';

part 'editor_controller.g.dart';

const kAddingDelay = Duration(milliseconds: 300);
const kNoticeDuration = Duration(seconds: 4);
const kRestoreHintDelay = Duration(seconds: 10);
const kRestoreHintMinimum = Duration(seconds: 1);

/// The editor of the AR session. Lives as long as the AR screen, also under the
/// catalog and in the background; the scene itself belongs to the native side.
@riverpod
class ArEditorController extends _$ArEditorController {
  late ArSession _session;
  Timer? _adding;
  Timer? _notice;
  Timer? _restore;
  Timer? _restoreShown;

  @override
  EditorState build() {
    _session = ref.watch(arSessionProvider);
    final subscriptions = [
      _session.states.listen(_onSession),
      _session.editor.states.listen(_onScene),
      _session.editor.events.listen(_onEvent),
    ];
    ref.onDispose(() {
      for (final subscription in subscriptions) {
        unawaited(subscription.cancel());
      }
      _adding?.cancel();
      _notice?.cancel();
      _restore?.cancel();
      _restoreShown?.cancel();
    });
    if (_limited(_session.state)) _restore = _restoreTimer();
    return EditorState(scene: _session.editor.state);
  }

  ArEditor get _editor => _session.editor;

  /// The model chosen in the catalog goes onto the reticle.
  Future<void> add(ReadyModel ready) async {
    if (!_inEditor(_session.state)) return;
    final model = ready.model;
    _clearNotice();
    state = state.copyWith(names: {...state.names, model.id: model.name});
    await _editor.addModel(
      ArModel(
        modelId: model.id,
        version: ready.version,
        filePath: ready.file.path,
        surface: ModelSurface.values.byName(model.surface.name),
        canHoldItems: model.canHoldItems,
        canBePlacedOnItem: model.canBePlacedOnItem,
      ),
    );
  }

  /// Also for the unavailable confirmation: then the hint about the surface.
  Future<void> confirm() async {
    if (await _editor.confirmPlacement() || !ref.mounted) return;
    if (state.scene.mode case EditorPending(:final surface)) {
      _show(EditorNotice.surfaceHint(surface));
    }
  }

  Future<void> remove() => _editor.cancelPlacement();
  Future<void> done() => _editor.done();
  Future<void> delete() => _editor.deleteSelected();

  bool _inEditor(ArSessionState session) =>
      session is ArSessionRunning && session.setup is SetupReadyForPlacement;

  bool _limited(ArSessionState session) =>
      _inEditor(session) &&
      (session as ArSessionRunning).tracking != ArTracking.normal;

  void _onScene(ArEditorState scene) {
    final before = state.scene.mode;
    state = state.copyWith(scene: scene);
    if (scene.mode is EditorLoading) {
      if (before is! EditorLoading) {
        _adding = Timer(kAddingDelay, () {
          state = state.copyWith(addingShown: true);
        });
      }
    } else {
      _adding?.cancel();
      if (state.addingShown) state = state.copyWith(addingShown: false);
    }
    // The hint is about the model on the reticle.
    if (scene.mode is! EditorPending && state.notice is SurfaceHintNotice) {
      _clearNotice();
    }
  }

  void _onEvent(ArEditorEvent event) {
    // The other events show in the state.
    if (event is ModelLoadFailed) _show(const EditorNotice.addFailed());
  }

  void _show(EditorNotice notice) {
    _notice?.cancel();
    state = state.copyWith(notice: notice);
    _notice = Timer(kNoticeDuration, _clearNotice);
  }

  void _clearNotice() {
    _notice?.cancel();
    if (state.notice != null) state = state.copyWith(notice: null);
  }

  void _onSession(ArSessionState session) {
    if (session is ArSessionStarting || session is ArSessionFailed) {
      _clearNotice();
    }
    if (_limited(session)) {
      if (!(_restore?.isActive ?? false) && !state.restoreHint) {
        _restore = _restoreTimer();
      }
    } else {
      _restore?.cancel();
      // A card that has just appeared stays long enough to be read.
      if (!(_restoreShown?.isActive ?? false)) _hideRestoreHint();
    }
  }

  Timer _restoreTimer() => Timer(kRestoreHintDelay, () async {
    final session = _session;
    final snapshot = await session.startViewSnapshot();
    if (!ref.mounted || !_limited(session.state)) return;
    state = state.copyWith(restoreHint: true, snapshot: snapshot);
    _restoreShown = Timer(kRestoreHintMinimum, () {
      if (!_limited(session.state)) _hideRestoreHint();
    });
  });

  void _hideRestoreHint() {
    if (state.restoreHint) {
      state = state.copyWith(restoreHint: false, snapshot: null);
    }
  }
}
