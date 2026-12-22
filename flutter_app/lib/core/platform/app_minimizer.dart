import 'package:flutter/services.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'app_minimizer.g.dart';

/// Sends the app to the background (Android system "Back" on the launch
/// screens, spec `app-launch`, "Android back on launch screens"). Back must
/// not finish the activity: the same state has to be there after the return.
abstract interface class AppMinimizer {
  Future<void> moveToBackground();
}

class PlatformAppMinimizer implements AppMinimizer {
  const PlatformAppMinimizer();

  static const _channel = MethodChannel('com.roomplannerar.flutter/app');

  @override
  Future<void> moveToBackground() async {
    try {
      await _channel.invokeMethod<void>('moveTaskToBack');
    } on MissingPluginException {
      // iOS has no system back action.
    }
  }
}

@Riverpod(keepAlive: true)
AppMinimizer appMinimizer(Ref ref) => const PlatformAppMinimizer();
