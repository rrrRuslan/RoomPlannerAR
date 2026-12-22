import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/backup_exclusion.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  const channel = MethodChannel('com.roomplannerar.flutter/storage');
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;

  tearDown(() => messenger.setMockMethodCallHandler(channel, null));

  test('appLaunch_launchDataCache_excludeFromBackupSendsThePath', () async {
    MethodCall? received;
    messenger.setMockMethodCallHandler(channel, (call) async {
      received = call;
      return null;
    });
    await excludeFromBackup('/data/launch');
    expect(received!.method, 'excludeFromBackup');
    expect(received!.arguments, '/data/launch');
  });

  test('appLaunch_launchDataCache_platformErrorDoesNotEscape', () async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      throw PlatformException(code: 'failed', message: 'no such directory');
    });
    await expectLater(excludeFromBackup('/missing'), completes);
  });

  test('appLaunch_launchDataCache_missingPluginDoesNotEscape', () async {
    // No handler: the channel answers with MissingPluginException (Android).
    await expectLater(excludeFromBackup('/data/launch'), completes);
  });
}
