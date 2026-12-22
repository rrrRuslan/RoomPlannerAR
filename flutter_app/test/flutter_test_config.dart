import 'dart:async';

import 'package:flutter/foundation.dart';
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
  await testMain();
}
