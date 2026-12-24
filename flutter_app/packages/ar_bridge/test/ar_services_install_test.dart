import 'dart:convert';
import 'dart:io';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const methods = MethodChannel(ArBridgeChannels.methods);
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  // The same values are checked in ArServicesHandlerTest.kt.
  final wireResults = jsonDecode(
    File('test/fixtures/ar_services_install_results.json').readAsStringSync(),
  ) as List<Object?>;

  Future<ArServicesInstallResult> install(Object? Function() native) {
    messenger.setMockMethodCallHandler(methods, (call) async {
      expect(call.method, 'installArServices');
      return native();
    });
    return ArBridge().installArServices();
  }

  tearDown(() => messenger.setMockMethodCallHandler(methods, null));

  test('deviceSupport_arCoreServicesInstallAndUpdateOnAndroid_everyNativeResultIsParsed', () async {
    final results = [for (final wire in wireResults) await install(() => wire)];

    expect(results, ArServicesInstallResult.values);
  });

  test('deviceSupport_arCoreServicesInstallAndUpdateOnAndroid_brokenAnswerIsAFailure', () async {
    for (final native in <Object? Function()>[
      () => null,
      () => 'futureValue',
      () => throw PlatformException(code: 'BROKEN'),
    ]) {
      expect(await install(native), ArServicesInstallResult.failed);
    }

    messenger.setMockMethodCallHandler(methods, null);
    expect(
      await ArBridge().installArServices(),
      ArServicesInstallResult.failed,
    );
  });
}
