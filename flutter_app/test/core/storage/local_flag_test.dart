import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/storage/local_flag.dart';

void main() {
  late Directory directory;

  setUp(() => directory = Directory.systemTemp.createTempSync('flags'));
  tearDown(() => directory.deleteSync(recursive: true));

  test('permissions_permissionStatusIsChecked_markSetAndDropped', () async {
    final flag = FileFlag(() async => directory, 'mark');
    expect(await flag.isSet(), isFalse);
    await flag.set(true);
    expect(await flag.isSet(), isTrue);
    expect(await FileFlag(() async => directory, 'mark').isSet(), isTrue);
    await flag.set(false);
    expect(await flag.isSet(), isFalse);
  });

  test(
    'onboarding_lowerAccuracyWarningBeforeTheFirstArSession_cannotBeSaved',
    () async {
      final flag = FileFlag(
        () async => throw const FileSystemException('no storage'),
        'mark',
      );
      await flag.set(true);
      expect(await flag.isSet(), isFalse);
    },
  );
}
