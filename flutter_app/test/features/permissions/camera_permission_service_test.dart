import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/features/permissions/data/camera_gateway.dart';
import 'package:room_planner_ar/features/permissions/data/camera_permission_service.dart';
import 'package:room_planner_ar/features/permissions/domain/camera_status.dart';

import '../../support/fake_camera.dart';

const _none = CameraFacts();
const _granted = CameraFacts(granted: true);
const _rationale = CameraFacts(rationale: true);
const _iosDenied = CameraFacts(denied: true);
const _restricted = CameraFacts(restricted: true);

void main() {
  late FakeCameraGateway gateway;
  late MemoryFlag denied;
  late MemoryFlag refused;
  // How long the system request takes to be answered.
  late Duration answer;
  var time = Duration.zero;

  setUp(() {
    gateway = FakeCameraGateway();
    denied = MemoryFlag();
    refused = MemoryFlag();
    answer = const Duration(seconds: 2);
    time = Duration.zero;
  });

  CameraPermissionService service(AppPlatform platform) =>
      CameraPermissionService(
        gateway: gateway,
        platform: platform,
        deniedMark: denied,
        refusedMark: refused,
        clock: () {
          final read = time;
          time += answer;
          return read;
        },
      );

  group('states', () {
    const name = 'permissions_permissionStatusIsCheckedBeforeEveryAction';

    for (final (scenario, platform, facts, expected) in [
      ('iosNotAsked', AppPlatform.ios, _none, CameraStatus.notRequested),
      ('iosGranted', AppPlatform.ios, _granted, CameraStatus.granted),
      (
        'iosDenied',
        AppPlatform.ios,
        _iosDenied,
        CameraStatus.permanentlyDenied,
      ),
      ('iosRestricted', AppPlatform.ios, _restricted, CameraStatus.restricted),
      ('notAsked', AppPlatform.android, _none, CameraStatus.notRequested),
      ('granted', AppPlatform.android, _granted, CameraStatus.granted),
      ('rationale', AppPlatform.android, _rationale, CameraStatus.denied),
      (
        'blockedByPolicy',
        AppPlatform.android,
        _restricted,
        CameraStatus.restricted,
      ),
    ]) {
      test('${name}_$scenario', () async {
        gateway.now = facts;
        expect(await service(platform).status(), expected);
      });
    }

    test('${name}_androidDontAskAgainAfterASeenDenial', () async {
      final camera = service(AppPlatform.android);
      gateway.now = _rationale;
      await camera.status();
      gateway.now = _none;
      expect(await camera.status(), CameraStatus.permanentlyDenied);
    });

    test('${name}_grantDropsTheDenial', () async {
      denied.value = true;
      final camera = service(AppPlatform.android);
      gateway.now = _granted;
      await camera.status();
      // A one-time grant that is gone: asked again with the explanation.
      gateway.now = _none;
      expect(await camera.status(), CameraStatus.notRequested);
    });
  });

  group('request', () {
    const name = 'permissions_repeatedRequestAfterADenialFollowsPlatformRules';

    test('${name}_granted', () async {
      expect(
        await service(AppPlatform.android).request(),
        CameraRequestOutcome.granted,
      );
    });

    test('${name}_iosDenialIsQuiet', () async {
      gateway.after = _iosDenied;
      expect(
        await service(AppPlatform.ios).request(),
        CameraRequestOutcome.denied,
      );
    });

    test('${name}_androidFirstDenialIsQuiet', () async {
      gateway.after = _rationale;
      expect(
        await service(AppPlatform.android).request(),
        CameraRequestOutcome.denied,
      );
      expect(denied.value, isTrue);
    });

    test('${name}_androidSilentRefusalLeadsToSettings', () async {
      answer = const Duration(milliseconds: 100);
      gateway.after = _none;
      final camera = service(AppPlatform.android);
      expect(await camera.request(), CameraRequestOutcome.needsSettings);
      expect(await camera.status(), CameraStatus.permanentlyDenied);
    });

    test('${name}_androidSecondRefusalInARowLeadsToSettings', () async {
      gateway.after = _none;
      final camera = service(AppPlatform.android);
      // Closed by a tap outside: not a permanent denial.
      expect(await camera.request(), CameraRequestOutcome.denied);
      expect(await camera.status(), CameraStatus.notRequested);
      expect(await camera.request(), CameraRequestOutcome.needsSettings);
      expect(denied.value, isFalse);
    });

    test(
      'permissions_permissionBlockedByPolicyIsReportedWithoutSettings_request',
      () async {
        gateway.after = _restricted;
        expect(
          await service(AppPlatform.android).request(),
          CameraRequestOutcome.restricted,
        );
      },
    );

    test(
      'permissions_deniedPermissionOffersAWayToSettings_marksDropped',
      () async {
        denied.value = true;
        refused.value = true;
        expect(await service(AppPlatform.android).openSettings(), isTrue);
        expect(gateway.settings, 1);
        expect(denied.value, isFalse);
        expect(refused.value, isFalse);
      },
    );
  });

  test('permissions_deniedPermissionOffersAWayToSettings_settingsPageCannotBeOpened', () async {
    gateway.settingsOpen = false;
    expect(await service(AppPlatform.android).openSettings(), isFalse);
  });

  for (final platform in AppPlatform.values) {
    test('permissions_permissionBlockedByPolicyIsReportedWithoutSettings_'
        'restrictionLifted_${platform.name}', () async {
      final camera = service(platform);
      gateway.now = _restricted;
      expect(await camera.status(), CameraStatus.restricted);
      gateway.now = _none;
      expect(await camera.status(), CameraStatus.notRequested);
    });
  }

  testWidgets(
    'permissions_permissionStatusIsCheckedBeforeEveryAction_nativeAnswer',
    (tester) async {
      tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        PlatformCameraGateway.channel,
        (call) async => switch (call.method) {
          'cameraFacts' => {'granted': false, 'denied': true},
          'openSettings' => throw PlatformException(code: 'x'),
          _ => null,
        },
      );
      const platform = PlatformCameraGateway();
      final facts = await platform.facts();
      expect(facts.denied, isTrue);
      expect(facts.granted, isFalse);
      expect(await platform.openSettings(), isFalse);
      await expectLater(platform.request(), throwsFormatException);
    },
  );
}
