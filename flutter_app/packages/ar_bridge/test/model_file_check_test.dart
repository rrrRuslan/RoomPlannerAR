import 'dart:convert';
import 'dart:io';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const channel = MethodChannel(ArBridgeChannels.methods);
  const path = '/models/sofa.usdz';
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;

  void answer(Future<Object?>? Function(MethodCall call)? handler) =>
      messenger.setMockMethodCallHandler(channel, handler);

  tearDown(() => answer(null));

  test(
    'modelCatalog_modelDownloadFailuresAreReported_everyNativeResultIsKnown',
    () async {
      final wire = jsonDecode(
        File('test/fixtures/model_file_checks.json').readAsStringSync(),
      ) as List<Object?>;
      expect(wire, ModelFileCheck.values.map((value) => value.name));

      for (final value in ModelFileCheck.values) {
        MethodCall? sent;
        answer((call) async {
          sent = call;
          return value.name;
        });
        expect(await ArBridge().checkModelFile(path), value);
        expect(sent?.method, ArBridgeMethods.checkModelFile);
        expect(sent?.arguments, path);
      }
    },
  );

  test(
    'modelCatalog_modelDownloadFailuresAreReported_brokenAnswerIsNotDamage',
    () async {
      for (final broken in <Object?>[null, 'other', 1]) {
        answer((_) async => broken);
        expect(
          await ArBridge().checkModelFile(path),
          ModelFileCheck.notChecked,
        );
      }
      answer((_) => throw PlatformException(code: 'broken'));
      expect(await ArBridge().checkModelFile(path), ModelFileCheck.notChecked);
      answer(null);
      expect(await ArBridge().checkModelFile(path), ModelFileCheck.notChecked);
    },
  );
}
