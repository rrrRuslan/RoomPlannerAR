import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

/// The declared permissions of both platforms. The merged Android manifest is
/// checked by the build itself (`build.gradle.kts`, `check*Permissions`).
void main() {
  const name = 'permissions_theAppRequestsOnlyCameraAndGalleryAccess';
  final manifest = File('android/app/src/main/AndroidManifest.xml')
      .readAsStringSync();
  final gradle = File('android/app/build.gradle.kts').readAsStringSync();
  final plist = File('ios/Runner/Info.plist').readAsStringSync();

  Set<String> permissions({required bool removed}) => {
    for (final match in RegExp(
      r'<uses-permission android:name="([^"]+)"( tools:node="remove")?/>',
    ).allMatches(manifest))
      if ((match.group(2) != null) == removed) match.group(1)!,
  };

  test('${name}_androidDeclarations', () {
    expect(permissions(removed: false), {
      'android.permission.CAMERA',
      'android.permission.INTERNET',
      'android.permission.ACCESS_NETWORK_STATE',
    });
    expect(permissions(removed: true), hasLength(16));
    expect(
      permissions(removed: true),
      contains('android.permission.RECORD_AUDIO'),
    );
  });

  test('${name}_buildAllowlistForbidsWhatIsRemoved', () {
    final allowlist = gradle.substring(
      gradle.indexOf('val requiredPermissions'),
      gradle.indexOf('abstract class CheckPermissions'),
    );
    for (final permission in permissions(removed: true)) {
      expect(allowlist, isNot(contains('"$permission"')));
    }
    expect(allowlist, contains('"android.permission.CAMERA"'));
  });

  test('${name}_buildRequiresWhatIsDeclared', () {
    final start = gradle.indexOf('val requiredPermissions');
    final required = RegExp(r'"([^"]+)"')
        .allMatches(
          gradle.substring(start, gradle.indexOf('val allowedPermissions')),
        )
        .map((match) => match.group(1))
        .toSet();
    expect(required, permissions(removed: false));
  });

  test('${name}_iOSPurposeDescriptions', () {
    // The gallery description comes with saving to the gallery.
    final keys = RegExp(r'<key>(NS\w+UsageDescription)</key>')
        .allMatches(plist)
        .map((match) => match.group(1))
        .toList();
    expect(keys, ['NSCameraUsageDescription']);
    expect(
      plist,
      contains(
        '<string>Camera access lets you scan rooms and place furniture in '
        'augmented reality.</string>',
      ),
    );
  });
}
