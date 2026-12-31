import 'dart:async';
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';

import 'tolerant_golden_comparator.dart';

/// A grey image whose first [changed] pixels have one channel [by] higher.
Future<Uint8List> _png({
  int width = 200,
  int height = 100,
  int changed = 0,
  int by = 0,
}) async {
  final pixels = Uint8List(width * height * 4);
  for (var i = 0; i < pixels.length; i += 4) {
    pixels.setAll(i, [100, 100, 100, 255]);
  }
  for (var i = 0; i < changed; i++) {
    pixels[i * 4 + 1] += by;
  }
  final decoded = Completer<ui.Image>();
  ui.decodeImageFromPixels(
    pixels,
    width,
    height,
    ui.PixelFormat.rgba8888,
    decoded.complete,
  );
  final image = await decoded.future;
  final data = await image.toByteData(format: ui.ImageByteFormat.png);
  image.dispose();
  return data!.buffer.asUint8List();
}

/// The golden comes from memory; only failure images reach the disk.
class _Comparator extends TolerantGoldenComparator {
  _Comparator(super.testFile, this.golden);

  final Uint8List golden;

  @override
  Future<List<int>> getGoldenBytes(Uri golden) async => this.golden;
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  late Directory directory;

  setUp(() => directory = Directory.systemTemp.createTempSync('comparator'));
  tearDown(() => directory.deleteSync(recursive: true));

  Future<bool> compare(Uint8List image) async => _Comparator(
    directory.uri.resolve('a_test.dart'),
    await _png(),
  ).compare(image, Uri.parse('image.png'));

  // 20 000 pixels: 0.01 % is 2 of them, 0.05 % is 10.
  Matcher fails() => throwsA(isA<FlutterError>());

  test('skeleton_goldenComparator_theSameImagePasses', () async {
    expect(await compare(await _png()), isTrue);
  });

  test('skeleton_goldenComparator_fewStrongPixelsPass', () async {
    expect(await compare(await _png(changed: 2, by: 150)), isTrue);
  });

  test('skeleton_goldenComparator_faintPixelsOverTheFirstLimitPass', () async {
    expect(await compare(await _png(changed: 10, by: 64)), isTrue);
  });

  test('skeleton_goldenComparator_theSameCountOfStrongPixelsFails', () async {
    await expectLater(compare(await _png(changed: 10, by: 65)), fails());
  });

  test('skeleton_goldenComparator_threeStrongPixelsFail', () async {
    final image = await _png(changed: 3, by: 150);
    await expectLater(compare(image), fails());
  });

  test('skeleton_goldenComparator_faintPixelsOverTheSecondLimitFail', () async {
    await expectLater(compare(await _png(changed: 11, by: 10)), fails());
  });

  test('skeleton_goldenComparator_anotherSizeFails', () async {
    await expectLater(compare(await _png(height: 101)), fails());
  });
}
