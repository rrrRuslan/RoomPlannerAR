import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/orientation.dart';

String _read(String path) => File(path).readAsStringSync();

void main() {
  final manifest = _read('android/app/src/main/AndroidManifest.xml');
  final plist = _read('ios/Runner/Info.plist');
  final pbxproj = _read('ios/Runner.xcodeproj/project.pbxproj');
  final gradle = _read('android/app/build.gradle.kts');

  test('deviceSupport_minimumOsVersions_android10AndIos17', () {
    expect(gradle, contains('minSdk = 29'));
    final targets = RegExp(r'IPHONEOS_DEPLOYMENT_TARGET = ([\d.]+);')
        .allMatches(pbxproj)
        .map((m) => m.group(1))
        .toSet();
    expect(targets, {'17.0'});
  });

  test('deviceSupport_arRequirementDeclaredInStores_androidArRequired', () {
    expect(
      manifest,
      contains(
        '<uses-feature android:name="android.hardware.camera.ar" '
        'android:required="true"/>',
      ),
    );
    expect(
      manifest,
      matches(
        RegExp(
          // "required" wins over a library that declares "optional".
          r'<meta-data\s+android:name="com.google.ar.core"\s+android:value="required"\s+'
          r'tools:replace="android:value"\s*/>',
        ),
      ),
    );
  });

  test('deviceSupport_arRequirementDeclaredInStores_iosRequiresArkit', () {
    expect(
      plist,
      matches(
        RegExp(
          r'<key>UIRequiredDeviceCapabilities</key>\s*<array>(\s*<string>\w+</string>)*?\s*<string>arkit</string>',
        ),
      ),
    );
  });

  test('deviceSupport_phonesOnly_iphoneOnlyDeviceFamily', () {
    final families = RegExp(r'TARGETED_DEVICE_FAMILY = ([\d,"]+);')
        .allMatches(pbxproj)
        .map((m) => m.group(1))
        .toSet();
    expect(families, {'1'});
  });

  test('deviceSupport_portraitOrientationOnly_nativeConfigs', () {
    expect(manifest, contains('android:screenOrientation="portrait"'));
    final orientations = RegExp(
      r'<key>UISupportedInterfaceOrientations</key>\s*<array>(.*?)</array>',
      dotAll: true,
    ).firstMatch(plist)!.group(1)!;
    expect(orientations, contains('UIInterfaceOrientationPortrait'));
    expect(orientations, isNot(contains('Landscape')));
  });

  testWidgets('deviceSupport_portraitOrientationOnly_flutterLocksPortrait', (
    tester,
  ) async {
    MethodCall? call;
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      SystemChannels.platform,
      (c) async {
        if (c.method == 'SystemChrome.setPreferredOrientations') call = c;
        return null;
      },
    );
    addTearDown(
      () => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        SystemChannels.platform,
        null,
      ),
    );
    await lockPortrait();
    expect(call?.arguments, ['DeviceOrientation.portraitUp']);
  });
}
