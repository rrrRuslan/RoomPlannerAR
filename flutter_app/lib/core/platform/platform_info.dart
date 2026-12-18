import 'package:flutter/foundation.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'platform_info.g.dart';

/// Platforms the app is built for (ADR-009). Platform differences from the
/// OpenSpec specs are resolved by reading this, never `Platform` in widgets.
enum AppPlatform { ios, android }

@Riverpod(keepAlive: true)
AppPlatform appPlatform(Ref ref) {
  return defaultTargetPlatform == TargetPlatform.iOS
      ? AppPlatform.ios
      : AppPlatform.android;
}
