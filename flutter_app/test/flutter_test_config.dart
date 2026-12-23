import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support/tolerant_golden_comparator.dart';

/// Runs before every test file (picked up by `flutter test` automatically).
Future<void> testExecutable(FutureOr<void> Function() testMain) async {
  final current = goldenFileComparator;
  if (!kIsWeb && current is LocalFileComparator) {
    goldenFileComparator = TolerantGoldenComparator(
      // The base directory is the directory of the given file.
      current.basedir.resolve('flutter_test_config.dart'),
    );
  }
  // No AR platform in tests. Without an answer the profile call would stay
  // pending, and the "checking AR support" spinner would never stop.
  setUp(
    () => TestWidgetsFlutterBinding.ensureInitialized().defaultBinaryMessenger
        .setMockMethodCallHandler(
          const MethodChannel(ArBridgeChannels.methods),
          (_) async => null,
        ),
  );
  await testMain();
}
