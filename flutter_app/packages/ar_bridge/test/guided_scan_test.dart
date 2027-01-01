import 'dart:convert';
import 'dart:io';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:ar_bridge/testing.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

const door = ScanOpening(
  id: 'door',
  wallIndex: 0,
  type: OpeningType.door,
  offset: 1.5,
  width: 0.9,
  height: 2.1,
);
const window = ScanOpening(
  id: 'window',
  wallIndex: 2,
  type: OpeningType.window,
  offset: 2,
  width: 1.2,
  height: 1.4,
  sillHeight: 0.9,
);
const outline = GuidedCapture(
  step: OutlineStep(),
  cornerCount: 3,
  wallLengths: [4, 3, 5],
);

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const methods = MethodChannel(ArBridgeChannels.methods);
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  final calls = <List<Object?>>[];
  final answers = <String, Object?>{};

  setUp(() {
    calls.clear();
    answers.clear();
    messenger
      ..setMockMethodCallHandler(methods, (call) async {
        calls.add([call.method, call.arguments]);
        return answers[call.method];
      })
      ..setMockStreamHandler(
        const EventChannel(ArBridgeChannels.scanEvents),
        MockStreamHandler.inline(onListen: (_, _) {}),
      );
  });

  tearDown(() => messenger.setMockMethodCallHandler(methods, null));

  Future<RoomScan> open({ScanUnits units = ScanUnits.metric}) async {
    final scan = ArBridge().openRoomScan(units: units);
    addTearDown(scan.close);
    await pumpEventQueue();
    return scan;
  }

  test('roomScan_guidedCornerCapture_everyNativeStateIsParsed', () {
    // The native side is checked against the same examples.
    final examples = jsonDecode(
      File('test/fixtures/guided_scan_states.json').readAsStringSync(),
    ) as Map<String, Object?>;
    GuidedCapture corners(CornerReticle reticle, List<double> walls, int n) =>
        GuidedCapture(
          step: CornersStep(reticle),
          cornerCount: n,
          wallLengths: walls,
        );
    final expected = {
      'lookingForTheFloor': corners(CornerReticle.noFloor, [], 0),
      'twoCorners': corners(CornerReticle.ready, [4], 2),
      'aboveTheFloor': corners(CornerReticle.offFloor, [4], 2),
      'atTheFirstCorner': corners(CornerReticle.closesOutline, [4, 3], 3),
      'outline': outline.copyWith(openings: [door]),
      'emptyHeight': outline.copyWith(
        wallHeight: const WallHeight(null, problem: HeightProblem.outOfRange),
      ),
      'heightUnderADoor': outline.copyWith(
        wallHeight: const WallHeight(
          2,
          problem: HeightProblem.lowerThanOpening,
        ),
      ),
      'markingAPassage': outline.copyWith(
        step: const MarkingOpeningStep(
          type: OpeningType.opening,
          isFirstCornerMarked: true,
        ),
      ),
      'sheetOfAWindow': outline.copyWith(
        step: const EditingOpeningStep(opening: window, isNew: true),
      ),
    };

    expect(
      examples.map(
        (name, wire) => MapEntry(name, RoomScanState.fromWire(wire)),
      ),
      expected.map(
        (name, capture) => MapEntry(
          name,
          RoomScanRunning(
            capture: capture,
            hint: name == 'lookingForTheFloor'
                ? RoomScanHint.recoveringTracking
                : null,
          ),
        ),
      ),
    );
    expect(
      RoomScanState.fromWire({
        ...examples['outline']! as Map,
        'step': {'name': 'futureStep'},
      }),
      isNull,
    );
  });

  test(
    'roomScan_guidedCornerCapture_finishUnavailableBeforeOutlineIsClosed',
    () {
      expect(outline.canFinish, isTrue);
      for (final step in [
        const CornersStep(CornerReticle.closesOutline),
        const MarkingOpeningStep(type: OpeningType.door),
        const EditingOpeningStep(opening: door, isNew: true),
      ]) {
        expect(outline.copyWith(step: step).canFinish, isFalse);
      }
    },
  );

  test('roomScan_guidedCornerCapture_finishUnavailableWithInvalidHeight', () {
    const height = WallHeight(null, problem: HeightProblem.outOfRange);
    expect(outline.copyWith(wallHeight: height).canFinish, isFalse);
  });

  test('roomScan_guidedCornerCapture_commandsReachTheNativeSide', () async {
    final scan = await open(units: ScanUnits.imperial);
    final guided = scan.guided;
    expect(calls.single, [
      'openScan',
      {'withTips': true, 'units': 'imperial'},
    ]);
    calls.clear();

    await guided.mark();
    await guided.undo();
    await guided.setWallHeight(2.7);
    await guided.setWallHeight(null);
    await guided.addOpening(OpeningType.window);
    await guided.editOpening('id');
    await guided.saveOpening(width: 1.2, height: 1.4, sillHeight: 0.9);
    await guided.cancelOpening();
    await guided.deleteOpening('id');

    expect(calls, [
      ['scanMark', null],
      ['scanUndo', null],
      ['scanSetWallHeight', 2.7],
      ['scanSetWallHeight', null],
      ['scanAddOpening', 'window'],
      ['scanEditOpening', 'id'],
      [
        'scanSaveOpening',
        {'width': 1.2, 'height': 1.4, 'sillHeight': 0.9},
      ],
      ['scanCancelOpening', null],
      ['scanDeleteOpening', 'id'],
    ]);

    await scan.close();
    calls.clear();
    expect(await guided.mark(), isNull);
    expect(await guided.undo(), 0);
    expect(calls, isEmpty);
  });

  test('roomScan_guidedCornerCapture_refusalsReachTheScreen', () async {
    final guided = (await open()).guided;
    // The native side is checked against the same names.
    final names = jsonDecode(
      File('test/fixtures/guided_scan_problems.json').readAsStringSync(),
    );
    expect(names, {
      'scanMark': [for (final problem in MarkProblem.values) problem.name],
      'scanSaveOpening': [
        for (final problem in OpeningProblem.values) problem.name,
      ],
    });
    for (final problem in MarkProblem.values) {
      answers['scanMark'] = problem.name;
      expect(await guided.mark(), problem);
    }
    for (final problem in OpeningProblem.values) {
      answers['scanSaveOpening'] = problem.name;
      expect(await guided.saveOpening(width: 1, height: 1), problem);
    }
    answers['scanUndo'] = 2;
    expect(await guided.undo(), 2);

    answers.clear();
    expect(await guided.mark(), isNull);
    expect(await guided.saveOpening(width: 1, height: 1), isNull);
  });

  test('roomScan_guidedCornerCapture_sharedModelOfTheSamePoints', () {
    // Both native sides play the points of this file and get this model.
    const path = '../../../android/core/ar/src/test/resources/guided_scan.json';
    final scenario = jsonDecode(File(path).readAsStringSync()) as Map;
    final written = utf8.encode(jsonEncode(scenario['model']));

    final model =
        (RoomScanState.fromWire({'scan': 'completed', 'model': written})!
                as RoomScanCompleted)
            .model;

    expect(model.scanMode, ScanMode.guided);
    expect(model.walls, hasLength(6));
    expect(model.walls.every((wall) => wall.height == 2.7), isTrue);
    expect(model.walls.last.end, model.walls.first.start);
    final [door, window] = model.openings;
    expect((door.type, door.wallId), (OpeningType.door, model.walls[0].id));
    expect(
      (window.type, window.wallId),
      (OpeningType.window, model.walls[5].id),
    );
    expect(window.sillHeight, 0.85);
    expect(jsonDecode(utf8.decode(model.encode())), scenario['model']);
  });

  test('roomScan_guidedCornerCapture_labelsOfTheTheme', () async {
    final guided = (await open()).guided;
    calls.clear();

    await guided.setLabels(
      const ScanLabels(
        textStyle: TextStyle(
          color: Color(0xFF102030),
          fontSize: 13,
          fontWeight: FontWeight.w600,
          height: 1.5,
        ),
        background: Color(0xFFFFFFFF),
        decimalSeparator: ',',
      ),
    );

    expect(calls.single, [
      'scanSetLabels',
      {
        'color': 0xFF102030,
        'fontSize': 13.0,
        'fontWeight': 600,
        'lineHeight': 1.5,
        'background': 0xFFFFFFFF,
        'decimalSeparator': ',',
        'meters': '{value} m',
        'feetAndInches': '{feet} ft {inches} in',
        'inches': '{inches} in',
      },
    ]);
  });

  test('roomScan_openingsInGuidedCapture_fakeMovesLikeTheNativeSide', () async {
    final scan = FakeRoomScan(
      state: const RoomScanReady(),
      firstCapture: const GuidedCapture(),
    );
    GuidedCapture capture() =>
        (scan.state as RoomScanRunning).capture as GuidedCapture;
    final guided = scan.guided;

    await scan.start();
    expect(capture(), const GuidedCapture());
    await guided.addOpening(OpeningType.door);
    expect(capture().step, isA<CornersStep>());

    scan.emitGuided(outline);
    await guided.addOpening(OpeningType.door);
    expect(capture().step, const MarkingOpeningStep(type: OpeningType.door));
    guided.markProblem = MarkProblem.notOnWall;
    expect(await guided.mark(), MarkProblem.notOnWall);

    scan.emitGuided(
      outline.copyWith(
        step: const EditingOpeningStep(opening: door, isNew: true),
      ),
    );
    guided.openingProblem = OpeningProblem.overlaps;
    expect(
      await guided.saveOpening(width: 1, height: 2),
      OpeningProblem.overlaps,
    );
    expect(capture().step, isA<EditingOpeningStep>());
    guided.openingProblem = null;
    expect(await guided.saveOpening(width: 1, height: 2), isNull);
    expect(capture().step, const OutlineStep());
    expect(capture().openings.single.width, 1);

    await guided.editOpening('door');
    await guided.cancelOpening();
    expect(capture().openings, hasLength(1));
    await guided.deleteOpening('door');
    expect(capture(), outline);

    await scan.finish();
    expect(scan.state, const RoomScanProcessing());
  });
}
