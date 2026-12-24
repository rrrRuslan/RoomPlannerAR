import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/features/ar_entry/domain/ar_entry_state.dart';
import 'package:room_planner_ar/features/ar_entry/presentation/ar_entry_controller.dart';
import 'package:room_planner_ar/features/gallery/domain/gallery_item.dart';
import 'package:room_planner_ar/features/permissions/data/camera_permission_service.dart';
import 'package:room_planner_ar/features/permissions/domain/camera_status.dart';
import 'package:room_planner_ar/features/permissions/presentation/camera_dialogs.dart';

import '../../support/fake_ar_bridge.dart';
import '../../support/fake_camera.dart';

const _design = GalleryItemKind.design;
const _opening = ArEntryState.opening(_design);
const _idle = ArEntryState.idle();
const _warning = ArEntryState.lowerAccuracyWarning();

final _noDepth = arProfile(depth: DepthSupport.unsupported);
final _unknownDepth = arProfile(depth: DepthSupport.unknown);
final _noServices = arProfile(
  services: ArServicesState.notInstalled,
  depth: DepthSupport.unknown,
);
final _ios = arProfile(services: ArServicesState.notRequired);
final _iosNoLidar = arProfile(
  services: ArServicesState.notRequired,
  depth: DepthSupport.unsupported,
  scans: false,
);

enum _Channel { facts, request }

/// The native channel does not answer [failing].
class _BrokenCamera extends FakeCameraGateway {
  _BrokenCamera(this.failing);

  _Channel? failing;

  @override
  Future<CameraFacts> facts() async => failing == _Channel.facts
      ? throw MissingPluginException()
      : super.facts();

  @override
  Future<CameraFacts> request() async => failing == _Channel.request
      ? throw PlatformException(code: 'x')
      : super.request();
}

void main() {
  late FakeArBridge bridge;
  late FakeCameraGateway camera;
  late MemoryFlag acknowledged;

  setUp(() {
    bridge = FakeArBridge();
    camera = FakeCameraGateway()..now = const CameraFacts(granted: true);
    acknowledged = MemoryFlag();
  });

  (ProviderContainer, ArEntry) entry(AppPlatform platform) {
    final container = ProviderContainer(
      overrides: [
        appPlatformProvider.overrideWithValue(platform),
        arBridgeProvider.overrideWithValue(bridge),
        cameraPermissionProvider.overrideWithValue(
          CameraPermissionService(
            gateway: camera,
            platform: platform,
            deniedMark: MemoryFlag(),
            refusedMark: MemoryFlag(),
          ),
        ),
        lowerAccuracyAcknowledgedProvider.overrideWithValue(acknowledged),
      ],
    );
    addTearDown(container.dispose);
    container.listen(arEntryProvider, (_, _) {});
    return (container, container.read(arEntryProvider.notifier));
  }

  ArEntryState read(ProviderContainer container) =>
      container.read(arEntryProvider);

  group('order of the steps', () {
    const name = 'onboarding_lowerAccuracyWarningBeforeTheFirstArSession';

    test('${name}_iosWarningBeforeTheCamera', () async {
      bridge.profiles = [_iosNoLidar];
      camera.now = const CameraFacts();
      final (container, ar) = entry(AppPlatform.ios);
      await ar.start(_design);
      expect(read(container), _warning);
      await ar.acknowledge();
      expect(acknowledged.value, isTrue);
      expect(
        read(container),
        const ArEntryState.cameraExplanation(scans: false),
      );
      await ar.requestCamera();
      expect(read(container), _opening);
    });

    test('${name}_cameraDeniedAfterAcknowledgement', () async {
      bridge.profiles = [_iosNoLidar];
      camera
        ..now = const CameraFacts()
        ..after = const CameraFacts(denied: true);
      final (container, ar) = entry(AppPlatform.ios);
      await ar.start(_design);
      await ar.acknowledge();
      await ar.requestCamera();
      expect(read(container), _idle);
      // Not shown again; iOS does not ask twice.
      await ar.start(_design);
      expect(
        read(container),
        const ArEntryState.cameraDialog(CameraDialog.settings),
      );
    });

    test('${name}_androidCameraHasJustBeenGranted', () async {
      bridge.profiles = [_unknownDepth, _noDepth];
      camera.now = const CameraFacts();
      final (container, ar) = entry(AppPlatform.android);
      await ar.start(_design);
      expect(
        read(container),
        const ArEntryState.cameraExplanation(scans: true),
      );
      await ar.requestCamera();
      expect(read(container), _warning);
      await ar.acknowledge();
      expect(read(container), _opening);
      expect(acknowledged.value, isTrue);
    });

    test(
      'deviceSupport_lowerAccuracyWarningEligibility_androidDepthStillUnknown',
      () async {
        bridge.profiles = [_unknownDepth];
        final (container, ar) = entry(AppPlatform.android);
        await ar.start(_design);
        expect(read(container), _opening);
        expect(acknowledged.value, isFalse);
      },
    );

    test('deviceSupport_lowerAccuracyWarningEligibility_acknowledgedOnceCoversScans', () async {
      bridge.profiles = [_noDepth];
      acknowledged.value = true;
      final (container, ar) = entry(AppPlatform.android);
      await ar.start(GalleryItemKind.scan);
      expect(read(container), const ArEntryState.opening(GalleryItemKind.scan));
    });

    test(
      'deviceSupport_lowerAccuracyWarningEligibility_deviceWithDepthData',
      () async {
        bridge.profiles = [_ios];
        final (container, ar) = entry(AppPlatform.ios);
        await ar.start(_design);
        expect(read(container), _opening);
      },
    );

    test('${name}_androidBackCancels', () async {
      bridge.profiles = [_noDepth];
      final (container, ar) = entry(AppPlatform.android);
      await ar.start(_design);
      ar.cancel();
      expect(read(container), _idle);
      expect(acknowledged.value, isFalse);
      await ar.start(_design);
      expect(read(container), _warning);
    });
  });

  group('device check', () {
    const name = 'deviceSupport_onDeviceArSupportDetection';

    for (final (scenario, profile, reason) in [
      (
        'unsupported',
        arProfile(support: ArSupport.unsupported),
        ArBlock.unsupported,
      ),
      (
        'offline',
        arProfile(support: ArSupport.undeterminedOffline),
        ArBlock.offline,
      ),
      (
        'noResult',
        arProfile(support: ArSupport.undeterminedError),
        ArBlock.checkFailed,
      ),
      (
        'servicesUnknown',
        arProfile(services: ArServicesState.unknown),
        ArBlock.checkFailed,
      ),
      ('unreadable', null, ArBlock.checkFailed),
    ]) {
      test('${name}_$scenario', () async {
        bridge.profiles = [profile];
        final (container, ar) = entry(AppPlatform.android);
        await ar.start(_design);
        expect(read(container), ArEntryState.blocked(reason));
        expect(camera.requests, 0);
      });
    }

    test('${name}_oneAutomaticRetry', () async {
      bridge.profiles = [null, arProfile()];
      final (container, ar) = entry(AppPlatform.android);
      await ar.start(_design);
      expect(read(container), _opening);
    });

    test('${name}_retryContinuesTheAction', () async {
      bridge.profiles = [
        arProfile(support: ArSupport.undeterminedOffline),
        arProfile(),
      ];
      final (container, ar) = entry(AppPlatform.android);
      await ar.start(_design);
      final retried = ar.retry();
      expect(
        read(container),
        const ArEntryState.blocked(ArBlock.offline, retrying: true),
      );
      await retried;
      expect(read(container), _opening);
    });

    test('${name}_unsupportedHasNoRetry', () async {
      bridge.profiles = [arProfile(support: ArSupport.unsupported)];
      final (container, ar) = entry(AppPlatform.android);
      await ar.start(_design);
      await ar.retry();
      expect(bridge.reads, 1);
    });

    test('${name}_readAgainForEveryAction', () async {
      final (container, ar) = entry(AppPlatform.ios);
      bridge.profiles = [_ios];
      await ar.start(_design);
      ar.finished();
      await ar.start(_design);
      expect(bridge.reads, 2);
      expect(read(container), _opening);
    });

    test('${name}_secondTapIsIgnored', () async {
      final (_, ar) = entry(AppPlatform.android);
      final first = ar.start(_design);
      await ar.start(_design);
      await first;
      // Once for the check, once after the camera.
      expect(bridge.reads, 2);
    });
  });

  group('AR services', () {
    const name = 'deviceSupport_arcoreServicesInstallAndUpdateOnAndroid';

    Future<(ProviderContainer, ArEntry, Future<void>)> installing() async {
      final (container, ar) = entry(AppPlatform.android);
      final started = ar.start(_design);
      await pumpEventQueue();
      expect(read(container), const ArEntryState.installing());
      return (container, ar, started);
    }

    test('${name}_installedThenContinues', () async {
      bridge.profiles = [_noServices, arProfile()];
      final (container, _, started) = await installing();
      bridge.installation.complete(ArServicesInstallResult.ready);
      await started;
      expect(read(container), _opening);
    });

    for (final (scenario, result, expected) in [
      (
        'declined',
        ArServicesInstallResult.declined,
        const ArEntryState.servicesDeclined(),
      ),
      (
        'failed',
        ArServicesInstallResult.failed,
        const ArEntryState.blocked(ArBlock.servicesFailed),
      ),
      (
        'offline',
        ArServicesInstallResult.offline,
        const ArEntryState.blocked(ArBlock.servicesOffline),
      ),
      // It says done, and the services are still missing.
      (
        'stillMissing',
        ArServicesInstallResult.ready,
        const ArEntryState.blocked(ArBlock.servicesFailed),
      ),
    ]) {
      test('${name}_$scenario', () async {
        bridge.profiles = [_noServices];
        final (container, _, started) = await installing();
        bridge.installation.complete(result);
        await started;
        expect(read(container), expected);
        expect(bridge.installs, 1);
      });
    }

    test('${name}_leftAndStartedAgainIsNotASecondInstallation', () async {
      bridge.profiles = [_noServices];
      final (container, ar, started) = await installing();
      bridge.installation.complete(ArServicesInstallResult.failed);
      await started;

      // "Retry", left with "Close" while the system still shows its window.
      bridge.installation = Completer();
      final retried = ar.retry();
      await pumpEventQueue();
      expect(
        read(container),
        const ArEntryState.installing(retried: ArBlock.servicesFailed),
      );
      ar.cancel();
      final again = ar.start(_design);
      await pumpEventQueue();
      expect(bridge.installs, 2);

      bridge.installation.complete(ArServicesInstallResult.declined);
      await Future.wait([retried, again]);
      expect(read(container), const ArEntryState.servicesDeclined());
    });
  });

  group('camera', () {
    const name = 'permissions_deniedPermissionOffersAWayToSettings';
    const settings = ArEntryState.cameraDialog(CameraDialog.settings);

    Future<(ProviderContainer, ArEntry)> denied() async {
      bridge.profiles = [_ios];
      camera.now = const CameraFacts(denied: true);
      final (container, ar) = entry(AppPlatform.ios);
      await ar.start(_design);
      expect(read(container), settings);
      return (container, ar);
    }

    test('${name}_openSettingsDoesNotContinue', () async {
      final (container, ar) = await denied();
      await ar.openSettings();
      expect(read(container), _idle);
      expect(camera.settings, 1);
      camera.now = const CameraFacts(granted: true);
      await pumpEventQueue();
      expect(read(container), _idle);
    });

    test('${name}_settingsPageCannotBeOpened', () async {
      final (container, ar) = await denied();
      camera.settingsOpen = false;
      await ar.openSettings();
      expect(
        read(container),
        const ArEntryState.cameraDialog(CameraDialog.settingsNotOpened),
      );
    });

    test('${name}_settingsChannelFails', () async {
      final (container, ar) = await denied();
      camera.settingsFailure = PlatformException(code: 'x');
      await ar.openSettings();
      expect(
        read(container),
        const ArEntryState.cameraDialog(CameraDialog.settingsNotOpened),
      );
      // It can be left, and the next action starts.
      ar.cancel();
      expect(read(container), _idle);
      await ar.start(_design);
      expect(read(container), settings);
    });

    test(
      'permissions_explanationPrecedesTheFirstSystemRequest_errorKeepsContinue',
      () async {
        camera
          ..now = const CameraFacts()
          ..requestFailure = StateError('x');
        final (container, ar) = entry(AppPlatform.android);
        await ar.start(_design);
        await expectLater(ar.requestCamera(), throwsStateError);
        camera.requestFailure = null;
        await ar.requestCamera();
        expect(read(container), _opening);
      },
    );

    test(
      'permissions_permissionBlockedByPolicyIsReportedWithoutSettings_entry',
      () async {
        camera.now = const CameraFacts(restricted: true);
        final (container, ar) = entry(AppPlatform.android);
        await ar.start(_design);
        expect(
          read(container),
          const ArEntryState.cameraDialog(CameraDialog.restricted),
        );
      },
    );

    test(
      'permissions_permissionStatusIsCheckedBeforeEveryAction_revoked',
      () async {
        final (container, ar) = entry(AppPlatform.android);
        await ar.start(_design);
        ar.finished();
        camera.now = const CameraFacts();
        await ar.start(_design);
        expect(
          read(container),
          const ArEntryState.cameraExplanation(scans: true),
        );
      },
    );

    for (final (scenario, failing) in [
      ('statusUnreadable', _Channel.facts),
      ('requestFails', _Channel.request),
    ]) {
      test(
        'permissions_permissionStatusIsCheckedBeforeEveryAction_$scenario',
        () async {
          final broken = _BrokenCamera(failing);
          camera = broken;
          final (container, ar) = entry(AppPlatform.android);
          await ar.start(_design);
          if (failing == _Channel.request) await ar.requestCamera();
          expect(
            read(container),
            const ArEntryState.blocked(ArBlock.checkFailed),
          );
          // "Close" drops the action; the next one works.
          ar.cancel();
          expect(read(container), _idle);
          broken.failing = null;
          await ar.start(_design);
          expect(
            read(container),
            const ArEntryState.cameraExplanation(scans: true),
          );
          await ar.requestCamera();
          expect(read(container), _opening);
        },
      );
    }
  });
}
