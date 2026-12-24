import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'ar_bridge_channels.dart';

/// Native AR camera view embedded as a platform view.
///
/// Shows the camera and the scan grid of the session opened with
/// `ArBridge.openSession`; black without one. Everything else on the screen is
/// Flutter. On platforms other than Android and iOS it renders nothing.
class ArView extends StatelessWidget {
  const ArView({super.key});

  /// Platform view type registered by the native plugin.
  static const String viewType = ArBridgeChannels.arViewType;

  @override
  Widget build(BuildContext context) {
    return switch (defaultTargetPlatform) {
      TargetPlatform.android => const AndroidView(
        viewType: viewType,
        creationParamsCodec: StandardMessageCodec(),
      ),
      TargetPlatform.iOS => const UiKitView(
        viewType: viewType,
        creationParamsCodec: StandardMessageCodec(),
      ),
      _ => const SizedBox.shrink(),
    };
  }
}
