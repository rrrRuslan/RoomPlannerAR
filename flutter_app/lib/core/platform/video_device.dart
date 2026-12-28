import 'dart:async';

import 'package:flutter/services.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';

part 'video_device.g.dart';

/// What `video_player` leaves to the app around a video.
abstract interface class VideoDevice {
  /// The sound is about to move to the speaker (headphones unplugged).
  Stream<void> get becomingNoisy;

  void keepScreenOn(bool on);
}

/// Android (`VideoDeviceChannels.kt`).
class AndroidVideoDevice implements VideoDevice {
  AndroidVideoDevice();

  static const _channel = MethodChannel('com.roomplannerar.flutter/video');
  static const _noisy = EventChannel(
    'com.roomplannerar.flutter/becoming_noisy',
  );

  /// One stream for all players: the native channel has one listener.
  @override
  late final Stream<void> becomingNoisy = _noisy.receiveBroadcastStream();

  @override
  void keepScreenOn(bool on) {
    unawaited(
      _channel.invokeMethod<void>('keepScreenOn', on).catchError((Object _) {}),
    );
  }
}

/// iOS: AVPlayer pauses by itself when headphones go, and keeps the screen on
/// while it plays.
class SystemVideoDevice implements VideoDevice {
  const SystemVideoDevice();

  @override
  Stream<void> get becomingNoisy => const Stream.empty();

  @override
  void keepScreenOn(bool on) {}
}

@Riverpod(keepAlive: true)
VideoDevice videoDevice(Ref ref) =>
    ref.watch(appPlatformProvider) == AppPlatform.android
    ? AndroidVideoDevice()
    : const SystemVideoDevice();
