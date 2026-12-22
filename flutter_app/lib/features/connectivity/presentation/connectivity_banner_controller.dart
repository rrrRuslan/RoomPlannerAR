import 'dart:async';

import 'package:flutter/widgets.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/app_lifecycle.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';

part 'connectivity_banner_controller.g.dart';

enum BannerKind { none, lost, restored }

/// Lets a flow (the splash, part (a)) keep the banners away.
///
/// ```dart
/// ref.read(bannerSuppressionProvider.notifier).suppress(); // splash starts
/// ref.read(bannerSuppressionProvider.notifier).release();  // splash ends
/// ```
/// While suppressed nothing is shown. A loss that passed its 2 s threshold
/// meanwhile is shown at once on `release()` if the device is still offline;
/// a connection that returned meanwhile shows no banner at all.
@Riverpod(keepAlive: true)
class BannerSuppression extends _$BannerSuppression {
  @override
  bool build() => false;

  void suppress() => state = true;
  void release() => state = false;
}

/// Which connection banner is visible (spec `connectivity`).
///
/// Lost: after 2 s without connection, until restored. Restored: only after a
/// shown Lost, hides itself after 3 s. A new loss hides Restored at once.
@Riverpod(keepAlive: true)
class ConnectivityBanner extends _$ConnectivityBanner {
  static const lostDelay = Duration(seconds: 2);
  static const restoredDuration = Duration(seconds: 3);

  Timer? _timer;
  bool _online = true;
  bool _pendingLost = false;
  bool _pendingRestored = false;

  @override
  BannerKind build() {
    ref.onDispose(() => _timer?.cancel());
    ref.listen(isOnlineProvider, (_, next) {
      final online = next.value;
      if (online != null) _onConnection(online: online);
    }, fireImmediately: true);
    ref.listen(bannerSuppressionProvider, (_, suppressed) {
      if (!suppressed && _pendingLost && !_online) {
        _pendingLost = false;
        state = BannerKind.lost;
      }
    });
    ref.listen(appLifecycleProvider, (_, next) {
      if (next == AppLifecycleState.resumed && _pendingRestored) {
        _showRestored();
      }
    });
    return BannerKind.none;
  }

  void _onConnection({required bool online}) {
    if (online == _online) return;
    _online = online;
    _timer?.cancel();
    if (!online) {
      _pendingRestored = false;
      if (state == BannerKind.restored) state = BannerKind.none;
      if (state == BannerKind.lost) return; // repeated loss: no second banner
      _timer = Timer(lostDelay, () {
        if (ref.read(bannerSuppressionProvider)) {
          _pendingLost = true;
        } else {
          state = BannerKind.lost;
        }
      });
      return;
    }
    _pendingLost = false; // never shown: no Restored without a shown Lost
    if (state != BannerKind.lost) return;
    if (ref.read(appLifecycleProvider) == AppLifecycleState.resumed) {
      _showRestored();
    } else {
      _pendingRestored = true; // shown when the app returns to the foreground
    }
  }

  void _showRestored() {
    _pendingRestored = false;
    _timer?.cancel();
    state = BannerKind.restored;
    _timer = Timer(restoredDuration, () => state = BannerKind.none);
  }
}
