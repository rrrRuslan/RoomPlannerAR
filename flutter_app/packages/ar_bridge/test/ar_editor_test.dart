import 'dart:convert';
import 'dart:io';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

const chair = PlacedModel(itemId: 'a', modelId: 'chair', version: 2);
const oslo = ArModel(
  modelId: 'chair',
  version: 2,
  filePath: '/models/chair.usdz',
  surface: ModelSurface.floor,
  canBePlacedOnItem: true,
);

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const methods = MethodChannel(ArBridgeChannels.methods);
  const events = EventChannel(ArBridgeChannels.sessionEvents);
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  // The native side is checked against the same examples.
  final examples = jsonDecode(
    File('test/fixtures/ar_editor_updates.json').readAsStringSync(),
  ) as Map<String, Object?>;

  final calls = <MethodCall>[];
  late Object? Function(MethodCall call) native;
  late MockStreamHandlerEventSink sink;

  setUp(() {
    calls.clear();
    native = (_) => null;
    messenger
      ..setMockMethodCallHandler(methods, (call) async {
        calls.add(call);
        return native(call);
      })
      ..setMockStreamHandler(
        events,
        MockStreamHandler.inline(onListen: (_, eventSink) => sink = eventSink),
      );
  });

  tearDown(() {
    messenger
      ..setMockMethodCallHandler(methods, null)
      ..setMockStreamHandler(events, null);
  });

  Future<ArSession> open() async {
    final session = ArBridge().openSession();
    addTearDown(session.close);
    await pumpEventQueue();
    calls.clear();
    return session;
  }

  Future<void> send(Object? update) async {
    sink.success({'editor': update});
    await pumpEventQueue();
  }

  test('arPlacement_editorActionPanel_everyNativeStateIsParsed', () {
    EditorPending pending(
      String modelId,
      ModelSurface surface, {
      required bool ready,
    }) => EditorPending(
      modelId: modelId,
      surface: surface,
      surfaceFits: ready,
      canConfirm: ready,
    );
    final expected = <String, (ArEditorState, ArEditorEvent?)>{
      'idleAfterPlacing': (
        const ArEditorState(placed: [chair]),
        const ModelPlaced(chair),
      ),
      'loading': (
        const ArEditorState(mode: EditorLoading(modelId: 'chair')),
        null,
      ),
      'loadFailed': (
        const ArEditorState(),
        const ModelLoadFailed(
          modelId: 'chair',
          version: 2,
          error: ModelLoadError.damaged,
        ),
      ),
      'pendingOffASurface': (
        ArEditorState(mode: pending('mirror', ModelSurface.wall, ready: false)),
        null,
      ),
      'pendingReady': (
        ArEditorState(mode: pending('chair', ModelSurface.floor, ready: true)),
        null,
      ),
      'selected': (
        const ArEditorState(
          placed: [
            chair,
            PlacedModel(itemId: 'b', modelId: 'chair', version: 2),
          ],
          mode: EditorSelected(itemId: 'b'),
        ),
        null,
      ),
      'moved': (const ArEditorState(placed: [chair]), const ModelMoved(chair)),
      'rotated': (
        const ArEditorState(placed: [chair]),
        const ModelRotated(chair),
      ),
      'deleted': (const ArEditorState(), const ModelDeleted(chair)),
    };

    final actual = examples.map(
      (name, wire) => MapEntry(name, (
        ArEditorState.fromWire(wire),
        ArEditorEvent.fromWire((wire! as Map)['event']),
      )),
    );

    expect(actual, expected);
  });

  test('arPlacement_confirmPlacement_stateIsFirstThenTheEvent', () async {
    final session = await open();
    final before = session.state;
    final states = <ArEditorState>[];
    final placed = <List<PlacedModel>>[];
    session.editor.states.listen(states.add);
    session.editor.events.listen(
      (event) => placed.add(session.editor.state.placed),
    );

    await send(examples['pendingReady']);
    await send(examples['pendingReady']);
    await send(examples['idleAfterPlacing']);

    expect(states, hasLength(2), reason: 'an equal state is not repeated');
    expect(placed, [
      [chair],
    ]);
    expect(session.state, before, reason: 'the setup does not change');
  });

  test('arPlacement_editorActionPanel_unknownUpdatesAreSkipped', () async {
    final session = await open();
    await send(examples['selected']);
    final selected = session.editor.state;
    final events = <ArEditorEvent>[];
    session.editor.events.listen(events.add);

    await send(null);
    await send({
      'placed': <Object?>[],
      'mode': {'mode': 'future'},
      'event': {'type': 'future'},
    });

    expect(session.editor.state, selected);
    expect(events, isEmpty);
  });

  test(
    'arPlacement_addAModelFromTheCatalog_commandsReachTheNativeSide',
    () async {
      final session = await open();
      native = (call) => call.method == 'confirmPlacement' ? true : null;

      await session.editor.addModel(oslo);
      expect(await session.editor.confirmPlacement(), isTrue);
      await session.editor.cancelPlacement();
      await session.editor.done();
      await session.editor.deleteSelected();

      expect(calls.map((call) => call.method), [
        'addModel',
        'confirmPlacement',
        'cancelPlacement',
        'done',
        'deleteSelected',
      ]);
      expect(calls.first.arguments, {
        'modelId': 'chair',
        'version': 2,
        'filePath': '/models/chair.usdz',
        'surface': 'floor',
        'canHoldItems': false,
        'canBePlacedOnItem': true,
      });
    },
  );

  test('arPlacement_addAModelFromTheCatalog_modelCannotBeShown', () async {
    final session = await open();
    final failures = <ModelLoadError>[];
    session.editor.events.listen(
      (event) => failures.add((event as ModelLoadFailed).error),
    );

    // Android has no editor yet; it answers with the code notSupported.
    native = (_) => throw PlatformException(code: 'notSupported');
    await session.editor.addModel(oslo);
    expect(await session.editor.confirmPlacement(), isFalse);
    native = (_) => throw MissingPluginException();
    await session.editor.addModel(oslo);
    native = (_) => throw PlatformException(code: 'other');
    await session.editor.addModel(oslo);
    await pumpEventQueue();

    expect(failures, [
      ModelLoadError.notSupported,
      ModelLoadError.notSupported,
      ModelLoadError.unknown,
    ]);
    expect(session.editor.state, const ArEditorState());
  });

  test('arPlacement_editorStateSurvivesInterruptions_sessionFailureWithAPendingModel', () async {
    final session = await open();
    await send(examples['selected']);
    sink.success({'session': 'failed', 'error': 'runtimeFailed'});
    await pumpEventQueue();
    expect(
      session.editor.state.placed,
      hasLength(2),
      reason: 'the error screen warns about them',
    );

    await session.retry();

    expect(session.editor.state, const ArEditorState());
  });

  test('arPlacement_leaveTheEditor_nothingAfterClose', () async {
    final session = await open();
    var ended = 0;
    session.editor.states.listen(null, onDone: () => ended++);
    session.editor.events.listen(null, onDone: () => ended++);

    await session.close();
    calls.clear();
    await session.editor.addModel(oslo);
    expect(await session.editor.confirmPlacement(), isFalse);

    expect(ended, 2);
    expect(calls, isEmpty);
  });
}
