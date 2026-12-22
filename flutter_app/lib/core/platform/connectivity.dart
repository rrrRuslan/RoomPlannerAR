import 'dart:async';

import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/app_lifecycle.dart';

part 'connectivity.g.dart';

/// Source of the platform's own verdict on internet access.
///
/// Implemented natively because the two platforms must differ (spec
/// `connectivity`, "Android network without internet access" and "iOS network
/// without internet access"):
/// - Android: `NET_CAPABILITY_VALIDATED` on the default network, so a Wi-Fi
///   the system has not validated (captive portal) counts as offline;
/// - iOS: `NWPathMonitor` status `satisfied`; the system does not report a
///   Wi-Fi without internet as offline, and neither do we.
///
/// Packages such as `connectivity_plus` only report the transport type (and
/// `internet_connection_checker*` probes actively, which would contradict the
/// iOS scenario), so a thin channel is used instead.
abstract interface class ConnectivitySource {
  /// Current verdict, queried on demand (launch, return to foreground).
  Future<bool> current();

  /// Verdict changes pushed by the platform.
  Stream<bool> get changes;
}

class PlatformConnectivitySource implements ConnectivitySource {
  const PlatformConnectivitySource();

  static const _method = MethodChannel(
    'com.roomplannerar.flutter/connectivity',
  );
  static const _events = EventChannel(
    'com.roomplannerar.flutter/connectivity/events',
  );

  @override
  Future<bool> current() async =>
      (await _method.invokeMethod<bool>('current')) ?? true;

  @override
  Stream<bool> get changes => _events.receiveBroadcastStream().cast<bool>();
}

@Riverpod(keepAlive: true)
ConnectivitySource connectivitySource(Ref ref) =>
    const PlatformConnectivitySource();

/// The one shared connection state: `true` when the device has a network with
/// confirmed internet access. Emits on launch, on every change of the verdict
/// and after every return to the foreground (re-queried). Values are
/// de-duplicated. If the platform cannot be read the state is assumed online,
/// so no false "connection lost" banner appears; failing loads still surface
/// as error states.
@Riverpod(keepAlive: true)
Stream<bool> isOnline(Ref ref) {
  final source = ref.watch(connectivitySourceProvider);
  final controller = StreamController<bool>();

  // Counts pushed events: a query answer that was overtaken by a newer pushed
  // event is stale and is dropped.
  var pushed = 0;

  Future<void> query() async {
    final version = pushed;
    try {
      final value = await source.current();
      if (!controller.isClosed && version == pushed) controller.add(value);
    } on Object catch (error) {
      debugPrint('connectivity: current() failed: ${error.runtimeType}');
      if (!controller.isClosed && version == pushed) controller.add(true);
    }
  }

  final subscription = source.changes.listen(
    (value) {
      pushed++;
      controller.add(value);
    },
    onError: (Object error) {
      // Log the type only, then ask for the current verdict again.
      debugPrint('connectivity: event error: ${error.runtimeType}');
      unawaited(query());
    },
  );
  ref.listen(appLifecycleProvider, (_, next) {
    if (next == AppLifecycleState.resumed) unawaited(query());
  });
  ref.onDispose(() {
    unawaited(subscription.cancel());
    unawaited(controller.close());
  });
  unawaited(query());
  return controller.stream.distinct();
}
