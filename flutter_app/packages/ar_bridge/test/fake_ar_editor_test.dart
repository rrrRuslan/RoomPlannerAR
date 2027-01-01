import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter_test/flutter_test.dart';

const mirror = ArModel(
  modelId: 'mirror',
  version: 1,
  filePath: '/models/mirror.usdz',
  surface: ModelSurface.wall,
);

void main() {
  test('arPlacement_editorActionPanel_fakeWalksThroughEveryState', () async {
    final editor = FakeArSession().editor;
    final modes = <EditorMode>[];
    final events = <ArEditorEvent>[];
    editor.states.listen((state) => modes.add(state.mode));
    editor.events.listen(events.add);
    EditorPending pending({bool fits = false, bool ready = false}) =>
        EditorPending(
          modelId: 'mirror',
          surface: ModelSurface.wall,
          surfaceFits: fits,
          canConfirm: ready,
        );

    await editor.addModel(mirror);
    expect(await editor.confirmPlacement(), isFalse);
    editor
      ..aim(surfaceFits: true, canConfirm: false)
      ..aim(surfaceFits: true);
    expect(await editor.confirmPlacement(), isTrue);
    final placed = editor.state.placed.single;
    editor
      ..move(placed.itemId)
      ..rotate(placed.itemId)
      ..longPress(placed.itemId)
      ..move(placed.itemId);
    await editor.done();
    editor.longPress(placed.itemId);
    await editor.deleteSelected();
    await editor.addModel(mirror);
    await editor.cancelPlacement();
    await pumpEventQueue();

    expect(modes, [
      const EditorLoading(modelId: 'mirror'),
      pending(),
      pending(fits: true),
      pending(fits: true, ready: true),
      const EditorIdle(),
      EditorSelected(itemId: placed.itemId),
      const EditorIdle(),
      EditorSelected(itemId: placed.itemId),
      const EditorIdle(),
      const EditorLoading(modelId: 'mirror'),
      pending(),
      const EditorIdle(),
    ]);
    expect(events, [
      ModelPlaced(placed),
      ModelMoved(placed),
      ModelRotated(placed),
      ModelDeleted(placed),
    ]);
    expect(editor.state.placed, isEmpty);
  });

  test('arPlacement_addAModelFromTheCatalog_fakeModelCannotBeShown', () async {
    final session = FakeArSession();
    final editor = session.editor..holdLoading = true;
    final events = <ArEditorEvent>[];
    editor.events.listen(events.add);

    await editor.addModel(mirror);
    expect(editor.state.mode, const EditorLoading(modelId: 'mirror'));
    editor
      ..loadError = ModelLoadError.damaged
      ..finishLoading();
    await pumpEventQueue();

    expect(editor.state, const ArEditorState());
    expect(events, const [
      ModelLoadFailed(
        modelId: 'mirror',
        version: 1,
        error: ModelLoadError.damaged,
      ),
    ]);
  });

  test('arPlacement_addAModelFromTheCatalog_fakeIgnoresASecondModel', () async {
    const lamp = ArModel(
      modelId: 'lamp',
      version: 7,
      filePath: '/models/lamp.usdz',
      surface: ModelSurface.ceiling,
    );
    final editor = FakeArSession().editor..holdLoading = true;

    await editor.addModel(mirror);
    await editor.addModel(lamp);
    editor.finishLoading();
    expect(
      editor.state.mode,
      const EditorPending(
        modelId: 'mirror',
        surface: ModelSurface.wall,
        surfaceFits: false,
        canConfirm: false,
      ),
    );

    await editor.addModel(lamp);
    editor.aim(surfaceFits: true);
    await editor.confirmPlacement();
    expect(editor.addedModels, [mirror, lamp, lamp]);
    expect(editor.state.placed.single.modelId, 'mirror');
    expect(editor.state.placed.single.version, mirror.version);
  });

  test(
    'arPlacement_editorStateSurvivesInterruptions_fakeRetryClearsTheScene',
    () async {
      final session = FakeArSession();
      await session.editor.addModel(mirror);

      session.emit(const ArSessionFailed(ArSessionError.runtimeFailed));
      expect(session.editor.state.mode, isA<EditorPending>());
      await session.retry();

      expect(session.editor.state, const ArEditorState());
    },
  );
}
