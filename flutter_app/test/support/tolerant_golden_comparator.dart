import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';

/// Golden comparison that ignores a few anti-aliased edge pixels.
///
/// The same widget is rasterized slightly differently on the developer Mac and
/// on the CI Mac: 2-4 pixels per screen, about 0.001% (measured in KAN-67).
/// [maxDiffRate] is far below any visible change: a moved line, another colour
/// or another text differs by hundreds of pixels.
class TolerantGoldenComparator extends LocalFileComparator {
  TolerantGoldenComparator(super.testFile);

  /// 0.01% of the pixels: about 30 pixels of a 393x852 screen.
  static const double maxDiffRate = 0.0001;

  @override
  Future<bool> compare(Uint8List imageBytes, Uri golden) async {
    final result = await GoldenFileComparator.compareLists(
      imageBytes,
      await getGoldenBytes(golden),
    );
    // Images of different sizes come with diffPercent 1.0 and never pass.
    if (result.passed || result.diffPercent <= maxDiffRate) {
      result.dispose();
      return true;
    }
    final error = await generateFailureOutput(result, golden, basedir);
    result.dispose();
    throw FlutterError(error);
  }
}
