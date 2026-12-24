import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/no_backup_directory.dart';
import 'package:room_planner_ar/core/storage/local_flag.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late Directory directory;

  setUp(() => directory = Directory.systemTemp.createTempSync('flags'));
  tearDown(() => directory.deleteSync(recursive: true));

  test(
    'permissions_permissionStatusIsCheckedBeforeEveryAction_markSetAndDropped',
    () async {
      final flag = FileFlag(() async => directory, 'mark');
      expect(await flag.isSet(), isFalse);
      await flag.set(true);
      expect(await flag.isSet(), isTrue);
      expect(await FileFlag(() async => directory, 'mark').isSet(), isTrue);
      await flag.set(false);
      expect(await flag.isSet(), isFalse);
    },
  );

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

  test(
    'permissions_permissionStatusIsCheckedBeforeEveryAction_noDirectory',
    () async {
      const channel = MethodChannel('com.roomplannerar.flutter/storage');
      final messenger =
          TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
      messenger.setMockMethodCallHandler(channel, (call) async => null);
      addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
      final flag = FileFlag(noBackupDirectory, 'mark');
      await flag.set(true);
      expect(await flag.isSet(), isFalse);
    },
  );
}
