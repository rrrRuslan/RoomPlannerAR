import 'dart:ui' as ui;

import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';

/// Golden comparison that ignores anti-aliased edge pixels.
///
/// The same widget is rasterized slightly differently on the developer Mac and
/// on the CI Mac: mostly 2-4 pixels per screen, about 0.001% (measured in
/// KAN-67), and up to 0.0106% on the edges of large icons, where a channel
/// differs by up to 56 of 255 (KAN-102). A golden passes when either
/// - at most [maxDiffRate] (0.01%) of the pixels differ, however much, or
/// - at most [maxFaintDiffRate] (0.05%) differ and none of them by more than
///   [maxFaintChannelDiff] (64) in any channel.
///
/// Both are far below a visible change: a moved line, another colour or
/// another text differs by hundreds of pixels, and strongly. Images of
/// different sizes never pass.
class TolerantGoldenComparator extends LocalFileComparator {
  TolerantGoldenComparator(super.testFile);

  /// 0.01% of the pixels: about 30 pixels of a 393x852 screen.
  static const double maxDiffRate = 0.0001;

  /// 0.05% of the pixels, for faint differences only.
  static const double maxFaintDiffRate = 0.0005;
  static const int maxFaintChannelDiff = 64;

  @override
  Future<bool> compare(Uint8List imageBytes, Uri golden) async {
    final goldenBytes = await getGoldenBytes(golden);
    final result = await GoldenFileComparator.compareLists(
      imageBytes,
      goldenBytes,
    );
    // Images of different sizes come with diffPercent 1.0 and never pass.
    if (result.passed ||
        result.diffPercent <= maxDiffRate ||
        result.diffPercent <= maxFaintDiffRate &&
            await _isFaint(imageBytes, goldenBytes)) {
      result.dispose();
      return true;
    }
    final error = await generateFailureOutput(result, golden, basedir);
    result.dispose();
    throw FlutterError(error);
  }

  /// Whether no channel of any pixel differs by more than
  /// [maxFaintChannelDiff].
  static Future<bool> _isFaint(List<int> test, List<int> golden) async {
    final (testSize, testPixels) = await _decode(test);
    final (goldenSize, goldenPixels) = await _decode(golden);
    if (testSize != goldenSize) return false;
    for (var i = 0; i < testPixels.length; i++) {
      if ((testPixels[i] - goldenPixels[i]).abs() > maxFaintChannelDiff) {
        return false;
      }
    }
    return true;
  }

  /// The size and the RGBA bytes of a PNG.
  static Future<((int, int), Uint8List)> _decode(List<int> png) async {
    final codec = await ui.instantiateImageCodec(Uint8List.fromList(png));
    final image = (await codec.getNextFrame()).image;
    final data = await image.toByteData();
    final decoded = ((image.width, image.height), data!.buffer.asUint8List());
    image.dispose();
    codec.dispose();
    return decoded;
  }
}
