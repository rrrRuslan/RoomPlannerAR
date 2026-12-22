import 'dart:io';
import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../support/tolerant_golden_comparator.dart';

/// A white image with [blackPixels] black pixels, as PNG bytes.
Future<Uint8List> _png(
  int blackPixels, {
  int width = 400,
  int height = 800,
}) async {
  final pixels = Uint8List(width * height * 4)
    ..fillRange(0, width * height * 4, 255);
  for (var i = 0; i < blackPixels; i++) {
    pixels.fillRange(i * 4, i * 4 + 3, 0);
  }
  final buffer = await ui.ImmutableBuffer.fromUint8List(pixels);
  final descriptor = ui.ImageDescriptor.raw(
    buffer,
    width: width,
    height: height,
    pixelFormat: ui.PixelFormat.rgba8888,
  );
  final frame = await (await descriptor.instantiateCodec()).getNextFrame();
  final data = await frame.image.toByteData(format: ui.ImageByteFormat.png);
  return data!.buffer.asUint8List();
}

void main() {
  late Directory dir;
  late TolerantGoldenComparator comparator;
  final golden = Uri.parse('golden.png');

  setUp(() async {
    dir = await Directory.systemTemp.createTemp('golden_comparator');
    await File('${dir.path}/golden.png').writeAsBytes(await _png(0));
    comparator = TolerantGoldenComparator(Uri.file('${dir.path}/a_test.dart'));
  });
  tearDown(() => dir.delete(recursive: true));

  test('skeleton_goldenComparator_ignoresAFewEdgePixels', () async {
    expect(await comparator.compare(await _png(4), golden), isTrue);
  });

  test('skeleton_goldenComparator_failsOnAVisibleChange', () async {
    // 400 pixels: one line of the screen, 0.125%.
    await expectLater(
      comparator.compare(await _png(400), golden),
      throwsA(isA<FlutterError>()),
    );
  });

  test('skeleton_goldenComparator_failsOnAnotherSize', () async {
    await expectLater(
      comparator.compare(await _png(0, height: 801), golden),
      throwsA(isA<FlutterError>()),
    );
  });
}
