import 'dart:typed_data';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:freezed_annotation/freezed_annotation.dart';

part 'editor_state.freezed.dart';

/// A message of the editor that goes away by itself (`ar-editor.md`, 4).
@freezed
sealed class EditorNotice with _$EditorNotice {
  /// The confirmation was tapped while it is not available.
  const factory EditorNotice.surfaceHint(ModelSurface surface) =
      SurfaceHintNotice;

  /// The chosen model cannot be shown in the scene.
  const factory EditorNotice.addFailed() = AddFailedNotice;
}

/// What the editor shows besides the session: the scene of the native side and
/// what the screen itself holds for a moment.
@freezed
abstract class EditorState with _$EditorState {
  const factory EditorState({
    required ArEditorState scene,
    EditorNotice? notice,

    /// The file has been loading long enough to say so.
    @Default(false) bool addingShown,

    /// Tracking has been limited for long: "return to your starting position".
    @Default(false) bool restoreHint,

    /// The view from the starting position; only in memory.
    Uint8List? snapshot,

    /// Names of the added models by model id.
    @Default({}) Map<String, String> names,
  }) = _EditorState;
}
