import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/platform/app_lifecycle.dart';

part 'device_settings.g.dart';

/// Region and 12/24h setting of the device (not of the app's resources).
typedef DeviceSettings = ({
  String? region,
  bool use24HourFormat,

  /// The measurement system chosen in the system settings; null where the
  /// platform has no such setting and the region decides.
  bool? imperial,
});

/// Asks the native side: iOS `Locale.current` holds the Region setting, which
/// Flutter's locale list may lose (language `en-GB`, region Germany), and on
/// Android the system locale differs from a per-app language. Without the
/// native side (tests) the Flutter values are used.
class DeviceSettingsSource {
  const DeviceSettingsSource();

  static const channel = MethodChannel(
    'com.roomplannerar.flutter/device_settings',
  );

  DeviceSettings get fallback {
    final dispatcher = WidgetsBinding.instance.platformDispatcher;
    return (
      region: dispatcher.locales.firstOrNull?.countryCode,
      use24HourFormat: dispatcher.alwaysUse24HourFormat,
      imperial: null,
    );
  }

  Future<DeviceSettings> read() async {
    try {
      final map = await channel.invokeMapMethod<String, Object?>('read');
      if (map != null) {
        return (
          region: switch (map['region']) {
            final String region => region,
            _ => null,
          },
          use24HourFormat: map['use24HourFormat'] == true,
          imperial: switch (map['measurementSystem']) {
            'us' => true,
            'metric' || 'uk' => false,
            _ => null,
          },
        );
      }
    } on MissingPluginException {
      // No native side.
    } on PlatformException {
      // The fallback is good enough to format with.
    }
    return fallback;
  }
}

@Riverpod(keepAlive: true)
DeviceSettingsSource deviceSettingsSource(Ref ref) =>
    const DeviceSettingsSource();

/// The formats in force. Re-read on every return to the app and on a change
/// of the device locales, so new settings apply without a restart.
@Riverpod(keepAlive: true)
class DeviceFormatting extends _$DeviceFormatting {
  int _reads = 0;

  @override
  DeviceFormats build() {
    final observer = _LocaleObserver(_refresh);
    WidgetsBinding.instance.addObserver(observer);
    ref.onDispose(() => WidgetsBinding.instance.removeObserver(observer));
    ref.listen(appLifecycleProvider, (_, next) {
      if (next == AppLifecycleState.resumed) _refresh();
    });
    final initial = _formats(ref.read(deviceSettingsSourceProvider).fallback);
    Future.microtask(_refresh);
    return initial;
  }

  Future<void> _refresh() async {
    if (!ref.mounted) return;
    final read = ++_reads;
    final settings = await ref.read(deviceSettingsSourceProvider).read();
    // A newer read may have finished first.
    if (ref.mounted && read == _reads) state = _formats(settings);
  }

  DeviceFormats _formats(DeviceSettings settings) {
    final now = DateTime.now();
    return DeviceFormats(
      region: settings.region,
      use24HourFormat: settings.use24HourFormat,
      imperialSetting: settings.imperial,
      timeZone: '${now.timeZoneName} ${now.timeZoneOffset.inMinutes}',
    );
  }
}

class _LocaleObserver with WidgetsBindingObserver {
  _LocaleObserver(this.onChange);

  final Future<void> Function() onChange;

  @override
  void didChangeLocales(List<Locale>? locales) => onChange();
}
