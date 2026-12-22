// Renders the last frame of the splash animation into the static fallback
// PNGs (1x, 2x, 3x). Run after the animation changes:
//
//   flutter test tool/render_splash_frame.dart
//
// It is a test only because it needs the Flutter rendering engine; the file
// name has no `_test` suffix, so `flutter test` does not pick it up.
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/rendering.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lottie/lottie.dart';

const _sizes = [
  (1.0, 'assets/images/splash_last_frame.png'),
  (2.0, 'assets/images/2.0x/splash_last_frame.png'),
  (3.0, 'assets/images/3.0x/splash_last_frame.png'),
];

void main() {
  testWidgets('render splash last frame', (tester) async {
    final bytes = File('assets/animations/transition.json').readAsBytesSync();
    final composition = await tester.runAsync(
      () => LottieComposition.fromBytes(bytes),
    );
    final key = GlobalKey();
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(375, 812);
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      Directionality(
        textDirection: TextDirection.ltr,
        child: RepaintBoundary(
          key: key,
          child: ColoredBox(
            color: const Color(0xFF000000),
            child: Lottie(
              composition: composition,
              controller: const AlwaysStoppedAnimation<double>(1),
              fit: BoxFit.contain,
            ),
          ),
        ),
      ),
    );
    await tester.pump();
    final boundary =
        key.currentContext!.findRenderObject()! as RenderRepaintBoundary;
    for (final (ratio, path) in _sizes) {
      await tester.runAsync(() async {
        final image = await boundary.toImage(pixelRatio: ratio);
        final data = await image.toByteData(format: ui.ImageByteFormat.png);
        File(path).writeAsBytesSync(data!.buffer.asUint8List());
      });
    }
  });
}
