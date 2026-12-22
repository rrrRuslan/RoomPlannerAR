import 'package:flutter/widgets.dart';

import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';

/// In-memory [ConnectivitySource]: [set] changes the verdict and pushes it.
class FakeConnectivitySource implements ConnectivitySource {
  FakeConnectivitySource({this._online = true});

  bool _online;
  final _changes = StreamController<bool>.broadcast();
  int currentCalls = 0;

  /// Changes the verdict and pushes it (as the platform callback would).
  void set({required bool online}) {
    _online = online;
    _changes.add(online);
  }

  /// Changes the verdict silently, as when the app is in the background and
  /// the platform delivers nothing; the next `current()` reveals it.
  void setSilently({required bool online}) => _online = online;

  @override
  Future<bool> current() async {
    currentCalls++;
    return _online;
  }

  @override
  Stream<bool> get changes => _changes.stream;
}

/// Moves the binding through the lifecycle states in a legal order.
void goToBackground(WidgetTester tester) {
  for (final s in [
    AppLifecycleState.inactive,
    AppLifecycleState.hidden,
    AppLifecycleState.paused,
  ]) {
    tester.binding.handleAppLifecycleStateChanged(s);
  }
}

void goToForeground(WidgetTester tester) {
  for (final s in [
    AppLifecycleState.hidden,
    AppLifecycleState.inactive,
    AppLifecycleState.resumed,
  ]) {
    tester.binding.handleAppLifecycleStateChanged(s);
  }
}
