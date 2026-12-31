import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/consent/data/consent_store.dart';
import 'package:room_planner_ar/features/consent/domain/consent.dart';

const before = 'analytics_consentBeforeDataCollection';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  const channel = MethodChannel('com.roomplannerar.flutter/storage');
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  late Directory directory;
  late FileConsentStore store;

  setUp(() {
    directory = Directory.systemTemp.createTempSync('consent-backup');
    store = FileConsentStore(() async => directory);
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    messenger.setMockMethodCallHandler(channel, (call) async {
      throw PlatformException(code: 'exclude_failed');
    });
  });

  tearDown(() {
    debugDefaultTargetPlatformOverride = null;
    messenger.setMockMethodCallHandler(channel, null);
    directory.deleteSync(recursive: true);
  });

  test('${before}_answerCannotBeStored_notExcludedFromBackup', () async {
    await expectLater(
      store.write(const ConsentRecord(granted: true)),
      throwsA(isA<FileSystemException>()),
    );
    expect(await store.read(), isNull);
  });

  // A refusal carries nothing to another device and is never held back.
  test('${before}_aRefusalIsSavedAlthoughNotExcluded', () async {
    await store.write(const ConsentRecord(granted: false));
    expect(await store.read(), const ConsentRecord(granted: false));
  });
}
