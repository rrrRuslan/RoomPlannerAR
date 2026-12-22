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
  // The same examples are checked against the native code in
  // CapabilityProfileHandlerTest.kt and DeviceCapabilityProfileTests.swift.
  final examples = jsonDecode(
    File('test/fixtures/capability_profiles.json').readAsStringSync(),
  ) as Map<String, Object?>;
  final android = examples['android']! as Map<String, Object?>;
  final ios = examples['ios']! as Map<String, Object?>;
  final calls = <String>[];

  void answer(Object? Function() native) {
    messenger.setMockMethodCallHandler(methods, (call) async {
      calls.add(call.method);
      return native();
    });
  }

  Future<DeviceCapabilityProfile> read(Object? wire) {
    answer(() => wire);
    return ArBridge().readCapabilityProfile();
  }

  setUp(calls.clear);
  tearDown(() => messenger.setMockMethodCallHandler(methods, null));

  test(
    'deviceSupport_onDeviceArSupportDetection_supportedIphoneIsDetectedOffline',
    () async {
      expect(
        await read(ios['lidar']),
        const DeviceCapabilityProfile(
          arSupport: ArSupport.supported,
          arServices: ArServicesState.notRequired,
          depth: DepthSupport.supported,
          designs: true,
          scanMethods: {ScanMethod.automaticLidar},
          occlusion: true,
        ),
      );

      final noLidar = await read(ios['noLidar']);
      expect(noLidar.canStartSession, isTrue);
      expect(noLidar.designs, isTrue);
      expect(noLidar.scans, isFalse);
      expect(noLidar.occlusion, isFalse);
    },
  );

  test('deviceSupport_onDeviceArSupportDetection_androidWithArCoreServicesIsDetectedOffline', () async {
    expect(
      await read(android['supportedReadyDepthUnsupported']),
      const DeviceCapabilityProfile(
        arSupport: ArSupport.supported,
        arServices: ArServicesState.ready,
        depth: DepthSupport.unsupported,
        designs: true,
        scanMethods: {ScanMethod.guidedCorners},
        occlusion: false,
      ),
    );
  });

  test('deviceSupport_onDeviceArSupportDetection_androidWithoutArCoreServicesCannotBeCheckedOffline', () async {
    final profile = await read(android['undeterminedOffline']);

    expect(profile.arSupport, ArSupport.undeterminedOffline);
    expect(profile.designs || profile.scans || profile.occlusion, isFalse);
    expect(profile.canStartSession, isFalse);
  });

  test('deviceSupport_onDeviceArSupportDetection_androidCheckEndsWithoutResultWhileOnline', () async {
    final profile = await read(android['undeterminedError']);

    expect(profile.arSupport, ArSupport.undeterminedError);
    expect(profile.canStartSession, isFalse);
  });

  test('deviceSupport_onDeviceArSupportDetection_arServicesRemovedWhileInBackground', () async {
    final answers = [
      android['supportedReadyDepthSupported'],
      android['supportedNotInstalled'],
    ].iterator;
    answer(() => (answers..moveNext()).current);
    final bridge = ArBridge();

    expect((await bridge.readCapabilityProfile()).canStartSession, isTrue);
    final second = await bridge.readCapabilityProfile();

    expect(second.arServices, ArServicesState.notInstalled);
    expect(second.canStartSession, isFalse);
    expect(second.designs && second.scans, isTrue);
    expect(calls, ['getCapabilityProfile', 'getCapabilityProfile']);
  });

  test(
    'deviceSupport_unsupportedDeviceState_unsupportedIsNotAnError',
    () async {
      for (final wire in [android['unsupported'], ios['noWorldTracking']]) {
        final profile = await read(wire);
        expect(profile.arSupport, ArSupport.unsupported);
        expect(profile.designs || profile.scans, isFalse);
      }
    },
  );

  test('deviceSupport_consistentCapabilityRulesAcrossClients_everyNativeProfileIsParsed', () async {
    final profiles = {
      for (final wire in [...android.values, ...ios.values]) await read(wire),
    };

    expect(profiles, hasLength(android.length + ios.length));
  });

  test('deviceSupport_consistentCapabilityRulesAcrossClients_unreadableProfileIsAnError', () async {
    final lidar = ios['lidar']! as Map<String, Object?>;
    final failure = throwsA(isA<CapabilityProfileException>());

    for (final broken in [
      null,
      true,
      {...lidar}..remove('occlusion'),
      {...lidar, 'arSupport': 'futureValue'},
      {
        ...lidar,
        'scanMethods': ['automaticDepth'],
      },
    ]) {
      await expectLater(read(broken), failure, reason: '$broken');
    }

    answer(() => throw PlatformException(code: 'UNAVAILABLE'));
    await expectLater(ArBridge().readCapabilityProfile(), failure);

    messenger.setMockMethodCallHandler(methods, null);
    await expectLater(ArBridge().readCapabilityProfile(), failure);
  });
}
