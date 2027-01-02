import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/no_backup_directory.dart';
import 'package:room_planner_ar/core/storage/local_flag.dart';
import 'package:room_planner_ar/features/onboarding/domain/editor_tip.dart';

part 'editor_tip_marks.g.dart';

/// Set by "Start" of a set, for this installation.
@riverpod
LocalFlag editorTipMark(Ref ref, EditorTipSet set) =>
    FileFlag(excludedDirectory, 'editor-tips-${set.name}');

/// The sets that are not to be shown any more.
@riverpod
class CompletedEditorTips extends _$CompletedEditorTips {
  @override
  Future<Set<EditorTipSet>> build() async {
    final marks = {
      for (final set in EditorTipSet.values)
        set: ref.watch(editorTipMarkProvider(set)),
    };
    return {
      for (final MapEntry(:key, :value) in marks.entries)
        if (await value.isSet()) key,
    };
  }

  /// At once for this screen, also when the mark cannot be written.
  void complete(EditorTipSet set) {
    unawaited(ref.read(editorTipMarkProvider(set)).set(true));
    state = AsyncData({...?state.value, set});
  }
}
