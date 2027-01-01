import 'package:flutter/foundation.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'ar_bridge_channels.dart';

/// Native AR camera view embedded as a platform view.
///
/// Shows the camera, the scan grid and the models of the session opened with
/// `ArBridge.openSession`, or the scan opened with `ArBridge.openRoomScan`; black
/// without one. Everything else on the screen is
/// Flutter. On platforms other than Android and iOS it renders nothing.
class ArView extends StatelessWidget {
  const ArView({super.key});

  /// Platform view type registered by the native plugin.
  static const String viewType = ArBridgeChannels.arViewType;

  /// The gestures of the editor are native: a touch that no control over the
  /// camera takes goes to the camera at once.
  static const _gestures = {
    Factory<OneSequenceGestureRecognizer>(EagerGestureRecognizer.new),
  };

  @override
  Widget build(BuildContext context) {
    return switch (defaultTargetPlatform) {
      TargetPlatform.android => PlatformViewLink(
        viewType: viewType,
        onCreatePlatformView: _createAndroidView,
        surfaceFactory: (context, controller) => AndroidViewSurface(
          controller: controller as AndroidViewController,
          gestureRecognizers: _gestures,
          hitTestBehavior: PlatformViewHitTestBehavior.opaque,
        ),
      ),
      TargetPlatform.iOS => const UiKitView(
        viewType: viewType,
        creationParamsCodec: StandardMessageCodec(),
        gestureRecognizers: _gestures,
      ),
      _ => const SizedBox.shrink(),
    };
  }

  /// Always Hybrid Composition. The camera is a `SurfaceView` that Compose adds
  /// only after Flutter has chosen the mode, so `AndroidView` would take the
  /// texture mode, which cannot show it.
  static PlatformViewController _createAndroidView(
    PlatformViewCreationParams params,
  ) {
    return PlatformViewsService.initExpensiveAndroidView(
        id: params.id,
        viewType: params.viewType,
        layoutDirection: TextDirection.ltr,
        onFocus: () => params.onFocusChanged(true),
      )
      ..addOnPlatformViewCreatedListener(params.onPlatformViewCreated)
      ..create();
  }
}
