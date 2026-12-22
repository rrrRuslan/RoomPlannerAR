import 'package:flutter/foundation.dart';
import 'package:package_info_plus/package_info_plus.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:url_launcher/url_launcher.dart';

part 'update_platform.g.dart';

/// App Store id of the Flutter app (`--dart-define=APP_STORE_ID=...`). Not
/// issued yet, so there is no default: without it "Update" on iOS shows "The
/// store could not be opened" (`design.md`, "Ризики").
const appStoreId = String.fromEnvironment('APP_STORE_ID');

/// Opens a store link outside the app.
abstract interface class StoreLauncher {
  /// `false` when nothing could open [url].
  Future<bool> open(Uri url);
}

class UrlStoreLauncher implements StoreLauncher {
  const UrlStoreLauncher();

  @override
  Future<bool> open(Uri url) async {
    try {
      return await launchUrl(url, mode: LaunchMode.externalApplication);
    } on Object catch (error) {
      // The type only: the URL is not logged.
      if (kDebugMode) debugPrint('store launch failed: ${error.runtimeType}');
      return false;
    }
  }
}

@Riverpod(keepAlive: true)
StoreLauncher storeLauncher(Ref ref) => const UrlStoreLauncher();

/// The configured App Store id; a provider so tests can set it.
@Riverpod(keepAlive: true)
String configuredAppStoreId(Ref ref) => appStoreId;

/// Installed version `x.y.z` (the build number after `+` is ignored by the
/// comparison); `null` when it cannot be read, which means no update dialogs.
@Riverpod(keepAlive: true)
Future<String?> installedVersion(Ref ref) async {
  try {
    return (await PackageInfo.fromPlatform()).version;
  } on Object catch (error) {
    if (kDebugMode) debugPrint('app version unreadable: ${error.runtimeType}');
    return null;
  }
}
