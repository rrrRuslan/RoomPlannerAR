import 'dart:async';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';

part 'ar_session_provider.g.dart';

/// The session of the AR screen: opened once while the screen watches it and
/// closed on any exit. Nothing of it is written to disk.
@riverpod
ArSession arSession(Ref ref) {
  final session = ref.watch(arBridgeProvider).openSession();
  ref.onDispose(() => unawaited(session.close()));
  return session;
}
